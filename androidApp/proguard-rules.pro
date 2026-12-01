# Keep Kotlin Serialization & models
-keepattributes *Annotation*,InnerClasses,Signature,Exceptions
-dontnote kotlinx.serialization.SerializationKt
-keep,includedescriptorclasses class com.hereip.herelist.**$$serializer { *; }
-keepclassmembers class com.hereip.herelist.** {
    *** Companion;
}
-keepclasseswithmembers class com.hereip.herelist.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep InnerTubeX, cipher service, Ktor & Media3
-keep class com.metrolist.innertubex.** { *; }
-keepclassmembers class com.metrolist.innertubex.** { *; }
-keep class io.ktor.** { *; }
-keep class androidx.media3.** { *; }
-keep class com.hereip.herelist.player.** { *; }

# Keep OkHttp / Okio / Android AudioEffect without warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn io.ktor.**
-dontwarn org.slf4j.**
-dontwarn javax.naming.**
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
