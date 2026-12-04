# Annotations some libraries (Guava) reference but never need at runtime.
-dontwarn com.google.errorprone.annotations.**
-dontwarn com.google.j2objc.annotations.**
-dontwarn javax.annotation.**
-dontwarn org.checkerframework.**
-dontwarn afu.org.checkerframework.**

# Tokkip's assistant: both engines reach into their Kotlin classes from native
# code by name, so R8 must keep them as they are.
-keep class com.google.ai.edge.litertlm.** { *; }
-keep class com.k2fsa.sherpa.onnx.** { *; }
-dontwarn com.google.ai.edge.litertlm.**
# commons-compress: only bzip2 and tar are used; the rest pulls optional libraries.
-dontwarn org.apache.commons.compress.**
-dontwarn org.brotli.dec.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.tukaani.xz.**
-dontwarn org.objectweb.asm.**
# Tokkip's tools (assistant/TokkipTools.kt) are plain JSON: no reflection to keep.

# Android Auto: the Car App Library sends its templates to the car by reflecting
# over their fields, so R8 must leave them as they are. And in Tokkip's own
# code, keep names and line numbers so an error in the car (car/CarDiag.kt)
# says where it happened.
-keep class androidx.car.app.** { *; }
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod
-keepnames class mx.loperstack.tokkip.** { *; }
