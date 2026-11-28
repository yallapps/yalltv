plugins {
    alias(libs.plugins.yalltv.android.library)
    alias(libs.plugins.yalltv.android.hilt)
}

dependencies {
    implementation(projects.core.common)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(projects.core.testing)
}
