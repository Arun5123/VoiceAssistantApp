package com.example.voiceassistant.features.tts;

/** Descriptor for an offline high-quality Sherpa-ONNX VITS TTS voice pack. */
public final class TtsVoice {
    public final String id;
    public final String lang;
    public final String langName;
    public final String label;
    public final String gender;
    public final String modelUrl;
    public final String tokensUrl;
    public final boolean needsEspeak;
    public final long modelBytes;
    public final long tokensBytes;

    TtsVoice(String id, String lang, String langName, String label, String gender,
             String modelUrl, String tokensUrl, boolean needsEspeak,
             long modelBytes, long tokensBytes) {
        this.id = id;
        this.lang = lang;
        this.langName = langName;
        this.label = label;
        this.gender = gender;
        this.modelUrl = modelUrl;
        this.tokensUrl = tokensUrl;
        this.needsEspeak = needsEspeak;
        this.modelBytes = modelBytes;
        this.tokensBytes = tokensBytes;
    }

    public int approxMb() {
        long extra = needsEspeak ? TtsVoiceCatalog.ESPEAK_ZIP_BYTES : 0L;
        return (int) Math.max(1L, Math.round((modelBytes + tokensBytes + extra) / 1_048_576.0));
    }
}
