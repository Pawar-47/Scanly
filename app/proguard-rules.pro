# PDFBox (Apache PDFBox port) ---------------------------------------------------
# Keep the optional Apache commons pieces it references; nothing to strip.
-keep class com.tom_roush.pdfbox.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn org.apache.commons.logging.**
-dontwarn org.bouncycastle.**
-keep class org.bouncycastle.** { *; }
-dontwarn javax.**

# ML Kit ---------------------------------------------------------------------
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-keep class com.google.android.gms.internal.mlkit_vision_text** { *; }

# Room -----------------------------------------------------------------------
-keep class * extends androidx.room.RoomDatabase { *; }
-dontwarn androidx.room.paging.**

# Kotlin metadata used reflectively by coroutines/Compose internals
-keepclassmembers class kotlin.Metadata { public <methods>; }


# Tesseract4Android reaches its native library through JNI, so the wrapper classes must keep
# their names in a minified release build.
-keep class com.googlecode.tesseract.android.** { *; }

# TensorFlow Lite (LiteRT) ---------------------------------------------------
# The interpreter is a thin Java shell over a native library reached over JNI; renaming or stripping
# its members breaks the native registration at runtime, and the failure only appears in a release build.
-keep class org.tensorflow.lite.** { *; }
-dontwarn org.tensorflow.lite.**
