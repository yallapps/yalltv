package com.yallapps.yalltv.core.security

/** Authenticated symmetric encryption for small secrets (credentials, tokens). */
interface SecretCipher {
    fun encrypt(plaintext: ByteArray): ByteArray

    /** @throws java.security.GeneralSecurityException if the payload was tampered with or the key is gone. */
    fun decrypt(payload: ByteArray): ByteArray
}
