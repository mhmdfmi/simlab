# Keep debuggable stack-trace metadata
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions

# Keep Kotlin Metadata & Firestore model classes serialized via reflection
-keep class kotlin.Metadata { *; }
-keep class com.example.data.model.** { *; }
-keepclassmembers class com.example.data.model.** { *; }
-keep class com.example.data.repository.** { *; }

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
