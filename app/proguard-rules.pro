# YallTV R8 rules. Libraries (Hilt, Room, Navigation, kotlinx.serialization) ship their own consumer rules.

# Strip verbose/debug logging from release builds so nothing sensitive can leak through logcat.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# jcifs-ng (SMB shares): loads parts of itself by name; optional logging and servlet classes are absent on Android.
-keep class jcifs.** { *; }
-dontwarn jcifs.**
-dontwarn javax.servlet.**
-dontwarn org.slf4j.**
-dontwarn org.bouncycastle.**

# Type-safe navigation routes are serialized by kotlinx.serialization.
-keep @kotlinx.serialization.Serializable class com.yallapps.yalltv.** { *; }
