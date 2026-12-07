# Keep PDFBox Android & BouncyCastle classes used via reflection for PDF parsing/encryption/rendering
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.tom_roush.fontbox.**

# Keep Firebase AI Logic / App Check / reCAPTCHA / ML Kit Play Services reflection entrypoints
-keep class com.google.firebase.ai.** { *; }
-keep class com.google.firebase.appcheck.** { *; }
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**

# Keep Google Mobile Ads & UMP consent classes
-keep class com.google.android.gms.ads.** { *; }
-keep class com.google.android.ump.** { *; }
-dontwarn com.google.android.gms.ads.**
-dontwarn com.google.android.ump.**

# Preserve stack traces with line numbers for local crash logging
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
