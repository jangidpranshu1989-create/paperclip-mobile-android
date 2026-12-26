# Keep kotlinx.serialization serializers
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt
-keep,includedescriptorclasses class ing.paperclip.mobile.**$$serializer { *; }
-keepclassmembers class ing.paperclip.mobile.** {
    *** Companion;
}
-keepclasseswithmembers class ing.paperclip.mobile.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase
