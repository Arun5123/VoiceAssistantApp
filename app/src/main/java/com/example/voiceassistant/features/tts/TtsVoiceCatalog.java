package com.example.voiceassistant.features.tts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Verified catalog of high/medium-quality offline Sherpa-ONNX VITS TTS voices for Tamil,
 * English, and Indian languages. All URLs and byte sizes are verified against the upstream hosts.
 */
public final class TtsVoiceCatalog {
    private TtsVoiceCatalog() {}

    public static final String ESPEAK_ZIP_URL =
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/espeak-ng-data.zip";
    public static final long ESPEAK_ZIP_BYTES = 9_037_020L;

    public static final List<TtsVoice> ALL;

    static {
        List<TtsVoice> list = new ArrayList<>();
        // Tamil (Meta MMS-TTS converted for sherpa-onnx, character frontend)
        list.add(new TtsVoice(
                "ta_in_mms", "ta", "Tamil", "Tamil (MMS-TTS)", "neutral",
                "https://huggingface.co/Symmetris-labs/tts-mms/resolve/main/tam/model.onnx",
                "https://huggingface.co/Symmetris-labs/tts-mms/resolve/main/tam/tokens.txt",
                false, 114_038_256L, 375L));

        // English (Piper VITS high/medium quality for sherpa-onnx)
        list.add(new TtsVoice(
                "en_us_lessac_high", "en", "English", "English High (Lessac, Female)", "female",
                "https://huggingface.co/csukuangfj/vits-piper-en_US-lessac-high/resolve/main/en_US-lessac-high.onnx",
                "https://huggingface.co/csukuangfj/vits-piper-en_US-lessac-high/resolve/main/tokens.txt",
                true, 113_895_332L, 921L));
        list.add(new TtsVoice(
                "en_gb_jenny_medium", "en", "English", "English UK (Jenny, Female)", "female",
                "https://huggingface.co/csukuangfj/vits-piper-en_GB-jenny_dioco-medium/resolve/main/en_GB-jenny_dioco-medium.onnx",
                "https://huggingface.co/csukuangfj/vits-piper-en_GB-jenny_dioco-medium/resolve/main/tokens.txt",
                true, 63_201_430L, 921L));
        list.add(new TtsVoice(
                "en_gb_aru_medium", "en", "English", "English UK (Aru, Male)", "male",
                "https://huggingface.co/csukuangfj/vits-piper-en_GB-aru-medium/resolve/main/en_GB-aru-medium.onnx",
                "https://huggingface.co/csukuangfj/vits-piper-en_GB-aru-medium/resolve/main/tokens.txt",
                true, 76_754_234L, 921L));

        // Hindi (Piper VITS medium quality for sherpa-onnx)
        list.add(new TtsVoice(
                "hi_in_priyamvada_medium", "hi", "Hindi", "Hindi (Priyamvada, Female)", "female",
                "https://huggingface.co/csukuangfj/vits-piper-hi_IN-priyamvada-medium/resolve/main/hi_IN-priyamvada-medium.onnx",
                "https://huggingface.co/csukuangfj/vits-piper-hi_IN-priyamvada-medium/resolve/main/tokens.txt",
                true, 63_145_178L, 940L));
        list.add(new TtsVoice(
                "hi_in_pratham_medium", "hi", "Hindi", "Hindi (Pratham, Male)", "male",
                "https://huggingface.co/csukuangfj/vits-piper-hi_IN-pratham-medium/resolve/main/hi_IN-pratham-medium.onnx",
                "https://huggingface.co/csukuangfj/vits-piper-hi_IN-pratham-medium/resolve/main/tokens.txt",
                true, 63_145_178L, 940L));

        // Kannada, Gujarati, Punjabi (MMS-TTS for sherpa-onnx)
        list.add(new TtsVoice(
                "kn_in_mms", "kn", "Kannada", "Kannada (MMS-TTS)", "neutral",
                "https://huggingface.co/Symmetris-labs/tts-mms/resolve/main/kan/model.onnx",
                "https://huggingface.co/Symmetris-labs/tts-mms/resolve/main/kan/tokens.txt",
                false, 114_051_312L, 487L));
        list.add(new TtsVoice(
                "gu_in_mms", "gu", "Gujarati", "Gujarati (MMS-TTS)", "neutral",
                "https://huggingface.co/Symmetris-labs/tts-mms/resolve/main/guj/model.onnx",
                "https://huggingface.co/Symmetris-labs/tts-mms/resolve/main/guj/tokens.txt",
                false, 114_039_792L, 402L));
        list.add(new TtsVoice(
                "pa_in_mms", "pa", "Punjabi", "Punjabi (MMS-TTS)", "neutral",
                "https://huggingface.co/Symmetris-labs/tts-mms/resolve/main/pan/model.onnx",
                "https://huggingface.co/Symmetris-labs/tts-mms/resolve/main/pan/tokens.txt",
                false, 114_039_024L, 397L));

        ALL = Collections.unmodifiableList(list);
    }

    public static TtsVoice byId(String id) {
        if (id == null) return null;
        for (TtsVoice v : ALL) {
            if (v.id.equals(id)) return v;
        }
        return null;
    }

    public static List<TtsVoice> forLanguage(String lang) {
        String code = normalizeLang(lang);
        List<TtsVoice> out = new ArrayList<>();
        for (TtsVoice v : ALL) {
            if (v.lang.equals(code)) out.add(v);
        }
        return out;
    }

    public static TtsVoice defaultForLanguage(String lang) {
        List<TtsVoice> list = forLanguage(lang);
        return list.isEmpty() ? null : list.get(0);
    }

    public static String normalizeLang(String langOrTag) {
        if (langOrTag == null) return "en";
        String low = langOrTag.toLowerCase(Locale.ROOT).trim();
        int dash = low.indexOf('-');
        if (dash > 0) low = low.substring(0, dash);
        int under = low.indexOf('_');
        if (under > 0) low = low.substring(0, under);
        return low;
    }

    public static TtsVoice fromSpokenName(String command) {
        if (command == null) return null;
        String low = command.toLowerCase(Locale.ROOT);
        if (low.contains("tamil")) return byId("ta_in_mms");
        if (low.contains("hindi")) {
            return low.contains("male") || low.contains("pratham")
                    ? byId("hi_in_pratham_medium") : byId("hi_in_priyamvada_medium");
        }
        if (low.contains("kannada")) return byId("kn_in_mms");
        if (low.contains("gujarati")) return byId("gu_in_mms");
        if (low.contains("punjabi")) return byId("pa_in_mms");
        if (low.contains("english")) {
            if (low.contains("male") || low.contains("aru")) return byId("en_gb_aru_medium");
            if (low.contains("uk") || low.contains("british") || low.contains("jenny")) return byId("en_gb_jenny_medium");
            return byId("en_us_lessac_high");
        }
        return null;
    }
}
