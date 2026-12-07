package com.example.voiceassistant.features.language;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Spoken language names mapped to Google ML Kit on-device translation codes (the list in
 * com.google.mlkit.nl.translate.TranslateLanguage, translate 17.0.3). Languages people ask for
 * that ML Kit cannot translate offline (Malayalam, Punjabi, Odia...) are kept too, so Jarvis can
 * say so clearly instead of falling through to a web search. Pure Java for unit tests.
 */
public final class Languages {
    /** A language the user named. {@code code} is null when the offline translator lacks it. */
    public static final class Language {
        public final String name;
        public final String code;
        public final String tamilName;

        Language(String name, String code, String tamilName) {
            this.name = name;
            this.code = code;
            this.tamilName = tamilName;
        }

        public boolean supported() {
            return code != null;
        }

        /** "Hindi", for "In Hindi: ...". */
        public String displayName() {
            StringBuilder sb = new StringBuilder();
            for (String w : name.split(" ")) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
            }
            return sb.toString();
        }
    }

    private static final Map<String, Language> BY_NAME = new LinkedHashMap<>();

    private static void add(String name, String code, String tamil) {
        BY_NAME.put(name, new Language(name, code, tamil));
    }

    static {
        // Indian languages first; Tamil names for the ones a Tamil speaker is likely to ask for.
        add("tamil", "ta", "தமிழ்");
        add("hindi", "hi", "இந்தி");
        add("telugu", "te", "தெலுங்கு");
        add("kannada", "kn", "கன்னடம்");
        add("bengali", "bn", "வங்காளம்");
        add("bangla", "bn", "வங்காளம்");
        add("marathi", "mr", "மராத்தி");
        add("gujarati", "gu", "குஜராத்தி");
        add("urdu", "ur", "உருது");
        add("english", "en", "ஆங்கிலம்");
        add("afrikaans", "af", null);
        add("albanian", "sq", null);
        add("arabic", "ar", "அரபு");
        add("belarusian", "be", null);
        add("bulgarian", "bg", null);
        add("catalan", "ca", null);
        add("chinese", "zh", "சீனம்");
        add("mandarin", "zh", "சீனம்");
        add("croatian", "hr", null);
        add("czech", "cs", null);
        add("danish", "da", null);
        add("dutch", "nl", "டச்சு");
        add("esperanto", "eo", null);
        add("estonian", "et", null);
        add("finnish", "fi", null);
        add("french", "fr", "பிரெஞ்சு");
        add("galician", "gl", null);
        add("georgian", "ka", null);
        add("german", "de", "ஜெர்மன்");
        add("greek", "el", "கிரேக்கம்");
        add("haitian creole", "ht", null);
        add("hebrew", "he", "ஹீப்ரு");
        add("hungarian", "hu", null);
        add("icelandic", "is", null);
        add("indonesian", "id", "இந்தோனேசிய");
        add("irish", "ga", null);
        add("italian", "it", "இத்தாலிய");
        add("japanese", "ja", "ஜப்பானிய");
        add("korean", "ko", "கொரிய");
        add("lithuanian", "lt", null);
        add("latvian", "lv", null);
        add("macedonian", "mk", null);
        add("malay", "ms", "மலாய்");
        add("maltese", "mt", null);
        add("norwegian", "no", null);
        add("persian", "fa", "பாரசீக");
        add("farsi", "fa", "பாரசீக");
        add("polish", "pl", null);
        add("portuguese", "pt", "போர்த்துகீசிய");
        add("romanian", "ro", null);
        add("russian", "ru", "ரஷ்ய");
        add("slovak", "sk", null);
        add("slovenian", "sl", null);
        add("spanish", "es", "ஸ்பானிஷ்");
        add("swedish", "sv", null);
        add("swahili", "sw", null);
        add("tagalog", "tl", null);
        add("filipino", "tl", null);
        add("thai", "th", "தாய்");
        add("turkish", "tr", "துருக்கிய");
        add("ukrainian", "uk", null);
        add("vietnamese", "vi", null);
        add("welsh", "cy", null);
        // Not in ML Kit's offline translator.
        add("malayalam", null, "மலையாளம்");
        add("punjabi", null, "பஞ்சாபி");
        add("odia", null, "ஒடியா");
        add("oriya", null, "ஒடியா");
        add("assamese", null, "அஸ்ஸாமி");
        add("nepali", null, "நேபாளி");
        add("sinhala", null, "சிங்களம்");
        add("sinhalese", null, "சிங்களம்");
        add("sanskrit", null, "சமஸ்கிருதம்");
        add("konkani", null, null);
        add("kashmiri", null, null);
        add("sindhi", null, null);
        add("tulu", null, "துளு");
        add("bhojpuri", null, null);
        add("maithili", null, null);
        add("manipuri", null, null);
        add("santali", null, null);
        add("burmese", null, null);
        add("khmer", null, null);
        add("lao", null, null);
        add("mongolian", null, null);
        add("kazakh", null, null);
        add("uzbek", null, null);
        add("armenian", null, null);
        add("azerbaijani", null, null);
        add("serbian", null, null);
        add("bosnian", null, null);
        add("amharic", null, null);
        add("somali", null, null);
        add("yoruba", null, null);
        add("zulu", null, null);
        add("hausa", null, null);
        add("pashto", null, null);
        add("kurdish", null, null);
        add("latin", null, "லத்தீன்");
    }

    private Languages() {}

    /** The language named exactly by {@code name} (lower-case, "hindi" or "hindi language"), or null. */
    public static Language find(String name) {
        if (name == null) return null;
        String n = name.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+language$", "");
        return BY_NAME.get(n);
    }

    /** Regex alternation of every known name, longest first so "haitian creole" wins over shorter names. */
    static String namesRegex() {
        List<String> names = new ArrayList<>(BY_NAME.keySet());
        names.sort(Comparator.comparingInt(String::length).reversed());
        return "(?:" + String.join("|", names) + ")";
    }

    /** "In Hindi: नमस्ते" or, for Tamil replies, "இந்தி மொழியில்: नमस्ते". */
    public static String translationReply(Language lang, String translation, boolean tamilReply) {
        if (tamilReply) {
            if ("ta".equals(lang.code)) return "தமிழில்: " + translation;
            return (lang.tamilName != null ? lang.tamilName : lang.displayName()) + " மொழியில்: " + translation;
        }
        return "In " + lang.displayName() + ": " + translation;
    }

    /** Spoken name in the reply language. */
    public static String spokenName(Language lang, boolean tamilReply) {
        return tamilReply && lang.tamilName != null ? lang.tamilName : lang.displayName();
    }

    /** Short spoken list of popular supported languages, for the "not supported" reply. */
    public static String popularSupported() {
        return "Tamil, Hindi, Telugu, Kannada, Bengali, Marathi, Gujarati, Urdu, Arabic, French, German, Spanish, Japanese and Chinese";
    }
}
