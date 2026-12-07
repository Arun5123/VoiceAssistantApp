package com.example.voiceassistant.features.recorder;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure text logic for long dictation: end words, joining chunks, and the read-back sentence. */
public final class DictationText {
    private DictationText() {}

    /** Most chunks a single dictation keeps, so a stuck loop can't grow forever. */
    public static final int MAX_CHUNKS = 60;

    private static final String END = "(?:i'm done|i am done|done|finish|finished|stop dictation|end dictation"
            + "|finish dictation|stop|stop it|that's all|thats all|that is all|that's it|thats it|end of note|save it|save the note)";
    // The English (translated) reply is only an end phrase, optionally with fillers around it.
    private static final Pattern ONLY_END = Pattern.compile(
            "^(?:ok |okay |alright |right |yes |so )?" + END + "(?: now| jarvis| sir| thank you| thanks)?$");
    // Only explicit closing phrases count at the end of a longer chunk: "the job is done" is content.
    private static final String TRAILING = "(?:stop dictation|end dictation|finish dictation|end of note"
            + "|that's all|thats all|that is all)";
    private static final Pattern TRAILING_END = Pattern.compile("(?i)[\\s,.;]+" + TRAILING + "[\\s.!]*$");
    // Tamil end words left at the end of the untranslated chunk ("... அவ்வளவுதான்").
    private static final Pattern TRAILING_END_TA = Pattern.compile(
            "[\\s,.]*(?:அவ்வளவுதான்|அவ்வளவு தான்|முடிந்தது|முடிஞ்சது|போதும்)[\\s.!]*$");
    private static final Pattern CANCEL = Pattern.compile(
            "^(?:cancel|cancel (?:the |this )?(?:dictation|note)|discard (?:it|the note|this)|forget it|never mind)$");

    /** The whole reply is "done", "that's all", "stop dictation"... */
    public static boolean isDone(String englishReply) {
        return englishReply != null && ONLY_END.matcher(norm(englishReply)).matches();
    }

    /** "buy milk and eggs that's all" ends the dictation too, keeping "buy milk and eggs". */
    public static boolean endsWithDone(String text) {
        return text != null && TRAILING_END.matcher(" " + text.trim()).find();
    }

    public static String stripTrailingDone(String text) {
        if (text == null) return "";
        String t = text.trim();
        Matcher m = TRAILING_END.matcher(t);
        if (m.find()) return t.substring(0, m.start()).trim();
        Matcher ta = TRAILING_END_TA.matcher(t);
        return ta.find() ? t.substring(0, ta.start()).trim() : t;
    }

    public static boolean isCancel(String englishReply) {
        return englishReply != null && CANCEL.matcher(norm(englishReply)).matches();
    }

    /** Joins a new chunk as its own sentence: capitalised, ending in a full stop. */
    public static String append(String soFar, String chunk) {
        String c = chunk == null ? "" : chunk.trim().replaceAll("\\s+", " ");
        if (c.isEmpty()) return soFar == null ? "" : soFar;
        c = Character.toUpperCase(c.charAt(0)) + c.substring(1);
        if (!c.matches("(?s).*[.!?।]$")) c = c + ".";
        if (soFar == null || soFar.trim().isEmpty()) return c;
        return soFar.trim() + " " + c;
    }

    /** The first sentence, cut to about {@code maxWords} words, for reading back. */
    public static String firstSentence(String text, int maxWords) {
        if (text == null) return "";
        String t = text.trim();
        Matcher m = Pattern.compile("^(.+?[.!?।])(?:\\s|$)").matcher(t);
        String first = m.find() ? m.group(1) : t;
        String[] words = first.split("\\s+");
        if (words.length <= maxWords) return first;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < maxWords; i++) sb.append(i == 0 ? "" : " ").append(words[i]);
        return sb.toString().replaceAll("[,;:]$", "") + "...";
    }

    public static int wordCount(String text) {
        if (text == null || text.trim().isEmpty()) return 0;
        return text.trim().split("\\s+").length;
    }

    private static String norm(String s) {
        return s.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("[\\s,.!?]+", " ").trim();
    }
}
