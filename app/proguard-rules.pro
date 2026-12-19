# Kurtflix R8 rules

# Keep the Jellyfin data classes and their generated JSON serializers.
-keepattributes *Annotation*, InnerClasses, Signature
-keep class com.kurtflix.tv.data.** { *; }
-keep,includedescriptorclasses class com.kurtflix.tv.**$$serializer { *; }
-keepclassmembers class com.kurtflix.tv.** {
    *** Companion;
}
-keepclasseswithmembers class com.kurtflix.tv.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp optional platform classes
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn org.slf4j.**
