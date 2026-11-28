package com.yallapps.yalltv.core.security

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.security.GeneralSecurityException

/**
 * Small key/value store whose values are encrypted with [SecretCipher] before touching disk.
 * Keys are not secret (they are opaque references), values always are.
 */
class SecureStore(
    private val dataStore: DataStore<Preferences>,
    private val cipher: SecretCipher,
    private val cryptoDispatcher: CoroutineDispatcher,
) {
    suspend fun put(key: String, value: String) {
        val encrypted = withContext(cryptoDispatcher) { Hex.encode(cipher.encrypt(value.encodeToByteArray())) }
        dataStore.edit { it[stringPreferencesKey(key)] = encrypted }
    }

    /** Returns null when absent, or when the secret can no longer be decrypted (entry is then purged). */
    suspend fun get(key: String): String? {
        val encrypted = dataStore.data.first()[stringPreferencesKey(key)] ?: return null
        return try {
            withContext(cryptoDispatcher) { cipher.decrypt(Hex.decode(encrypted)).decodeToString() }
        } catch (_: GeneralSecurityException) {
            remove(key)
            null
        } catch (_: IllegalArgumentException) {
            remove(key)
            null
        }
    }

    suspend fun remove(key: String) {
        dataStore.edit { it.remove(stringPreferencesKey(key)) }
    }

    suspend fun clear() {
        dataStore.edit { it.clear() }
    }
}
