# RojKit R8 / ProGuard rules for smaller, faster release builds

# Preserve line numbers for readable crash reports without leaking source paths
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Firestore & annotated data models
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class com.example.data.** {
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
    <init>(...);
}

# Google Credential Manager & Identity
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# OkHttp optional platform classes (avoid missing-class R8 warnings)
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Room entities/DAOs
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }

# ZXing barcode library
-dontwarn com.google.zxing.**

# OpenVPN3 native JNI bridge & VPNProtocols runtime
-keep class net.openvpn.ovpn3.** { *; }
-keep class com.tim.openvpn.** { *; }
-keep class com.tim.basevpn.** { *; }
-dontwarn io.insert.koin.**
-dontwarn com.tencent.mmkv.**

