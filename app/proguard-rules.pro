# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

-keep class com.decent.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}

# Abaikan dependensi opsional SFTP (JSch) dari decent-usb-audio-wrapper-media3
-dontwarn com.jcraft.jsch.**

# Pertahankan kelas dan callback JNI agar tidak di-obfuscate/dihapus R8
-keep class com.decent.usbaudio.** { *; }
-keep class androidx.media3.decoder.ffmpeg.** { *; }
-keep class androidx.media3.decoder.flac.** { *; }
-keep class androidx.media3.extractor.FlacStreamMetadata { *; }
-keep class androidx.media3.extractor.FlacStreamMetadata$* { *; }
-keep class androidx.media3.extractor.metadata.** { *; }
-keep class androidx.media3.common.Metadata { *; }
-keep class androidx.media3.common.Metadata$* { *; }
