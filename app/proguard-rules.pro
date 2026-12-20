# ProGuard rules for the release build.
-keepattributes *Annotation*, InnerClasses, EnclosingMethod, Signature, Exceptions

# kotlinx.serialization
-keep class kotlinx.serialization.** { *; }
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keep class * implements kotlinx.serialization.KSerializer { *; }

# Compose
-keep class androidx.compose.** { *; }
-dontwarn androidx.compose.**

# AndroidX core
-keep class androidx.core.** { *; }

# Keep data classes used in JSON
-keep class app.linkedinagent.** { *; }

# Remove logging in release
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}