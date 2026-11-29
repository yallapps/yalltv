package com.yallapps.yalltv.core.player.timeshift

import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.InterruptedIOException
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Circular disk buffer for a live stream: the recorder appends to fixed-size chunk files and the
 * oldest chunks are deleted once [maxBytes] is exceeded. A single [reader] follows behind; when the
 * chunk it is on has been deleted it jumps to the oldest one left (MPEG-TS resynchronises on its own).
 */
class TimeshiftBuffer(
    private val dir: File,
    private val maxBytes: Long,
    private val chunkBytes: Long = DEFAULT_CHUNK_BYTES,
    private val clock: () -> Long = System::currentTimeMillis,
) : Closeable {

    private class Chunk(val index: Long, val file: File, val createdAt: Long) {
        var size = 0L
    }

    private val lock = ReentrantLock()
    private val dataChanged = lock.newCondition()
    private val chunks = ArrayDeque<Chunk>()
    private var output: FileOutputStream? = null
    private var nextIndex = 0L
    private var finished = false
    private var released = false
    private val startedAt = clock()

    /** The one reader of this buffer; it keeps its position when the player reopens it. */
    val reader = Reader()

    init {
        dir.mkdirs()
        dir.listFiles()?.forEach { it.delete() }
    }

    /** Appends bytes from the live stream (recorder thread). */
    fun write(data: ByteArray, offset: Int, length: Int) = lock.withLock {
        if (released || finished) return
        var current = chunks.lastOrNull()
        if (current == null || current.size >= chunkBytes) {
            output?.close()
            current = Chunk(nextIndex++, File(dir, "chunk-${nextIndex - 1}.ts"), clock())
            chunks.addLast(current)
            output = FileOutputStream(current.file)
        }
        output!!.write(data, offset, length)
        current.size += length
        // Keep at least the chunk being written.
        while (chunks.sumOf { it.size } > maxBytes && chunks.size > 1) chunks.removeFirst().file.delete()
        dataChanged.signalAll()
    }

    /** The live stream ended or failed: the reader drains what is left, then reports the end. */
    fun finish() = lock.withLock {
        finished = true
        output?.close()
        output = null
        dataChanged.signalAll()
    }

    /** Stops everything and deletes the files. */
    override fun close() = lock.withLock {
        released = true
        output?.close()
        output = null
        reader.closeFile()
        chunks.forEach { it.file.delete() }
        chunks.clear()
        dataChanged.signalAll()
    }

    /** How far behind live the reader is, from the recording time of the chunk it is on. */
    fun delayMillis(): Long = lock.withLock {
        val createdAt = chunks.firstOrNull { it.index == reader.chunkIndex }?.createdAt ?: chunks.firstOrNull()?.createdAt ?: startedAt
        (clock() - createdAt).coerceAtLeast(0)
    }

    fun storedBytes(): Long = lock.withLock { chunks.sumOf { it.size } }

    inner class Reader {
        internal var chunkIndex = 0L
        private var offset = 0L
        private var file: RandomAccessFile? = null
        private var fileIndex = -1L

        /** Blocks until data is available; -1 once the stream has ended and was fully read, or the buffer is closed. */
        fun read(target: ByteArray, targetOffset: Int, length: Int): Int {
            if (length == 0) return 0
            val source: RandomAccessFile
            val count: Int
            lock.withLock {
                while (true) {
                    if (released) return -1
                    val first = chunks.firstOrNull()
                    if (first != null && chunkIndex < first.index) {
                        chunkIndex = first.index // fell out of the buffer: skip to the oldest data left
                        offset = 0
                    }
                    val chunk = chunks.firstOrNull { it.index == chunkIndex }
                    if (chunk != null && offset < chunk.size) {
                        count = minOf(length.toLong(), chunk.size - offset).toInt()
                        if (fileIndex != chunk.index) {
                            closeFile()
                            file = RandomAccessFile(chunk.file, "r")
                            fileIndex = chunk.index
                        }
                        source = file!!
                        break
                    }
                    if (chunk != null && chunks.last().index > chunkIndex) {
                        chunkIndex++
                        offset = 0
                        continue
                    }
                    if (finished) return -1
                    try {
                        dataChanged.await(WAIT_MS, TimeUnit.MILLISECONDS)
                    } catch (e: InterruptedException) {
                        Thread.currentThread().interrupt()
                        throw InterruptedIOException().apply { initCause(e) }
                    }
                }
            }
            // Read outside the lock so the recorder never waits on the disk read; a deleted chunk
            // stays readable while its file is open.
            source.seek(offset)
            val read = source.read(target, targetOffset, count)
            if (read > 0) offset += read
            return read.coerceAtLeast(0)
        }

        internal fun closeFile() {
            runCatching { file?.close() }
            file = null
            fileIndex = -1
        }
    }

    private companion object {
        const val DEFAULT_CHUNK_BYTES = 2L * 1024 * 1024
        const val WAIT_MS = 250L
    }
}
