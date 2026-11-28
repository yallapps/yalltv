package com.yallapps.yalltv.core.security

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import java.security.GeneralSecurityException

/** Runs on a device/emulator only: the Android Keystore does not exist on the JVM. */
@RunWith(AndroidJUnit4::class)
class KeystoreSecretCipherTest {

    private val cipher = KeystoreSecretCipher(keyAlias = "yalltv.test.key")

    @Test
    fun roundTrip() {
        val secret = "synthetic-password".encodeToByteArray()
        val payload = cipher.encrypt(secret)
        assertFalse(payload.decodeToString().contains("synthetic-password"))
        assertArrayEquals(secret, cipher.decrypt(payload))
    }

    @Test
    fun sameInputProducesDifferentCiphertexts() {
        val secret = "x".encodeToByteArray()
        assertFalse(cipher.encrypt(secret).contentEquals(cipher.encrypt(secret)))
    }

    @Test(expected = GeneralSecurityException::class)
    fun tamperedPayloadIsRejected() {
        val payload = cipher.encrypt("x".encodeToByteArray())
        payload[payload.size - 1] = (payload[payload.size - 1].toInt() xor 1).toByte()
        cipher.decrypt(payload)
    }
}
