plugins {
    alias(libs.plugins.yalltv.jvm.library)
}

// SMB (Windows shares, NAS) browsing and reading with jcifs-ng (LGPL-2.1, compatible with the app's GPL-3.0).
dependencies {
    implementation(libs.kotlinx.coroutines.core)
    api(libs.jcifs)
}
