plugins {
    alias(libs.plugins.yalltv.android.library)
    alias(libs.plugins.yalltv.android.hilt)
    alias(libs.plugins.yalltv.android.room)
}

android {
    // Exported schemas let MigrationTestHelper verify every migration on the JVM (Robolectric).
    sourceSets.getByName("test").assets.srcDir("$projectDir/schemas")
}

dependencies {
    implementation(libs.kotlinx.coroutines.android)
    api(libs.androidx.room.paging)

    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.androidx.paging.testing)
}
