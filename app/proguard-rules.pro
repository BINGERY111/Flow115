-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes *Annotation*,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,RuntimeVisibleTypeAnnotations

# Preserve Gson models & @SerializedName fields under R8 Full Mode
-keep class com.flow115.app.data.model.** { *; }
-keep class com.flow115.app.data.update.** { *; }
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken

# Preserve Retrofit suspend service signatures
-keep interface com.flow115.app.data.network.Api115Service { *; }
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-keepclassmembers class * {
    @retrofit2.http.* <methods>;
}

# Preserve Media3 FFmpeg audio decoder (loaded via reflection & JNI by DefaultRenderersFactory)
-keep class androidx.media3.decoder.ffmpeg.** { *; }
-keepclasseswithmembernames class androidx.media3.decoder.ffmpeg.** {
    native <methods>;
}
-keep class androidx.media3.decoder.** { *; }
-dontwarn androidx.media3.decoder.ffmpeg.**

# Preserve Media3 & OkHttp optional references
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
