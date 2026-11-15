-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

-keepclassmembers @kotlinx.serialization.Serializable class com.cyberav3s.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class com.cyberav3s.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-dontwarn com.gemalto.jp2.**            # pdfbox-android: JPEG 2000 decoder
-dontwarn org.bouncycastle.**           # pdfbox-android: encrypted PDFs (optional provider)
-dontwarn com.github.luben.zstd.**      # commons-compress: zstd
-dontwarn org.brotli.dec.**             # commons-compress: brotli
-dontwarn org.objectweb.asm.**          # commons-compress: pack200
-dontwarn org.osgi.framework.**
-dontwarn org.slf4j.impl.**             # junrar logging binding
-dontwarn javax.annotation.**

-keep class net.sf.sevenzipjbinding.** { *; }
-keep class com.github.luben.zstd.** { *; }

-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }

-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

-keep class net.schmizz.** { *; }
-keep class com.hierynomus.** { *; }
-keep class org.bouncycastle.** { *; }
-dontwarn net.schmizz.**
-dontwarn com.hierynomus.**
-dontwarn org.slf4j.**
-dontwarn javax.naming.**
-dontwarn sun.security.**
-dontwarn org.ietf.jgss.**
-dontwarn com.jcraft.jzlib.**
-dontwarn net.i2p.crypto.eddsa.**
-dontwarn org.apache.commons.net.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**

-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }
-keep enum com.cyberav3s.** {
    <fields>;
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
