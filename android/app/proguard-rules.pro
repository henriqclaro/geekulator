# Add project specific ProGuard rules here.

# JNA (used by UniFFI Kotlin bindings)
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.Structure {
    public <fields>;
}
-keepclasseswithmembers class * {
    native <methods>;
}
-dontwarn java.awt.**
-dontwarn java.beans.**
-dontwarn com.sun.jna.platform.**

# UniFFI generated bindings (com.geekulator.app.ffi)
-keep class com.geekulator.app.ffi.** { *; }
