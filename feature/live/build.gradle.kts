plugins {
    alias(libs.plugins.yalltv.android.feature)
}

dependencies {
    implementation(libs.androidx.paging.compose)
    implementation(libs.androidx.activity.compose) // notification permission request for reminders
    implementation(libs.androidx.core.ktx)

    testImplementation(libs.androidx.paging.testing)
}
