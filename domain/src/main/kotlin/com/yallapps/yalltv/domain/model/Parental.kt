package com.yallapps.yalltv.domain.model

/** Parental controls state shown in settings. The PIN itself never leaves the secure store. */
data class ParentalSettings(val pinSet: Boolean, val hideAdult: Boolean)

/** A category as listed in parental controls (every content type, never filtered). */
data class ParentalCategory(
    val id: Long,
    val sourceName: String,
    val contentType: ContentType,
    val name: String,
    val looksAdult: Boolean,
    val locked: Boolean,
)

sealed interface PinCheck {
    data object Accepted : PinCheck
    data class Rejected(val attemptsLeft: Int) : PinCheck

    /** Too many wrong PINs: new attempts are refused until [untilEpochMillis]. */
    data class LockedOut(val untilEpochMillis: Long) : PinCheck
}

enum class PinError { INVALID_FORMAT, WRONG_PIN, LOCKED_OUT, NOT_SET }

object PinRules {
    const val LENGTH = 4
    const val MAX_ATTEMPTS = 5
    const val LOCKOUT_MILLIS = 60_000L

    /** Parental unlock lasts this long, and ends when the app goes to background or the profile changes. */
    const val UNLOCK_MILLIS = 15 * 60_000L

    fun isValid(pin: String): Boolean = pin.length == LENGTH && pin.all { it in '0'..'9' }
}

/** Heuristic adult-category detection on names (word match on normalized text). */
object AdultContent {
    private val pattern = Regex("""(^|[^a-z0-9])(xxx|adult|adults|adulte|adultes|porn|porno|erotic|erotique|erotica|hentai|18\+|\+18)([^a-z0-9]|$)""")

    fun looksAdult(categoryName: String): Boolean = pattern.containsMatchIn(SearchText.normalize(categoryName))
}
