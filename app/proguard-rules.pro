-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

# Compile-time-only annotations referenced by Google Tink (androidx.security:security-crypto)
-dontwarn com.google.errorprone.annotations.**

# Strip verbose/debug logging calls in release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
