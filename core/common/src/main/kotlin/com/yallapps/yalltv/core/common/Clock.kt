package com.yallapps.yalltv.core.common

/** Injectable wall clock, so time-dependent rules (EPG windows, resume points) are testable. */
fun interface Clock {
    fun nowEpochMillis(): Long

    companion object {
        val System: Clock = Clock { java.lang.System.currentTimeMillis() }
    }
}
