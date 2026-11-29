package com.yallapps.yalltv.storage

import android.content.Context
import android.os.StatFs
import coil3.SingletonImageLoader
import com.yallapps.yalltv.domain.model.StorageUsage
import com.yallapps.yalltv.domain.repository.StorageRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Measures the app's folders. Lives in the app module because the image cache belongs to the app-wide image loader.
 * The live pause buffer is left alone: it is in use while a channel is paused and is removed when playback stops.
 */
@Singleton
class AppStorageRepository @Inject constructor(@ApplicationContext private val context: Context) : StorageRepository {

    override suspend fun usage(): StorageUsage = withContext(Dispatchers.IO) {
        val images = SingletonImageLoader.get(context).diskCache
        StorageUsage(
            library = sizeOf(context.getDatabasePath("probe").parentFile),
            images = images?.size ?: 0L,
            downloads = sizeOf(File(context.filesDir, DOWNLOADS_DIR)),
            temporary = temporaryFiles().sumOf(::sizeOf),
            free = runCatching { StatFs(context.filesDir.path).availableBytes }.getOrDefault(0L),
        )
    }

    override suspend fun clearImages() = withContext(Dispatchers.IO) {
        val loader = SingletonImageLoader.get(context)
        loader.memoryCache?.clear()
        loader.diskCache?.clear()
        Unit
    }

    override suspend fun clearTemporary() = withContext(Dispatchers.IO) {
        temporaryFiles().forEach { it.deleteRecursively() }
    }

    /** Cache entries other than the image cache and the live pause buffer. */
    private fun temporaryFiles(): List<File> {
        val imageDir = SingletonImageLoader.get(context).diskCache?.directory?.toFile()?.canonicalFile
        return context.cacheDir.listFiles().orEmpty().filter { file ->
            file.name != TIMESHIFT_DIR && file.canonicalFile != imageDir
        }
    }

    private fun sizeOf(file: File?): Long = when {
        file == null || !file.exists() -> 0L
        file.isFile -> file.length()
        else -> file.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private companion object {
        const val DOWNLOADS_DIR = "downloads"
        const val TIMESHIFT_DIR = "timeshift"
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class StorageModule {
    @Binds
    abstract fun bindStorageRepository(impl: AppStorageRepository): StorageRepository
}
