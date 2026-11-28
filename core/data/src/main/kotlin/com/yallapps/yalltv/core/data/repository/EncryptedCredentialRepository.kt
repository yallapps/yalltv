package com.yallapps.yalltv.core.data.repository

import com.yallapps.yalltv.core.security.SecureStore
import com.yallapps.yalltv.domain.model.SourceCredentials
import com.yallapps.yalltv.domain.repository.CredentialRepository
import javax.inject.Inject

/** Stores each credential field as its own Keystore-encrypted entry in [SecureStore]. */
class EncryptedCredentialRepository @Inject constructor(
    private val secureStore: SecureStore,
) : CredentialRepository {

    override suspend fun store(ref: String, credentials: SourceCredentials) {
        secureStore.put(usernameKey(ref), credentials.username)
        secureStore.put(passwordKey(ref), credentials.password)
    }

    override suspend fun get(ref: String): SourceCredentials? {
        val username = secureStore.get(usernameKey(ref)) ?: return null
        val password = secureStore.get(passwordKey(ref)) ?: return null
        return SourceCredentials(username, password)
    }

    override suspend fun remove(ref: String) {
        secureStore.remove(usernameKey(ref))
        secureStore.remove(passwordKey(ref))
    }

    override suspend fun clear() = secureStore.clear()

    private fun usernameKey(ref: String) = "credential.$ref.username"
    private fun passwordKey(ref: String) = "credential.$ref.password"
}
