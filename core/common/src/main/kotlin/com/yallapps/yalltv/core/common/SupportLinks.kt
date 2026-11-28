package com.yallapps.yalltv.core.common

/**
 * Voluntary donation pages, set at build time (`yalltv.support.kofiUrl` / `yalltv.support.paypalUrl`,
 * validated by Gradle: HTTPS on the expected host only). Empty means "not configured": the app then
 * shows no link. Donations unlock nothing; every feature is free.
 */
data class SupportLinks(val kofiUrl: String, val paypalUrl: String) {
    val isEmpty: Boolean get() = kofiUrl.isBlank() && paypalUrl.isBlank()
}
