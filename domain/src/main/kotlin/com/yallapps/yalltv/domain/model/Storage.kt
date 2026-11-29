package com.yallapps.yalltv.domain.model

/** Disk space used by the app, in bytes, and what is left on the device. */
data class StorageUsage(
    /** Imported playlists, guide, favourites, history (databases). */
    val library: Long,
    /** Logos and posters kept on disk. */
    val images: Long,
    /** Downloaded movies and episodes. */
    val downloads: Long,
    /** Update packages and other temporary files (the live pause buffer aside). */
    val temporary: Long,
    val free: Long,
) {
    val total: Long get() = library + images + downloads + temporary
}
