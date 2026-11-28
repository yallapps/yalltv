package com.yallapps.yalltv.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/** Raw, non-sensitive preferences. Secrets belong in `core:security`'s SecureStore, never here. */
class UserPreferencesDataSource(private val dataStore: DataStore<Preferences>) {

    data class Snapshot(val reduceMotion: Boolean)

    val preferences: Flow<Snapshot> = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { prefs -> Snapshot(reduceMotion = prefs[Keys.REDUCE_MOTION] ?: false) }

    suspend fun setReduceMotion(enabled: Boolean) {
        dataStore.edit { it[Keys.REDUCE_MOTION] = enabled }
    }

    suspend fun clear() {
        dataStore.edit { it.clear() }
    }

    private object Keys {
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
    }
}
