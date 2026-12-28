# Keep kotlinx.serialization generated serializers.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class * {
    public static ** Companion;
}

# Keep @Serializable models and their generated serializers for JSON (de)serialization.
-keep,includedescriptorclasses class com.huagong.erp.nativeapp.data.**$$serializer { *; }
-keepclassmembers class com.huagong.erp.nativeapp.data.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}

# WorkManager instantiates workers by class name from its database.
-keep class com.huagong.erp.nativeapp.data.NotificationWorker { <init>(...); }

# OkHttp platform hooks referenced only on some Android versions.
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
