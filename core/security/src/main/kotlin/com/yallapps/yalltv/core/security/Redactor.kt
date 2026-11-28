package com.yallapps.yalltv.core.security

/**
 * Masks credentials before any text reaches logs, crash reports or diagnostics screens.
 * Covers URL user-info, credential query parameters and Xtream stream paths (`/live/<user>/<pass>/`).
 */
object Redactor {
    private const val MASK = "***"

    private val userInfo = Regex("""(?i)\b([a-z][a-z0-9+.\-]*://)[^/@\s]+@""")
    private val credentialParams =
        Regex("""(?i)([?&;](?:password|passwd|pass|pwd|username|user|token|api_key|apikey|key|auth)=)[^&#\s]*""")
    private val xtreamPath = Regex("""(?i)(/(?:live|movie|series|timeshift)/)[^/\s?#]+/[^/\s?#]+/""")

    fun redact(text: String): String = text
        .replace(userInfo, "$1$MASK@")
        .replace(credentialParams, "$1$MASK")
        .replace(xtreamPath, "$1$MASK/$MASK/")
}
