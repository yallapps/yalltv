plugins {
    alias(libs.plugins.yalltv.android.library)
    alias(libs.plugins.yalltv.android.compose)
}

dependencies {
    api(libs.androidx.compose.foundation)
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.ui.graphics)
    api(libs.androidx.compose.material3)
    api(libs.androidx.tv.material)
    implementation(libs.coil.compose)
    implementation(libs.zxing.core) // QR code encoding only (pairing links); no camera, no scanning
}
