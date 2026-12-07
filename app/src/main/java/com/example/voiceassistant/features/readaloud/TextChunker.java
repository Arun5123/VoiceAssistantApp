package com.example.voiceassistant.features.readaloud;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Long text made ready for the voice: links, e-mail quotes and emoji tidied, split into sentences,
 * and the sentences packed into chunks of a comfortable length, so the speech pauses where a person
 * reading aloud would. Pure.
 */
final class TextChunker {
    private TextChunker() {}

    static final int CHUNK_CHARS = 240;

    private static final Pattern URL = Pattern.compile("(?i)\\b(?:https?://|www\\.)\\S+");
    private static final Pattern EMOJI = Pattern.compile("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{FE0F}\\x{200D}]+");
    /** "On Mon, 3 Nov, Ravi wrote:" and everything quoted after it. */
    private static final Pattern QUOTED_REPLY = Pattern.compile("(?is)\\s*(?:on [^\\n]{4,80} wrote:|-{2,} ?original message ?-{2,}|from: [^\\n]+\\n\\s*sent: ).*$");
    private static final Pattern SIGNATURE = Pattern.compile("(?is)\\s*(?:sent from my [a-z ]+|get outlook for [a-z]+)\\.?\\s*$");
    /** A sentence end: punctuation then space, or a line break. */
    private static final Pattern END = Pattern.compile("(?<=[.!?…।])\\s+|\\s*\\n+\\s*");
    private static final Pattern SOFT_BREAK = Pattern.compile("[,;:–—]\\s+|\\s+(?=(?:and|but|so|because|which|or) )");
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}][\\p{L}\\p{N}'’-]*");

    /** The text as it should be spoken: links named, quotes and signatures dropped, emoji and extra spaces gone. */
    static String clean(String text) {
        if (text == null) return "";
        String t = text.replace("\r", "");
        t = QUOTED_REPLY.matcher(t).replaceFirst("");
        t = SIGNATURE.matcher(t).replaceFirst("");
        t = URL.matcher(t).replaceAll("a link");
        t = EMOJI.matcher(t).replaceAll(" ");
        t = t.replaceAll("[ \\t\\x{00A0}]+", " ").replaceAll(" *\\n *", "\n").replaceAll("\\n{2,}", "\n");
        return t.trim();
    }

    static int wordCount(String text) {
        if (text == null) return 0;
        Matcher m = WORD.matcher(text);
        int n = 0;
        while (m.find()) n++;
        return n;
    }

    /** The sentences of the cleaned text, each ending in punctuation. */
    static List<String> sentences(String text) {
        List<String> out = new ArrayList<>();
        for (String s : END.split(clean(text))) {
            String t = s.trim();
            if (t.isEmpty() || wordCount(t) == 0) continue;
            if (!t.matches("(?s).*[.!?…।:]$")) t += ".";
            out.add(t);
        }
        return out;
    }

    /** Sentences packed into chunks of at most about {@code max} characters; a long sentence is cut at a comma or "and". */
    static List<String> chunks(String text, int max) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String s : sentences(text)) {
            for (String piece : split(s, max)) {
                if (cur.length() > 0 && cur.length() + 1 + piece.length() > max) {
                    out.add(cur.toString());
                    cur.setLength(0);
                }
                if (cur.length() > 0) cur.append(' ');
                cur.append(piece);
            }
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }

    static List<String> chunks(String text) {
        return chunks(text, CHUNK_CHARS);
    }

    /** One sentence in pieces no longer than {@code max}: at soft breaks first, then between words. */
    private static List<String> split(String sentence, int max) {
        List<String> out = new ArrayList<>();
        String rest = sentence;
        while (rest.length() > max) {
            int cut = -1;
            Matcher m = SOFT_BREAK.matcher(rest);
            while (m.find() && m.end() <= max) {
                if (m.end() >= max / 3) cut = m.end();
            }
            if (cut < 0) {
                cut = rest.lastIndexOf(' ', max);
                if (cut < max / 3) cut = max;
            }
            out.add(rest.substring(0, cut).trim());
            rest = rest.substring(cut).trim();
        }
        if (!rest.isEmpty()) out.add(rest);
        return out;
    }
}
