# VoxAegis ProGuard / R8 Keep Rules

# Keep manifest entrypoints
-keep public class com.voxaegis.app.VoxAegisApplication
-keep public class com.voxaegis.app.MainActivity
-keep public class com.voxaegis.app.service.VoxAegisCallScreeningService

# ONNX Runtime Mobile JNI & Java API
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# Retrofit 2 & OkHttp 3
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn javax.annotation.**
-dontwarn kotlin.Unit
-dontwarn retrofit2.Platform
-dontwarn okhttp3.**
-dontwarn okio.**

# Gson DTOs & Domain models persisted via Gson JSON
-keep class com.voxaegis.app.data.remote.** { *; }
-keep class com.voxaegis.app.domain.model.** { *; }
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Room Database, Entities, DAOs, and TypeConverters
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep class com.voxaegis.app.data.local.** { *; }
