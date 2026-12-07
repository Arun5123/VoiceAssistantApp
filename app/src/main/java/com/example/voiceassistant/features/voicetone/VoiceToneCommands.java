package com.example.voiceassistant.features.voicetone;

import com.example.voiceassistant.utils.TextMatcher;

import java.util.regex.Pattern;

/**
 * Voice-tone phrases. Speed ("talk faster", "speak slower", "slow down") and "say that again slowly" are
 * owned by SpeechProcessor / ReplyPost and are deliberately not matched here.
 */
public final class VoiceToneCommands {
    private VoiceToneCommands() {}

    public enum Kind { PRESET, GENDER, LIST, RESET, CHOOSE, OPEN_SETTINGS }

    public static final class Parsed {
        public final Kind kind;
        public final VoiceTone tone;
        public final VoicePick.Gender gender;
        /** "en", "ta" or "" for the current reply language. */
        public final String language;

        Parsed(Kind kind, VoiceTone tone, VoicePick.Gender gender, String language) {
            this.kind = kind;
            this.tone = tone;
            this.gender = gender;
            this.language = language;
        }
    }

    private static final Pattern LIST = TextMatcher.keywords("what voices do you have", "which voices do you have",
            "what voices are there", "what tones do you have", "list your voices", "list the voices", "list voices",
            "what voices can you speak in", "show me your voices");
    private static final Pattern RESET = TextMatcher.keywords("reset your tone", "reset the tone", "reset voice tone", "reset your voice tone",
            "normal tone", "your normal tone", "default tone"); // "reset your voice"/"normal voice" stay builtin (it also resets the tone)
    private static final Pattern CHOOSE = TextMatcher.keywords( // "change your voice" stays builtin (cycles voices)
            "voice tone", "change your tone", "change tone", "change the tone", "voice settings");
    private static final Pattern FEMALE = TextMatcher.keywords("female voice", "woman voice", "woman's voice", "womans voice",
            "lady voice", "girl voice", "speak like a woman", "பெண் குரல்");
    private static final Pattern MALE = TextMatcher.keywords("male voice", "man voice", "man's voice", "mans voice",
            "boy voice", "speak like a man", "ஆண் குரல்");
    private static final Pattern DEEP = TextMatcher.keywords("deep voice", "deep tone", // "deeper voice" stays builtin (lower pitch)
            "speak in a deep", "use the deep", "ஆழமான குரல்");
    private static final Pattern CALM = TextMatcher.keywords("calm voice", "calm tone", "sound calm", "sound calmer",
            "speak calmly", "calmer voice", "அமைதியான குரல்");
    private static final Pattern CHEERFUL = TextMatcher.keywords("cheerful voice", "cheerful tone", "sound cheerful",
            "sound more cheerful", "speak cheerfully", "more cheerful", "மகிழ்ச்சியான குரல்");
    private static final Pattern SOFT = TextMatcher.keywords("soft voice", "soft tone", "speak softly", "sound softer",
            "softer voice", "speak gently", "gentle voice", "மென்மையான குரல்");
    private static final Pattern FAST = TextMatcher.keywords("fast voice", "fast tone", "the fast preset", "fast preset");
    private static final Pattern TAMIL_WORD = Pattern.compile("\\btamil\\b|தமிழ்");
    private static final Pattern ENGLISH_WORD = Pattern.compile("\\benglish\\b|ஆங்கில");

    public static Parsed parse(String command) {
        if (command == null) return null;
        String c = TextMatcher.normalize(command);
        if (c.isEmpty()) return null;
        String lang = TAMIL_WORD.matcher(c).find() ? "ta" : ENGLISH_WORD.matcher(c).find() ? "en" : "";
        if (TextMatcher.contains(c, LIST)) return new Parsed(Kind.LIST, null, null, lang);
        if (TextMatcher.contains(c, RESET)) return new Parsed(Kind.RESET, null, null, lang);
        if (TextMatcher.contains(c, FEMALE)) return new Parsed(Kind.GENDER, null, VoicePick.Gender.FEMALE, lang);
        if (TextMatcher.contains(c, MALE)) return new Parsed(Kind.GENDER, null, VoicePick.Gender.MALE, lang);
        if (TextMatcher.contains(c, DEEP)) return new Parsed(Kind.PRESET, VoiceTone.DEEP, null, lang);
        if (TextMatcher.contains(c, CALM)) return new Parsed(Kind.PRESET, VoiceTone.CALM, null, lang);
        if (TextMatcher.contains(c, CHEERFUL)) return new Parsed(Kind.PRESET, VoiceTone.CHEERFUL, null, lang);
        if (TextMatcher.contains(c, SOFT)) return new Parsed(Kind.PRESET, VoiceTone.SOFT, null, lang);
        if (TextMatcher.contains(c, FAST)) return new Parsed(Kind.PRESET, VoiceTone.FAST, null, lang);
        if (TextMatcher.contains(c, CHOOSE)) return new Parsed(Kind.CHOOSE, null, null, lang);
        return null;
    }
}
