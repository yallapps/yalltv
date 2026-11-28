plugins {
    alias(libs.plugins.yalltv.jvm.library)
}

// Pure Kotlin M3U/M3U8 parsing: no Android, no I/O policy, fully unit-testable.
dependencies {
    implementation(libs.kotlinx.coroutines.core)
}
