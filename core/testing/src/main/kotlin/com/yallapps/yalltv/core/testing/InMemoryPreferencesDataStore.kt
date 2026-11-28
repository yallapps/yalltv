package com.yallapps.yalltv.core.testing

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Transactional in-memory DataStore for tests: same contract as the file-backed one
 * (serialized updates, observable data) without depending on the host file system
 * (file-backed DataStore cannot atomically replace files on Windows hosts).
 */
class InMemoryPreferencesDataStore(initial: Preferences = emptyPreferences()) : DataStore<Preferences> {
    private val state = MutableStateFlow(initial)
    private val mutex = Mutex()

    override val data: Flow<Preferences> = state

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
        mutex.withLock {
            transform(state.value).also { state.value = it }
        }

    /** Raw stored values, to assert what would reach the disk. */
    fun snapshot(): Map<Preferences.Key<*>, Any> = state.value.asMap()
}
