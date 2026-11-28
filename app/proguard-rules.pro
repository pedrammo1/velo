-dontobfuscate
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable

# Velo Room & Models
-keep class dev.velo.downloader.data.db.** { *; }

# youtubedl-android, FFmpeg, Commons Compress (reflective ZipFile), Commons IO, Jackson
-keep class com.yausername.** { *; }
-dontwarn com.yausername.**
-keep class org.apache.commons.compress.** { *; }
-dontwarn org.apache.commons.compress.**
-keep class org.apache.commons.io.** { *; }
-dontwarn org.apache.commons.io.**
-keep class com.fasterxml.jackson.** { *; }
-dontwarn com.fasterxml.jackson.**
-dontwarn okio.**
-dontwarn javax.annotation.**
