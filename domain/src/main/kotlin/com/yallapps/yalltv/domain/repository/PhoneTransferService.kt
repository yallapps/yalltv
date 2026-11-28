package com.yallapps.yalltv.domain.repository

import kotlinx.coroutines.flow.Flow

/**
 * "Send from my phone": the TV opens a one-time page on the local network, the phone fills it in and the
 * source is added on the TV. Nothing goes through the internet or a YallApps server.
 */
interface PhoneTransferService {
    /** Starts a session; null when the device has no local network address (no Wi-Fi or Ethernet). */
    suspend fun start(): PhoneTransferSession?

    /** Ends the session and closes the local page. */
    fun stop()

    /** Ids of the sources added from the phone. */
    val added: Flow<Long>
}

/** [url] is opened on the phone (shown as a QR code); it carries a one-time key. */
data class PhoneTransferSession(val url: String, val expiresAtEpochMillis: Long)
