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

# OkHttp & Okio
-keepattributes Exceptions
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

# Apache POI (OOXML) & XMLBeans & Aalto StAX (v3.6.7)
-keep class schemaorg_apache_xmlbeans.system.** { *; }
-keep class !org.apache.poi.xwpf.usermodel.XWPFSignatureLine*,!org.apache.poi.xwpf.usermodel.XWPFTheme,org.apache.poi.xwpf.** { *; }
-keep class org.apache.poi.xwpf.usermodel.XWPFTheme {
    public <init>(...);
    public java.lang.String getName();
    public void setName(java.lang.String);
    public org.openxmlformats.schemas.drawingml.x2006.main.CTColor getCTColor(java.lang.String);
    public java.lang.String getMajorFont();
    public java.lang.String getMinorFont();
    protected void onDocumentRead();
    protected void commit();
    public void setTheme(org.openxmlformats.schemas.drawingml.x2006.main.CTOfficeStyleSheet);
}
-keep class !org.apache.poi.xssf.usermodel.XSSFSignatureLine*,!org.apache.poi.xssf.extractor.XSSFImportFromXML*,org.apache.poi.xssf.** { *; }
-keep class org.apache.poi.ss.** { *; }
-keep class !org.apache.poi.ooxml.extractor.POIXMLExtractorFactory,!org.apache.poi.ooxml.util.XPathHelper,org.apache.poi.ooxml.** { *; }
-keep class org.apache.poi.openxml4j.** { *; }
-keep class org.openxmlformats.schemas.wordprocessingml.** { *; }
-keep class org.openxmlformats.schemas.spreadsheetml.** { *; }
-keep class org.openxmlformats.schemas.drawingml.** { *; }
-keep class org.openxmlformats.schemas.officeDocument.** { *; }
-keepclassmembers class * extends org.apache.poi.ooxml.POIXMLDocument {
    *** parse(...);
}
-keepclassmembers class * extends org.apache.xmlbeans.XmlObject {
    public static ** newInstance(...);
    public static ** parse(...);
}
-keep class com.fasterxml.aalto.stax.InputFactoryImpl { <init>(); }
-keep class com.fasterxml.aalto.stax.OutputFactoryImpl { <init>(); }
-keep class com.fasterxml.aalto.stax.EventFactoryImpl { <init>(); }
-dontwarn org.apache.poi.**
-dontwarn org.apache.poi.xslf.**
-dontwarn org.apache.xmlbeans.**
-dontwarn org.openxmlformats.schemas.**
-dontwarn org.apache.logging.log4j.**
-dontwarn javax.xml.stream.**
-dontwarn javax.imageio.**
-dontwarn java.awt.**
-dontwarn org.w3c.dom.**
-dontwarn com.fasterxml.aalto.**
-dontwarn org.codehaus.stax2.**
-dontwarn org.apache.commons.codec.**
-dontwarn org.apache.commons.compress.**

# PdfBox-Android (v3.6.7)
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.tom_roush.fontbox.**
-dontwarn com.tom_roush.harmony.**

