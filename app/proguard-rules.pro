# Snowflake R8 / ProGuard rules

-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations

# Protobuf Lite
-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }

# kotlinx.serialization (models, nav routes, DataStore JSON payloads)
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class **$$serializer {
    *;
}
-keep @kotlinx.serialization.Serializable class ** { *; }
-keep class com.rcmiku.ncmapi.model.** { *; }
-keep class com.rcmiku.ncmapi.api.** { *; }
-keep class com.rcmiku.ncmapi.afp.** { *; }
-keep class com.rcmiku.music.data.DislikedTrack { *; }
-keep class com.rcmiku.music.data.RecognizeHistoryEntry { *; }
-keep class com.rcmiku.music.constants.MediaSessionConstants { *; }
-keep class com.rcmiku.music.ui.navigation.** { *; }
-keepclassmembers class kotlinx.serialization.** { *; }
-dontwarn kotlinx.serialization.**

# Ktor / OkHttp / SLF4J
-dontwarn org.slf4j.**
-dontwarn io.ktor.**
-dontwarn okhttp3.**
-dontwarn okio.**
-keepattributes EnclosingMethod
-keep class io.ktor.** { *; }
-keep class okhttp3.** { *; }

# Media3 / ExoPlayer
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Hilt / Dagger
-keep class dagger.hilt.** { *; }
-keep class * extends dagger.hilt.android.HiltAndroidApp { *; }
-keep class **_HiltComponents* { *; }
-keep class **_GeneratedInjector { *; }

# ZXing QR core
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**

# Haze blur library
-dontwarn dev.chrisbanes.haze.**

# Keep DataStore serializers & Kotlin reflection metadata
-keep class * extends androidx.datastore.core.Serializer { *; }
-dontwarn kotlin.reflect.**
-dontwarn org.bouncycastle.**
-dontwarn java.lang.management.**
