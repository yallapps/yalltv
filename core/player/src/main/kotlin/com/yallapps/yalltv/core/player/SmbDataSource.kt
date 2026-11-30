package com.yallapps.yalltv.core.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.yallapps.yalltv.data.smb.SmbBrowser
import com.yallapps.yalltv.data.smb.SmbCredentialStore
import com.yallapps.yalltv.data.smb.SmbCredentials
import com.yallapps.yalltv.data.smb.SmbException
import com.yallapps.yalltv.data.smb.smbSourceIdOf
import java.io.IOException
import kotlin.math.min

/** Reads files of an SMB share for the player, with seeking; credentials come from [SmbCredentialStore]. */
@androidx.annotation.OptIn(UnstableApi::class)
class SmbDataSource(private val browser: SmbBrowser, private val store: SmbCredentialStore) : BaseDataSource(/* isNetwork = */ true) {

    class Factory(private val browser: SmbBrowser, private val store: SmbCredentialStore) : DataSource.Factory {
        override fun createDataSource(): DataSource = SmbDataSource(browser, store)
    }

    private var reader: SmbBrowser.SmbReader? = null
    private var uri: Uri? = null
    private var bytesRemaining = 0L
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)
        val sourceId = smbSourceIdOf(dataSpec.uri.userInfo) ?: throw IOException("Not an SMB source link")
        val credentials = store.get(sourceId) ?: throw IOException("SMB source missing")
        val segments = dataSpec.uri.pathSegments
        if (segments.size < 2) throw IOException("Not an SMB file")
        val share = "smb://${dataSpec.uri.host}/${segments.first()}/"
        val path = segments.drop(1).joinToString("/")
        val file = try {
            browser.open(SmbCredentials(share, credentials.username, credentials.password), path, dataSpec.position)
        } catch (e: SmbException) {
            throw IOException("SMB ${e.kind}", e)
        }
        reader = file
        val available = (file.length - dataSpec.position).coerceAtLeast(0)
        bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) min(dataSpec.length, available) else available
        this.opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
        val read = reader?.read(buffer, offset, min(length.toLong(), bytesRemaining).toInt()) ?: return C.RESULT_END_OF_INPUT
        if (read < 0) return C.RESULT_END_OF_INPUT
        bytesRemaining -= read
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        uri = null
        reader?.close()
        reader = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }
}
