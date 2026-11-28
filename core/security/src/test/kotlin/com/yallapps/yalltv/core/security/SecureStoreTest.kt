package com.yallapps.yalltv.core.security

import com.yallapps.yalltv.core.testing.InMemoryPreferencesDataStore
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.security.GeneralSecurityException

class SecureStoreTest {

    /** Reversible, deterministic test cipher: proves SecureStore never writes plaintext. */
    private class XorCipher(private val key: Int = 0x5A) : SecretCipher {
        var failDecrypt = false
        override fun encrypt(plaintext: ByteArray) = byteArrayOf(1) + plaintext.map { (it.toInt() xor key).toByte() }
        override fun decrypt(payload: ByteArray): ByteArray {
            if (failDecrypt || payload.firstOrNull() != 1.toByte()) throw GeneralSecurityException("bad")
            return payload.drop(1).map { (it.toInt() xor key).toByte() }.toByteArray()
        }
    }

    private val dataStore = InMemoryPreferencesDataStore()
    private val cipher = XorCipher()
    private fun store(dispatcher: kotlinx.coroutines.CoroutineDispatcher) = SecureStore(dataStore, cipher, dispatcher)

    @Test
    fun `round trips values and never stores plaintext`() = runTest {
        val store = store(UnconfinedTestDispatcher(testScheduler))

        store.put("source-1.password", "s3cr3t-value")

        assertEquals("s3cr3t-value", store.get("source-1.password"))
        val raw = dataStore.snapshot().values.joinToString()
        assertFalse(raw.contains("s3cr3t"))
    }

    @Test
    fun `missing key returns null`() = runTest {
        assertNull(store(UnconfinedTestDispatcher(testScheduler)).get("unknown"))
    }

    @Test
    fun `undecryptable secret is purged and reported as absent`() = runTest {
        val store = store(UnconfinedTestDispatcher(testScheduler))
        store.put("k", "v")

        cipher.failDecrypt = true

        assertNull(store.get("k"))
        assertEquals(0, dataStore.snapshot().size)
    }

    @Test
    fun `corrupted hex payload is purged and reported as absent`() = runTest {
        val store = store(UnconfinedTestDispatcher(testScheduler))
        store.put("k", "v")
        dataStore.updateData { prefs ->
            prefs.toMutablePreferences().apply {
                this[androidx.datastore.preferences.core.stringPreferencesKey("k")] = "not-hex"
            }
        }

        assertNull(store.get("k"))
        assertEquals(0, dataStore.snapshot().size)
    }

    @Test
    fun `remove and clear delete entries`() = runTest {
        val store = store(UnconfinedTestDispatcher(testScheduler))
        store.put("a", "1")
        store.put("b", "2")

        store.remove("a")
        assertNull(store.get("a"))
        assertEquals("2", store.get("b"))

        store.clear()
        assertNull(store.get("b"))
    }
}
