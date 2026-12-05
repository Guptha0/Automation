# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# Preserve Application, Services, Receivers, Widget, and Enum names referenced via XML/reflection/serialization
-keep class com.jens.automation2.AutomationApplication { *; }
-keep class com.jens.automation2.AutomationService { *; }
-keep class com.jens.automation2.AutomationCallScreeningService { *; }
-keep class com.jens.automation2.PanicReceiver { *; }
-keep class com.jens.automation2.CallScreeningTileService { *; }
-keep class com.jens.automation2.CallScreeningWidgetProvider { *; }
-keep class com.jens.automation2.TermuxResultReceiver { *; }
-keep class com.jens.automation2.DeviceAdmin { *; }
-keep class com.jens.automation2.FileShareProvider { *; }
-keep class com.jens.automation2.MyAccessibilityService { *; }
-keep class com.jens.automation2.receivers.** { *; }
-keep class com.jens.automation2.location.** { *; }

-keepclassmembers enum com.jens.automation2.Trigger$Trigger_Enum {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keepclassmembers enum com.jens.automation2.Action$Action_Enum {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Preserve EncryptedSharedPreferences / Tink / Keystore crypto internals if stripped by R8
-keep class androidx.security.crypto.** { *; }
-dontwarn androidx.security.crypto.**
-dontwarn com.google.crypto.tink.**
-dontwarn org.joda.time.**
-dontwarn com.google.android.gms.**

# Strip debug/verbose/info android.util.Log calls from release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}