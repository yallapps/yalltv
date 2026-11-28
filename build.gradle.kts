// Root build file: plugins are declared here (not applied) so every module shares one classpath.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.room) apply false
}

// One entry point for every unit test: Android modules (debug variant) and pure Kotlin modules.
tasks.register("unitTest") {
    group = "verification"
    description = "Runs all unit tests (JVM + Robolectric) across every module."
    dependsOn(
        subprojects.map { project ->
            project.tasks.matching { task ->
                task.name == "testDebugUnitTest" || (task.name == "test" && project.plugins.hasPlugin("org.jetbrains.kotlin.jvm"))
            }
        },
    )
}
