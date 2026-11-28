package com.yallapps.yalltv.domain.model

/** Device-local user preferences. */
data class UserPreferences(
    /** Disables decorative motion (focus zoom, transitions) for comfort and low-end devices. */
    val reduceMotion: Boolean = false,
)
