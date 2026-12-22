# Keep Kotlinx Serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.auramusic.player.**$$serializer { *; }
-keepclassmembers class com.auramusic.player.** {
    *** Companion;
}
-keepclasseswithmembers class com.auramusic.player.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.auramusic.player.data.model.** { *; }
-keep class com.auramusic.player.download.** { *; }

# Keep youtubedl-android and bundled FFmpeg/Python/Commons-Compress/Jackson wrappers
-keep class com.yausername.** { *; }
-keep class io.github.junkfood02.** { *; }
-keep class org.apache.commons.compress.** { *; }
-keep class org.apache.commons.io.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keep class * implements org.apache.commons.compress.archivers.zip.ZipExtraField { *; }

-dontwarn com.yausername.**
-dontwarn io.github.junkfood02.**
-dontwarn org.apache.commons.compress.**
-dontwarn org.apache.commons.io.**
-dontwarn com.fasterxml.jackson.**
-dontwarn java.nio.file.**
-dontwarn javax.xml.**
-dontwarn org.w3c.dom.**

-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations
-keepclassmembers class * extends java.lang.Enum {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
