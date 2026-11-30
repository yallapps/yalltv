package com.yallapps.yalltv.data.smb

/**
 * Credentials of an SMB source, read by the player's data source when a file opens (on a loader thread, so blocking).
 * Playback URLs carry only the source id ("smb://src12@nas/videos/film.mkv"), never the password.
 */
interface SmbCredentialStore {
    fun get(sourceId: Long): SmbCredentials?
}

/** "smb://src12@nas/videos/film.mkv" → 12. */
fun smbSourceIdOf(userInfo: String?): Long? = userInfo?.removePrefix(SMB_SOURCE_USER_PREFIX)?.toLongOrNull()

const val SMB_SOURCE_USER_PREFIX = "src"
