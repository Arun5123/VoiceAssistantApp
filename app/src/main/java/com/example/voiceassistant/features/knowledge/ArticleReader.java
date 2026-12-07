package com.example.voiceassistant.features.knowledge;

import java.util.List;
import java.util.Locale;

/** Where to start and stop reading an article's sentences aloud. Pure Java. */
public final class ArticleReader {
    /** Sentences per "tell me more". */
    public static final int CHUNK = 3;
    /** "Read the full article" stops around here: roughly a minute and a half of speech. */
    public static final int FULL_CHARS = 1500;
    /** Only the article's opening can have been read by the answer engine. */
    private static final int LEAD_WINDOW = 6;

    private ArticleReader() {}

    /**
     * The first sentence the user has not heard yet: skips past any of the article's opening
     * sentences that appear in what the assistant said recently (the answer engine reads the lead).
     */
    public static int startAfterSpoken(List<String> sentences, List<String> spoken) {
        if (sentences == null || spoken == null || spoken.isEmpty()) return 0;
        StringBuilder heard = new StringBuilder();
        for (String s : spoken) if (s != null) heard.append(' ').append(norm(s)).append(' ');
        String all = heard.toString();
        int start = 0;
        for (int i = 0; i < Math.min(LEAD_WINDOW, sentences.size()); i++) {
            String key = key(sentences.get(i));
            if (key.length() >= 12 && all.contains(key)) start = i + 1;
        }
        return start;
    }

    /** Exclusive end index of the next "tell me more" chunk starting at {@code from}. */
    public static int chunkEnd(List<String> sentences, int from) {
        return Math.min(sentences.size(), Math.max(from, 0) + CHUNK);
    }

    /** Exclusive end index of a "full article" read: sentences until about {@code maxChars}, at least one. */
    public static int fullEnd(List<String> sentences, int from, int maxChars) {
        int end = Math.max(from, 0);
        int chars = 0;
        while (end < sentences.size()) {
            int len = sentences.get(end).length() + 1;
            if (chars > 0 && chars + len > maxChars) break;
            chars += len;
            end++;
        }
        return end;
    }

    public static String join(List<String> sentences, int from, int to) {
        StringBuilder sb = new StringBuilder();
        for (int i = Math.max(from, 0); i < Math.min(to, sentences.size()); i++) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(sentences.get(i).trim());
        }
        return sb.toString();
    }

    /** First six words of a sentence, as spoken (bracketed asides are not read aloud). */
    static String key(String sentence) {
        String[] words = norm(sentence).split(" ");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(6, words.length); i++) {
            if (words[i].isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(words[i]);
        }
        return sb.toString();
    }

    static String norm(String text) {
        String t = text;
        for (int i = 0; i < 3; i++) t = t.replaceAll("\\([^()]*\\)", " ").replaceAll("\\[[^\\[\\]]*\\]", " ");
        return t.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N}]+", " ").trim();
    }
}
