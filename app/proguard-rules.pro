# Velo ProGuard / R8 Rules
-keep class dev.velo.downloader.data.db.** { *; }

# youtubedl-android & Jackson / Commons IO
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-dontwarn com.fasterxml.jackson.**
-dontwarn org.apache.commons.**
-dontwarn okio.**
-dontwarn javax.annotation.**
