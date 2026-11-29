import java.net.URI

plugins {
    alias(libs.plugins.yalltv.android.application)
    alias(libs.plugins.yalltv.android.compose)
    alias(libs.plugins.yalltv.android.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.yallapps.yalltv"

    defaultConfig {
        applicationId = "com.yallapps.yalltv"
        versionCode = providers.gradleProperty("yalltv.versionCode").get().toInt()
        versionName = providers.gradleProperty("yalltv.versionName").get()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Voluntary donation pages (empty = not shown). See supportLink() below.
        buildConfigField("String", "SUPPORT_KOFI_URL", "\"${supportLink("kofiUrl", "YALLTV_SUPPORT_KOFI_URL", setOf("ko-fi.com"))}\"")
        buildConfigField("String", "SUPPORT_PAYPAL_URL", "\"${supportLink("paypalUrl", "YALLTV_SUPPORT_PAYPAL_URL", setOf("paypal.me", "www.paypal.me", "www.paypal.com", "paypal.com"))}\"")
    }

    // Release signing is injected by CI (or a developer machine) through environment variables.
    // Nothing secret is ever committed; without these variables the release APK is left unsigned.
    val keystorePath = System.getenv("YALLTV_KEYSTORE_PATH")
    val releaseSigning = if (!keystorePath.isNullOrBlank()) {
        signingConfigs.create("release") {
            storeFile = file(keystorePath)
            storePassword = System.getenv("YALLTV_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("YALLTV_KEY_ALIAS")
            keyPassword = System.getenv("YALLTV_KEY_PASSWORD")
        }
    } else {
        null
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = releaseSigning
        }
    }

    lint {
        checkDependencies = true
        abortOnError = true
        warningsAsErrors = false
        // Version-upgrade hints are handled deliberately through the version catalog, not by lint.
        disable += setOf("GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable")
    }
}

dependencies {
    implementation(projects.core.common)
    implementation(projects.core.data)
    implementation(projects.core.designsystem)
    implementation(projects.core.network)
    implementation(projects.core.updates)
    implementation(projects.core.companion)
    implementation(projects.core.tvhome)
    implementation(projects.core.reminders)
    implementation(projects.core.player) // offline downloads (DownloadRepository binding)
    implementation(projects.domain)

    implementation(projects.feature.home)
    implementation(projects.feature.player)
    implementation(projects.feature.sources)
    implementation(projects.feature.live)
    implementation(projects.feature.movies)
    implementation(projects.feature.series)
    implementation(projects.feature.search)
    implementation(projects.feature.settings)
    implementation(projects.feature.profiles)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.tv.material)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    // Test-only replacements of the persistence modules (in-memory DB, temp DataStore files).
    testImplementation(projects.core.testing)
    testImplementation(projects.core.database)
    testImplementation(projects.core.datastore)
    testImplementation(projects.core.security)
    testImplementation(libs.androidx.datastore.preferences)
    testImplementation(libs.androidx.room.runtime)
    testImplementation(libs.hilt.android.testing)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.androidx.test.core)
    kspTest(libs.hilt.compiler)
}

/**
 * Reads `yalltv.support.<name>` from Gradle properties, else the given environment variable.
 * Only an HTTPS address on one of [hosts] is accepted, so a typo or a foreign link fails the build
 * instead of shipping. Empty is allowed (the support screen then shows no link).
 */
fun supportLink(name: String, env: String, hosts: Set<String>): String {
    val value = (providers.gradleProperty("yalltv.support.$name").orNull ?: System.getenv(env) ?: "").trim()
    if (value.isEmpty()) return value
    val uri = runCatching { URI(value) }.getOrNull()
    require(uri != null && uri.scheme == "https" && uri.host?.lowercase() in hosts && uri.userInfo == null && value.none { it == '"' || it == '\\' ||it.isWhitespace() }) {
        "Invalid support link $name: an https:// address on ${hosts.joinToString()} is required"
    }
    return value
}
