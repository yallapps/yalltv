package com.yallapps.yalltv.core.security

/** Minimal hex codec (java.util.Base64 needs API 26, our minSdk is 24). */
internal object Hex {
    private const val DIGITS = "0123456789abcdef"

    fun encode(bytes: ByteArray): String = buildString(bytes.size * 2) {
        bytes.forEach { byte ->
            val v = byte.toInt() and 0xFF
            append(DIGITS[v ushr 4])
            append(DIGITS[v and 0x0F])
        }
    }

    /** @throws IllegalArgumentException on malformed input. */
    fun decode(hex: String): ByteArray {
        require(hex.length % 2 == 0) { "Odd hex length" }
        return ByteArray(hex.length / 2) { i ->
            val hi = Character.digit(hex[i * 2], 16)
            val lo = Character.digit(hex[i * 2 + 1], 16)
            require(hi >= 0 && lo >= 0) { "Invalid hex digit" }
            ((hi shl 4) or lo).toByte()
        }
    }
}
