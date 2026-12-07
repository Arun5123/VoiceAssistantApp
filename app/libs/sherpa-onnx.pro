# Voice lock (features/voiceid) uses sherpa-onnx's speaker-embedding classes. The native library
# reads the config's fields by name over JNI, so these few classes keep their member names; the
# rest of the AAR (speech recognition, TTS, VAD...) is unused and R8 removes it.
-keep class com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractor { *; }
-keep class com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractorConfig { *; }
-keep class com.k2fsa.sherpa.onnx.OnlineStream { *; }
