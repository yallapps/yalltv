plugins {
    alias(libs.plugins.yalltv.android.feature)
}

dependencies {
    implementation(libs.androidx.activity.compose) // document picker for local playlist and guide files

    testImplementation(libs.robolectric)
}
