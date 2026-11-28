plugins {
    alias(libs.plugins.yalltv.jvm.library)
    alias(libs.plugins.ksp)
}

dependencies {
    api(projects.core.common)
    api(libs.androidx.paging.common) // PagingData in repository contracts (pure JVM artifact)
    // Generates factories for @Inject use cases so Hilt can provide them from the app graph.
    ksp(libs.dagger.compiler)

    testImplementation(projects.core.testing)
}
