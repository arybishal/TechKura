-dontwarn org.json.**
# sherpa-onnx JNI + voice pack extraction: keep native-bound classes
-keep class com.k2fsa.sherpa.onnx.** { *; }
-keep class org.apache.commons.compress.archivers.tar.** { *; }
-keep class org.apache.commons.compress.compressors.bzip2.** { *; }
-dontwarn org.apache.commons.compress.**
-keep class org.apache.commons.io.** { *; }
-keep class org.apache.commons.lang3.** { *; }
