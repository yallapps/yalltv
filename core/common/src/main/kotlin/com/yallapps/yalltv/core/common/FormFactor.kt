package com.yallapps.yalltv.core.common

/** The presentation family the app renders for. Business logic never depends on it. */
enum class FormFactor {
    /** Android TV / Google TV: D-pad first, 10-foot UI. */
    TV,

    /** Phones and tablets: touch first, responsive layouts. */
    MOBILE,
    ;

    companion object {
        /**
         * Resolves the form factor from device signals.
         *
         * @param override optional developer override (debug builds only), e.g. "tv" or "mobile".
         */
        fun resolve(isTelevisionUiMode: Boolean, hasLeanbackFeature: Boolean, override: String? = null): FormFactor {
            when (override?.trim()?.lowercase()) {
                "tv" -> return TV
                "mobile" -> return MOBILE
            }
            return if (isTelevisionUiMode || hasLeanbackFeature) TV else MOBILE
        }
    }
}
