# App-specific R8 rules.

# The vendored whisper.cpp library binds to this object through JNI, so neither
# the class nor its native method names may be renamed.
-keep class com.sabbeh.data.asr.whisper.WhisperNative { *; }
