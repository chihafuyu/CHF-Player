# CHF Player — release keep rules (R8).
# Broad keeps for our own serializable models so kotlinx.serialization
# (generated $$serializer classes live in the same packages) always works.

-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*

# Our DTOs and local entities
-keep class com.chfplayer.app.data.remote.** { *; }
-keep class com.chfplayer.app.data.local.** { *; }

# kotlinx.serialization runtime helpers
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class ** {
    <fields>;
}
-keep @kotlinx.serialization.Serializable class ** { *; }
-keep class **$$serializer { *; }
-keep class **$Companion { *; }
