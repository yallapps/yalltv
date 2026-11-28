plugins {
    alias(libs.plugins.yalltv.jvm.library)
}

dependencies {
    api(libs.kotlinx.coroutines.core)
    api(libs.dagger) // javax.inject annotations only; no Android dependency
}
