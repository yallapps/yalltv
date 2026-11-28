package com.yallapps.yalltv.domain.model

/** A viewer profile. Favorites, history and resume points are personal to each profile. */
data class Profile(
    val id: Long,
    /** Blank for the default profile until renamed: the UI shows a localized default name. */
    val name: String,
    val colorIndex: Int,
    /** Kid profiles only see content allowed by parental controls. */
    val isKid: Boolean,
) {
    companion object {
        const val MAX_NAME_LENGTH = 20
        const val MAX_PROFILES = 6
        const val COLOR_COUNT = 6
    }
}

enum class ProfileError { NAME_REQUIRED, NAME_TOO_LONG, TOO_MANY_PROFILES, LAST_PROFILE, NOT_FOUND }

sealed interface ProfileEditResult {
    data class Saved(val profileId: Long) : ProfileEditResult
    data class Invalid(val error: ProfileError) : ProfileEditResult
}

object ProfileRules {
    /** Validates and normalizes a profile name. */
    fun validateName(raw: String): Pair<String?, ProfileError?> {
        val name = raw.trim().replace(Regex("\\s+"), " ")
        return when {
            name.isEmpty() -> null to ProfileError.NAME_REQUIRED
            name.length > Profile.MAX_NAME_LENGTH -> null to ProfileError.NAME_TOO_LONG
            else -> name to null
        }
    }
}
