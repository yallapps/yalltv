package com.yallapps.yalltv.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/** Raw, non-sensitive preferences. Secrets belong in `core:security`'s SecureStore, never here. */
class UserPreferencesDataSource(private val dataStore: DataStore<Preferences>) {

    /** Theme, accent and text size are enum names; unknown or missing values fall back to the defaults upstream. */
    data class Snapshot(
        val reduceMotion: Boolean,
        val themeMode: String? = null,
        val accent: String? = null,
        val textSize: String? = null,
        val simpleModeProfiles: Set<String> = emptySet(),
        val livePause: String? = null,
        /** "profileId|layout" entries. */
        val homeLayouts: Set<String> = emptySet(),
        val dns: String? = null,
        val memorySaver: Boolean = false,
        /** "sourceId|location" entries. */
        val extraGuides: Set<String> = emptySet(),
        val phoneRemote: Boolean = false,
    )

    val preferences: Flow<Snapshot> = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { prefs ->
            Snapshot(
                reduceMotion = prefs[Keys.REDUCE_MOTION] ?: false,
                themeMode = prefs[Keys.THEME_MODE],
                accent = prefs[Keys.ACCENT],
                textSize = prefs[Keys.TEXT_SIZE],
                simpleModeProfiles = prefs[Keys.SIMPLE_MODE].orEmpty(),
                livePause = prefs[Keys.LIVE_PAUSE],
                homeLayouts = prefs[Keys.HOME_LAYOUTS].orEmpty(),
                dns = prefs[Keys.DNS],
                memorySaver = prefs[Keys.MEMORY_SAVER] ?: false,
                extraGuides = prefs[Keys.EXTRA_GUIDES].orEmpty(),
                phoneRemote = prefs[Keys.PHONE_REMOTE] ?: false,
            )
        }

    suspend fun setReduceMotion(enabled: Boolean) {
        dataStore.edit { it[Keys.REDUCE_MOTION] = enabled }
    }

    suspend fun setThemeMode(value: String) {
        dataStore.edit { it[Keys.THEME_MODE] = value }
    }

    suspend fun setAccent(value: String) {
        dataStore.edit { it[Keys.ACCENT] = value }
    }

    suspend fun setTextSize(value: String) {
        dataStore.edit { it[Keys.TEXT_SIZE] = value }
    }

    suspend fun setSimpleMode(profileId: Long, enabled: Boolean) {
        dataStore.edit { prefs ->
            val current = prefs[Keys.SIMPLE_MODE].orEmpty()
            prefs[Keys.SIMPLE_MODE] = if (enabled) current + profileId.toString() else current - profileId.toString()
        }
    }

    suspend fun setLivePause(value: String) {
        dataStore.edit { it[Keys.LIVE_PAUSE] = value }
    }

    suspend fun setHomeLayout(profileId: Long, encoded: String) {
        dataStore.edit { prefs ->
            val others = prefs[Keys.HOME_LAYOUTS].orEmpty().filterNot { it.substringBefore('|') == profileId.toString() }
            prefs[Keys.HOME_LAYOUTS] = others.toSet() + "$profileId|$encoded"
        }
    }

    suspend fun setExtraGuide(sourceId: Long, location: String?) {
        dataStore.edit { prefs ->
            val others = prefs[Keys.EXTRA_GUIDES].orEmpty().filterNot { it.substringBefore('|') == sourceId.toString() }.toSet()
            prefs[Keys.EXTRA_GUIDES] = if (location == null) others else others + "$sourceId|$location"
        }
    }

    suspend fun setPhoneRemote(enabled: Boolean) {
        dataStore.edit { it[Keys.PHONE_REMOTE] = enabled }
    }

    suspend fun setMemorySaver(enabled: Boolean) {
        dataStore.edit { it[Keys.MEMORY_SAVER] = enabled }
    }

    suspend fun setDns(value: String) {
        dataStore.edit { it[Keys.DNS] = value }
    }

    suspend fun clear() {
        dataStore.edit { it.clear() }
    }

    private object Keys {
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT = stringPreferencesKey("accent")
        val TEXT_SIZE = stringPreferencesKey("text_size")
        val SIMPLE_MODE = stringSetPreferencesKey("simple_mode_profiles")
        val LIVE_PAUSE = stringPreferencesKey("live_pause")
        val HOME_LAYOUTS = stringSetPreferencesKey("home_layouts")
        val DNS = stringPreferencesKey("dns")
        val MEMORY_SAVER = booleanPreferencesKey("memory_saver")
        val EXTRA_GUIDES = stringSetPreferencesKey("extra_guides")
        val PHONE_REMOTE = booleanPreferencesKey("phone_remote")
    }
}
