plugins {
    alias(libs.plugins.yalltv.jvm.library)
}

// XMLTV parsing on top of the XmlPullParser API. Android ships the implementation (kXML), so the
// API is compile-only here and tests use the same kXML implementation.
dependencies {
    implementation(libs.kotlinx.coroutines.core)
    compileOnly(libs.xmlpull)

    testImplementation(libs.kxml2)
}
