plugins {
    alias(libs.plugins.yalltv.android.library)
    alias(libs.plugins.yalltv.android.hilt)
}

dependencies {
    implementation(projects.core.common)
    api(libs.okhttp)
    implementation(libs.okhttp.dnsoverhttps) // optional encrypted DNS (Settings › DNS)

    testImplementation(libs.okhttp.mockwebserver)
}
