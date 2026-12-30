# Keep annotations and line numbers for readable crash traces
-keepattributes *Annotation*,SourceFile,LineNumberTable

# Media3 / ExoPlayer / Transformer reflection safety
-keepclassmembers class androidx.media3.** {
    <init>(...);
}
-keep class androidx.media3.effect.** { *; }
-keep class androidx.media3.transformer.** { *; }
-keep class androidx.media3.inspector.** { *; }
-keep class androidx.media3.muxer.** { *; }
