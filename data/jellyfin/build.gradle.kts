plugins {
    alias(libs.plugins.yalltv.jvm.library)
}

// Jellyfin / Emby client (the user's own media server): OkHttp + kotlinx.serialization JSON tree.
dependencies {
    implementation(libs.kotlinx.coroutines.core)
    api(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.okhttp.mockwebserver)
}
