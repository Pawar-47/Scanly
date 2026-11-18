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
