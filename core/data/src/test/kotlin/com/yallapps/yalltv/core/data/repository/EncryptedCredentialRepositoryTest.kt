package com.yallapps.yalltv.core.data.repository

import com.yallapps.yalltv.core.security.SecretCipher
import com.yallapps.yalltv.core.security.SecureStore
import com.yallapps.yalltv.core.testing.InMemoryPreferencesDataStore
import com.yallapps.yalltv.domain.model.SourceCredentials
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class EncryptedCredentialRepositoryTest {

    private object ShiftCipher : SecretCipher {
        override fun encrypt(plaintext: ByteArray) = plaintext.reversedArray().map { (it + 1).toByte() }.toByteArray()
        override fun decrypt(payload: ByteArray) = payload.map { (it - 1).toByte() }.toByteArray().reversedArray()
    }

    @Test
    fun `stores, reads, removes credentials without plaintext at rest`() = runTest {
        val dataStore = InMemoryPreferencesDataStore()
        val repository = EncryptedCredentialRepository(
            SecureStore(dataStore, ShiftCipher, UnconfinedTestDispatcher(testScheduler)),
        )
        val credentials = SourceCredentials(username = "synthetic-user", password = "synthetic-pass")

        repository.store("source-1", credentials)

        assertEquals(credentials, repository.get("source-1"))
        assertFalse(dataStore.snapshot().values.joinToString().contains("synthetic"))

        repository.remove("source-1")
        assertNull(repository.get("source-1"))
    }

    @Test
    fun `clear wipes every credential`() = runTest {
        val repository = EncryptedCredentialRepository(
            SecureStore(InMemoryPreferencesDataStore(), ShiftCipher, UnconfinedTestDispatcher(testScheduler)),
        )
        repository.store("a", SourceCredentials("u1", "p1"))
        repository.store("b", SourceCredentials("u2", "p2"))

        repository.clear()

        assertNull(repository.get("a"))
        assertNull(repository.get("b"))
    }

    @Test
    fun `toString never leaks credentials`() {
        assertFalse(SourceCredentials("synthetic-user", "synthetic-pass").toString().contains("synthetic"))
    }
}
