# kotlinx.serialization: keep generated serializers
-keepclasseswithmembers class **$$serializer { *; }
-keepclassmembers class moe.cloudy.android.** { *** Companion; }
-keepclasseswithmembers class moe.cloudy.android.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class moe.cloudy.android.**$$serializer { *; }
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
