package com.yallapps.yalltv.core.data.sync

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Keeps read access to user-picked playlist files across restarts (needed for refresh). */
open class LocalFileAccess @Inject constructor(@ApplicationContext private val context: Context) {

    open fun persistReadPermission(contentUri: String) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(contentUri.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } // Some providers do not offer persistable grants: the file can then only be imported once.
    }

    open fun releaseReadPermission(contentUri: String) {
        runCatching {
            context.contentResolver.releasePersistableUriPermission(contentUri.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
