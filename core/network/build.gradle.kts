plugins {
    alias(libs.plugins.yalltv.android.library)
    alias(libs.plugins.yalltv.android.hilt)
}

dependencies {
    implementation(projects.core.common)
    api(libs.okhttp)

    testImplementation(libs.okhttp.mockwebserver)
}
