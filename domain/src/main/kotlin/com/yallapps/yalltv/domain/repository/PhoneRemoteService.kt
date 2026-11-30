package com.yallapps.yalltv.domain.repository

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** Buttons of the phone remote; the app turns them into key presses while it is in the foreground. */
enum class RemoteKey { UP, DOWN, LEFT, RIGHT, OK, BACK, PLAY_PAUSE, CHANNEL_UP, CHANNEL_DOWN }

/**
 * Phone remote over the local network (off by default): a page served by this device, protected by a key that stays
 * the same until it is renewed, so a phone can keep it as a bookmark.
 */
interface PhoneRemoteService {
    val keys: SharedFlow<RemoteKey>

    /** Text typed in the phone's search box, until the search screen takes it. */
    val pendingSearch: StateFlow<String?>
    fun consumeSearch()

    /** Address to open on the phone while the remote runs, null otherwise. */
    val url: StateFlow<String?>

    suspend fun start()
    fun stop()

    /** Replaces the key: phones that had the old address must scan the new one. */
    suspend fun renewKey()
}
