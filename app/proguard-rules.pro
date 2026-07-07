# PDF Note ProGuard Rules

# Keep PDFium native library JNI methods only
-keepclassmembers class com.pdfnote.renderer.PdfRenderer {
    private static native <methods>;
}
-keepclassmembers class com.pdfnote.renderer.StreamingPdfRenderer {
    private static native <methods>;
}
-keepclassmembers class com.pdfnote.renderer.NativeRendererBridge {
    private static native <methods>;
}

# Keep Room entities
-keep class com.pdfnote.storage.entity.** { *; }

# Keep serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers @kotlinx.serialization.Serializable class ** {
    *** Companion;
}
-keepclasseswithmembers class **$$serializer {
    *** INSTANCE;
}

# Optimize
-optimizations !code/simplification/advanced,!field/*,!class/merging/*
-optimizationpasses 5
