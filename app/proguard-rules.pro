# App-specific R8 rules.

# ONNX Runtime resolves these classes and members from JNI by their original
# names. If R8 renames TensorInfo, the first OrtSession.run() aborts the process
# with "JNI DETECTED ERROR IN APPLICATION: java_class == null" instead of
# throwing a catchable exception.
-keep class ai.onnxruntime.** { *; }

# Vosk is likewise entered through JNI and looked up by class name.
-keep class org.vosk.** { *; }
