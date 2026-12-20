# LiteRT-LM uses JNI callbacks into these classes.
-keep class com.google.ai.edge.litertlm.** { *; }
# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**

# MediaPipe tasks (hand tracking, object spotter) read protobuf-lite fields by name through reflection; renaming or removing them
# crashes model loading in release builds ("Field platform_ ... not found").
-keep class com.google.mediapipe.** { *; }
-keep class com.google.protobuf.** { *; }
-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }
-dontwarn com.google.mediapipe.**
-dontwarn com.google.protobuf.**

# Open-source app: obfuscation buys nothing and breaks libraries that look classes up by name (MediaPipe's native loader:
# "no caller found on the stack"). Code is still shrunk and optimised, and crash traces stay readable.
-dontobfuscate

# Flogger (used by MediaPipe) finds its caller by inspecting the stack; R8 inlining removes the frame it looks for
# ("no caller found on the stack for: FluentLogger"). Keep it and stop it being inlined into callers.
-keep class com.google.common.flogger.** { *; }
-keep class com.google.common.flogger.backend.** { *; }
-dontwarn com.google.common.flogger.**
-keepclassmembers class com.google.common.flogger.FluentLogger { *; }
