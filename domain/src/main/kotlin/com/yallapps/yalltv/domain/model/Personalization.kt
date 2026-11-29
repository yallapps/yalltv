package com.yallapps.yalltv.domain.model

/** Screen a profile opens on. */
enum class StartScreen { HOME, LIVE, GUIDE, MOVIES, SERIES }

enum class AspectPreference { FIT, FILL, ZOOM }

/** Per-profile preferences. Languages are ISO 639 codes ("fr", "en"…); null = stream default. */
data class ProfilePreferences(
    val audioLanguage: String? = null,
    val subtitleLanguage: String? = null,
    val subtitlesEnabled: Boolean = false,
    val aspect: AspectPreference = AspectPreference.FIT,
    val startScreen: StartScreen = StartScreen.HOME,
) {
    companion object {
        /** Languages offered in settings; the stream may of course offer others. */
        val LANGUAGES = listOf("fr", "en", "ar", "es", "de", "it", "pt", "nl", "tr", "pl", "ru", "zh", "ja", "hi")
    }
}

/** A category in the per-profile layout editor. */
data class ManagedCategory(
    val id: Long,
    val sourceName: String,
    val name: String,
    val hidden: Boolean,
    /** False when the last import skipped its items because every profile hides it. */
    val loaded: Boolean = true,
)

/** Category kinds that have their own list. */
enum class CatalogueKind(val storedType: String) { LIVE("LIVE"), MOVIES("MOVIE"), SERIES("SERIES") }
