plugins {
    alias(libs.plugins.yalltv.jvm.library)
}

// Stalker / Ministra middleware client (MAC-address portals): OkHttp + kotlinx.serialization JSON tree.
dependencies {
    implementation(libs.kotlinx.coroutines.core)
    api(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.okhttp.mockwebserver)
}
