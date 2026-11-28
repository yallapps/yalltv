plugins {
    alias(libs.plugins.yalltv.android.feature)
}

dependencies {
    implementation(libs.androidx.paging.compose)

    testImplementation(libs.androidx.paging.testing)
    testImplementation(libs.robolectric)
}
