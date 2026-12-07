package com.example.voiceassistant.features.language;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Data from the dictionary APIs and the spoken replies built from it. Pure Java for unit tests. */
public final class DictionaryText {
    /** One meaning: part of speech, definition and an optional example sentence. */
    public static final class Sense {
        public final String partOfSpeech;
        public final String definition;
        public final String example;

        public Sense(String partOfSpeech, String definition, String example) {
            this.partOfSpeech = partOfSpeech == null ? "" : partOfSpeech.trim();
            this.definition = definition == null ? "" : definition.trim();
            this.example = example == null ? "" : example.trim();
        }
    }

    private static final int MAX_DEFINITION = 220;

    private DictionaryText() {}

    /** Datamuse "defs" entries look like "adj\tBeing everywhere at once." */
    public static Sense fromDatamuseDef(String def) {
        if (def == null) return null;
        int tab = def.indexOf('\t');
        String pos = tab > 0 ? def.substring(0, tab) : "";
        String text = tab >= 0 ? def.substring(tab + 1) : def;
        if (text.trim().isEmpty()) return null;
        return new Sense(expandPos(pos), text, "");
    }

    static String expandPos(String pos) {
        switch (pos.trim().toLowerCase(Locale.ROOT)) {
            case "n": return "noun";
            case "v": return "verb";
            case "adj": return "adjective";
            case "adv": return "adverb";
            case "u": return "";
            default: return pos.trim().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * Picks up to {@code max} senses with different parts of speech (first sense of each), so the
     * reply covers "noun" and "verb" uses without reading a whole dictionary page.
     */
    public static List<Sense> pick(List<Sense> senses, int max) {
        List<Sense> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (Sense s : senses) {
            if (s.definition.isEmpty() || !seen.add(s.partOfSpeech)) continue;
            out.add(s);
            if (out.size() >= max) break;
        }
        return out;
    }

    /** First example among senses with the same part of speech as {@code main}, or "". */
    public static String exampleFor(List<Sense> senses, Sense main) {
        if (!main.example.isEmpty()) return main.example;
        for (Sense s : senses) {
            if (s.partOfSpeech.equals(main.partOfSpeech) && !s.example.isEmpty()) return s.example;
        }
        return "";
    }

    /** "Serendipity, noun: A combination of events... As a verb: ... For example: ..." */
    public static String meaningReply(String word, List<Sense> all) {
        List<Sense> picked = pick(all, 2);
        if (picked.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(capitalize(word));
        Sense first = picked.get(0);
        if (!first.partOfSpeech.isEmpty()) sb.append(", ").append(withArticle(first.partOfSpeech));
        sb.append(": ").append(sentence(trim(first.definition)));
        if (picked.size() > 1) {
            Sense second = picked.get(1);
            sb.append(" As ").append(second.partOfSpeech.isEmpty() ? "another meaning" : withArticle(second.partOfSpeech))
                    .append(", it means: ").append(sentence(lowerFirst(trim(second.definition))));
        }
        String example = exampleFor(all, first);
        if (!example.isEmpty()) sb.append(" For example: ").append(sentence(capitalize(example)));
        return sb.toString();
    }

    /** "a noun", "an adjective". */
    static String withArticle(String pos) {
        return ("aeiou".indexOf(Character.toLowerCase(pos.charAt(0))) >= 0 ? "an " : "a ") + pos;
    }

    /** Joins up to {@code max} distinct words: "joyful, cheerful and glad". Skips the word itself. */
    public static List<String> mergeWords(String word, int max, List<String> first, List<String> second) {
        Set<String> out = new LinkedHashSet<>();
        String self = word.toLowerCase(Locale.ROOT).trim();
        for (List<String> list : List.of(first, second)) {
            for (String w : list) {
                String x = w == null ? "" : w.toLowerCase(Locale.ROOT).trim();
                if (x.isEmpty() || x.equals(self) || x.split("\\s+").length > 2) continue;
                out.add(x);
                if (out.size() >= max) return new ArrayList<>(out);
            }
        }
        return new ArrayList<>(out);
    }

    public static String joinAnd(List<String> words, String and) {
        if (words.isEmpty()) return "";
        if (words.size() == 1) return words.get(0);
        return String.join(", ", words.subList(0, words.size() - 1)) + " " + and + " " + words.get(words.size() - 1);
    }

    /** Synonyms/antonyms reply in English or Tamil (the words themselves stay English). */
    public static String relatedReply(String word, List<String> words, boolean antonyms, boolean tamil) {
        if (words.isEmpty()) {
            if (tamil) return "மன்னிக்கவும், " + word + " என்பதற்கு " + (antonyms ? "எதிர்ச்சொல்" : "இணையான சொற்கள்") + " கிடைக்கவில்லை.";
            return "Sorry, I couldn't find " + (antonyms ? "an opposite" : "synonyms") + " for " + word + ".";
        }
        if (antonyms) {
            List<String> rest = words.subList(1, words.size());
            if (tamil) {
                return word + " என்பதன் எதிர்ச்சொல்: " + words.get(0) + "."
                        + (rest.isEmpty() ? "" : " மற்றவை: " + joinAnd(rest, "மற்றும்") + ".");
            }
            return "The opposite of " + word + " is " + words.get(0) + "."
                    + (rest.isEmpty() ? "" : " Other opposites: " + joinAnd(rest, "and") + ".");
        }
        if (tamil) return word + " என்பதற்கு இணையான சொற்கள்: " + joinAnd(words, "மற்றும்") + ".";
        return (words.size() == 1 ? "Another word for " + word + " is " : "Some words that mean " + word + ": ")
                + joinAnd(words, "and") + ".";
    }

    /** "Necessary is spelled: N, E, C, ..." */
    public static String spellReply(String word, boolean tamil) {
        String letters = WordSounds.spell(word);
        if (tamil) return word + " ஸ்பெல்லிங்: " + letters + ".";
        return capitalize(word) + " is spelled: " + letters + ".";
    }

    /**
     * Spoken pronunciation guide. The respelling is spoken in lower case (TTS spells out capitals
     * like acronyms) with the stressed part named, then the whole word once more.
     */
    public static String pronounceReply(String word, String arpabet, boolean tamil) {
        String respelled = WordSounds.respell(arpabet);
        String w = capitalize(word);
        if (respelled.isEmpty()) {
            return tamil ? w + " இப்படி உச்சரிக்கப்படுகிறது: " + word + "." : "It's pronounced: " + word + ".";
        }
        String[] parts = respelled.split("-");
        String stressed = null;
        List<String> spoken = new ArrayList<>();
        for (String p : parts) {
            String lower = p.toLowerCase(Locale.ROOT);
            if (parts.length > 1 && p.equals(p.toUpperCase(Locale.ROOT)) && stressed == null) stressed = lower;
            spoken.add(lower);
        }
        String syl = String.join(", ", spoken);
        if (tamil) {
            return w + " உச்சரிப்பு: " + syl + "." + (stressed != null ? " அழுத்தம் '" + stressed + "' மீது." : "")
                    + " மொத்தமாக: " + word + ".";
        }
        if (parts.length == 1) return w + " is one syllable: " + syl + ". All together: " + word + ".";
        return w + " is said in " + parts.length + " parts: " + syl + "."
                + (stressed != null ? " The stress is on '" + stressed + "'." : "") + " All together: " + word + ".";
    }

    static String trim(String s) {
        if (s.length() <= MAX_DEFINITION) return s;
        int cut = s.lastIndexOf(' ', MAX_DEFINITION);
        return s.substring(0, cut > 0 ? cut : MAX_DEFINITION) + "...";
    }

    static String sentence(String s) {
        String t = s.trim();
        if (t.isEmpty()) return t;
        char last = t.charAt(t.length() - 1);
        return last == '.' || last == '!' || last == '?' ? t : t + ".";
    }

    static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String lowerFirst(String s) {
        // Keep acronyms and proper nouns ("To", but not "USA") readable mid-sentence.
        if (s.length() > 1 && Character.isUpperCase(s.charAt(0))
                && (Character.isLowerCase(s.charAt(1)) || s.charAt(1) == ' ')) {
            return Character.toLowerCase(s.charAt(0)) + s.substring(1);
        }
        return s;
    }
}
