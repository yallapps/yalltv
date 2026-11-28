plugins {
    alias(libs.plugins.yalltv.jvm.library)
}

dependencies {
    api(libs.junit4)
    api(libs.kotlinx.coroutines.test)
    api(libs.androidx.datastore.preferences.core)
    api(projects.domain)
}
