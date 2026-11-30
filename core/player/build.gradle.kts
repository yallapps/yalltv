plugins {
    alias(libs.plugins.yalltv.android.library)
    alias(libs.plugins.yalltv.android.hilt)
}

// Reusable Media3 playback engine: player creation, error classification, track handling.
dependencies {
    implementation(projects.core.common)
    implementation(projects.domain)
    implementation(projects.data.smb) // SMB shares (NAS) as a playback data source
    api(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.datasource.okhttp)
    implementation(libs.androidx.media3.database) // offline downloads index
    api(libs.androidx.media3.ui)
    implementation(libs.okhttp)

    testImplementation(libs.robolectric)
}
