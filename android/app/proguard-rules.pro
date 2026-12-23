# Keep sherpa-onnx JNI classes and native bridge intact under R8/ProGuard.
-keep class com.k2fsa.sherpa.onnx.** { *; }
-dontwarn com.k2fsa.sherpa.onnx.**
