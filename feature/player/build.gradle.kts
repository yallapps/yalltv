plugins {
    alias(libs.plugins.yalltv.android.feature)
}

dependencies {
    implementation(projects.core.player)
    implementation(libs.androidx.core.ktx)
}
