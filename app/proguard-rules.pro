-keepattributes *Annotation*,InnerClasses
-dontnote kotlinx.serialization.**

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.pixelart.model.**$$serializer { *; }
-keepclassmembers class com.example.pixelart.model.** {
    *** Companion;
}
-keep,includedescriptorclasses class com.example.pixelart.data.**$$serializer { *; }
-keepclassmembers class com.example.pixelart.data.** {
    *** Companion;
}
