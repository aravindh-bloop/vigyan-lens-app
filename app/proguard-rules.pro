# LiteRT-LM uses JNI callbacks into these classes.
-keep class com.google.ai.edge.litertlm.** { *; }
# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
