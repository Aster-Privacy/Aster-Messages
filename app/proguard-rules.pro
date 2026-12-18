-keepattributes *Annotation*, InnerClasses, Signature, Exceptions
-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation

-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static java.lang.String getStackTraceString(java.lang.Throwable);
}

-keep class org.astermail.android.crypto.CryptoNative { *; }

-keepattributes RuntimeVisibleAnnotations
-keep,includedescriptorclasses class org.astermail.messages.**$$serializer { *; }
-keepclassmembers class org.astermail.messages.** {
    *** Companion;
}
-keepclasseswithmembers class org.astermail.messages.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-dontwarn kotlinx.serialization.**
-dontwarn okhttp3.**
-dontwarn okio.**
