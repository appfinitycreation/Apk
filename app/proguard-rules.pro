# Preserve serialization metadata & annotations for kotlinx.serialization and Room
-keepattributes *Annotation*,InnerClasses,Signature

# Scoped keep rules for kotlinx.serialization models & navigation routes
-keep,includedescriptorclasses class com.example.domain.model.**$$serializer { *; }
-keepclassmembers class com.example.domain.model.** { *** Companion; }
-keepclasseswithmembers class com.example.domain.model.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.example.ui.navigation.**$$serializer { *; }
-keepclassmembers class com.example.ui.navigation.** { *** Companion; }
-keepclasseswithmembers class com.example.ui.navigation.** { kotlinx.serialization.KSerializer serializer(...); }

# Preserve Firestore @Keep models (redundant safety alongside consumer rules)
-keep @androidx.annotation.Keep class * {
    <fields>;
    <init>(...);
}

# Preserve JNI native methods, AIDL, and Aptoide payflow/billing serialization models
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}
-keep class com.appcoins.billing.** { *; }
-keep class com.aptoide.sdk.billing.payflow.** { *; }
-keep class com.aptoide.sdk.billing.models.** { *; }
-keep class com.aptoide.sdk.billing.webpayment.** { *; }

# Strip noisy debug logging in shrunk builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
