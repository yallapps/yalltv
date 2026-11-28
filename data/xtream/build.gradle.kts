plugins {
    alias(libs.plugins.yalltv.jvm.library)
}

// Xtream Codes compatible API client: OkHttp + kotlinx.serialization JSON tree (no Android dependency).
dependencies {
    implementation(libs.kotlinx.coroutines.core)
    api(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.okhttp.mockwebserver)
}
