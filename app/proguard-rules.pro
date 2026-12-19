# Keep debuggable stack-trace & reflection metadata
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions,SourceFile,LineNumberTable
-printconfiguration build/outputs/mapping/release/configuration.txt

# Keep Kotlin Metadata & Firestore model classes serialized via reflection
-keep class kotlin.Metadata { *; }

# Gradual R8 hardening (v3.6.2):
# Blanket `com.example.**` keep rule removed so UI, report, util, worker, and domain logic
# are shrunk and obfuscated while reflection boundaries remain explicitly protected.
-keep class com.example.data.model.** { *; }
-keepclassmembers class com.example.data.model.** { *; }
-keep class com.example.data.repository.** { *; }
-keepclassmembers class com.example.data.repository.** { *; }

# Moshi KotlinJsonAdapterFactory reflection DTOs for Backup/Restore JSON
-keep class com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory { *; }
-keep class com.example.domain.governance.SimlabBackupBundle { *; }
-keepclassmembers class com.example.domain.governance.SimlabBackupBundle { *; }
-keep class com.example.domain.governance.Backup*Dto { *; }
-keepclassmembers class com.example.domain.governance.Backup*Dto { *; }

# Strip verbose & debug logs in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}

# WorkManager / Room (fix crash v3.4.1: NoSuchMethodException WorkDatabase_Impl.<init>):
# Room membuat WorkDatabase_Impl lewat refleksi (getDeclaredConstructor().newInstance()).
# R8 full mode TIDAK lagi menjaga default constructor secara implisit,
# jadi <init>() harus di-keep eksplisit. Room hanya transitif via work-runtime.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class androidx.work.impl.WorkDatabase_Impl { <init>(); }

# Keep Firebase / Firestore / App Check / Play Integrity / Auth / Messaging classes
-keepclassmembers class * {
    @com.google.firebase.firestore.* <fields>;
    @com.google.firebase.firestore.* <methods>;
}
-keepnames class com.google.firebase.firestore.IgnoreExtraProperties
-keepnames class com.google.firebase.firestore.PropertyName
-keepnames class com.google.firebase.firestore.DocumentId
-keepnames class com.google.firebase.firestore.ServerTimestamp
-dontwarn com.google.firebase.appcheck.debug.**

# Retrofit & OkHttp
-dontwarn retrofit2.**
-keepattributes Exceptions
-keepclassmembers class * {
    @retrofit2.http.* <methods>;
}
-dontwarn okhttp3.**
-dontwarn okio.**

# Moshi
-keepclassmembers class * {
    @com.squareup.moshi.* <fields>;
    @com.squareup.moshi.* <methods>;
}

# Credential Manager & Google Identity
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# Biometric
-keep class androidx.biometric.** { *; }

# ML Kit Barcode Scanning & CameraX
-keep class com.google.mlkit.vision.barcode.** { *; }
-dontwarn com.google.mlkit.**
-keep class androidx.camera.** { *; }
