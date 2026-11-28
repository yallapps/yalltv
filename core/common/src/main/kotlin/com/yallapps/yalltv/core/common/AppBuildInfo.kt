package com.yallapps.yalltv.core.common

/** Build metadata provided by the app module, so lower layers never touch BuildConfig. */
data class AppBuildInfo(
    val versionName: String,
    val versionCode: Int,
    val buildType: String,
    val isDebug: Boolean,
)
