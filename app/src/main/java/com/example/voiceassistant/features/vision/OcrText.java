package com.example.voiceassistant.features.vision;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns recognised text (blocks of lines) into something pleasant to show and read aloud:
 * joins wrapped lines, mends words hyphenated across lines, drops lines that are only specks.
 * Pure Java so it can be unit-tested.
 */
public final class OcrText {
    private OcrText() {}

    /** Default cap for one spoken reply; TTS engines reject very long utterances. */
    public static final int MAX_SPOKEN = 1500;
    /** ML Kit translation is happiest with a page or less at a time. */
    public static final int MAX_TRANSLATE = 3000;

    /**
     * @param blocks each block is a list of its lines, in reading order
     * @return paragraphs separated by a blank line, or "" when nothing readable was found
     */
    public static String clean(List<List<String>> blocks) {
        List<String> paragraphs = new ArrayList<>();
        for (List<String> block : blocks) {
            StringBuilder p = new StringBuilder();
            for (String rawLine : block) {
                String line = rawLine == null ? "" : rawLine.replaceAll("\\s+", " ").trim();
                if (!readable(line)) continue;
                if (p.length() == 0) {
                    p.append(line);
                } else if (p.charAt(p.length() - 1) == '-' && p.length() > 1
                        && Character.isLetter(p.charAt(p.length() - 2)) && Character.isLowerCase(line.charAt(0))) {
                    // "informa-" + "tion" -> "information"
                    p.setLength(p.length() - 1);
                    p.append(line);
                } else {
                    p.append(' ').append(line);
                }
            }
            if (p.length() > 0) paragraphs.add(p.toString());
        }
        return String.join("\n\n", paragraphs);
    }

    /** Convenience for text already split into lines (blank line = new block). */
    public static String clean(String text) {
        List<List<String>> blocks = new ArrayList<>();
        List<String> cur = new ArrayList<>();
        for (String line : (text == null ? "" : text).split("\n", -1)) {
            if (line.trim().isEmpty()) {
                if (!cur.isEmpty()) blocks.add(cur);
                cur = new ArrayList<>();
            } else {
                cur.add(line);
            }
        }
        if (!cur.isEmpty()) blocks.add(cur);
        return clean(blocks);
    }

    /** A line counts when it has at least two letters or digits (drops stray dots and dashes). */
    static boolean readable(String line) {
        int n = 0;
        for (int i = 0; i < line.length() && n < 2; i++) {
            if (Character.isLetterOrDigit(line.charAt(i))) n++;
        }
        return n >= 2;
    }

    public static boolean hasText(String cleaned) {
        return cleaned != null && !cleaned.trim().isEmpty();
    }

    /**
     * One utterance for the voice: paragraphs become sentences (a sign's lines rarely end with a
     * full stop) and long text is cut at a sentence or word boundary.
     */
    public static String speakable(String cleaned, int maxChars) {
        if (cleaned == null) return "";
        StringBuilder b = new StringBuilder();
        for (String para : cleaned.split("\n\n")) {
            String p = para.trim();
            if (p.isEmpty()) continue;
            if (b.length() > 0) b.append(' ');
            b.append(p);
            char last = p.charAt(p.length() - 1);
            if (".!?:;".indexOf(last) < 0) b.append('.');
        }
        return truncate(b.toString(), maxChars);
    }

    /** True when {@link #speakable} had to cut the text. */
    public static boolean isTruncated(String cleaned, int maxChars) {
        return cleaned != null && speakable(cleaned, Integer.MAX_VALUE).length() > maxChars;
    }

    static String truncate(String s, int maxChars) {
        if (s.length() <= maxChars) return s;
        String head = s.substring(0, maxChars);
        int sentence = Math.max(head.lastIndexOf(". "), Math.max(head.lastIndexOf("? "), head.lastIndexOf("! ")));
        if (sentence >= maxChars / 2) return head.substring(0, sentence + 1);
        int space = head.lastIndexOf(' ');
        return (space > 0 ? head.substring(0, space) : head) + "…";
    }

    // ------------------------------------------------------------------ honest reading (batch 12, decision 19)

    /**
     * Can the words in this OCR text be trusted? The on-device recogniser here reads English (Latin) letters only; pointed at Tamil
     * writing it returns nothing, symbols, or Latin-looking junk. Jarvis must then say so plainly and never guess.
     */
    public enum Reading {
        /** Readable English (or numbers): go on. */
        OK,
        /** Nothing readable at all. */
        EMPTY,
        /** Mostly non-Latin letters (Tamil and others). */
        NON_LATIN,
        /** Latin-looking junk or symbols: almost certainly writing the recogniser cannot read. */
        GARBLED,
        /** The recogniser itself was unsure. */
        LOW_CONFIDENCE,
        /** Readable English with some Tamil writing beside it: read the English, say the rest cannot be read. */
        PARTIAL_NON_LATIN
    }

    /** Below this mean confidence the reading is not trusted (when the recogniser reports one at all). */
    public static final float MIN_CONFIDENCE = 0.55f;

    /** @param meanConfidence the recogniser's mean line confidence, or a negative number / 0 when it did not report one. */
    public static Reading assess(String cleaned, float meanConfidence) {
        if (!hasText(cleaned)) return Reading.EMPTY;
        int latin = 0, other = 0, digits = 0, symbols = 0, nonSpace = 0;
        for (int i = 0; i < cleaned.length(); ) {
            int cp = cleaned.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.isWhitespace(cp)) continue;
            nonSpace++;
            if (cp < 128 && Character.isLetter(cp)) latin++;
            else if (Character.isLetter(cp) || Character.getType(cp) == Character.NON_SPACING_MARK
                    || Character.getType(cp) == Character.COMBINING_SPACING_MARK) other++;
            else if (Character.isDigit(cp)) digits++;
            else if (".,:;-/%()&'\"@#+\u20B9!?*_=|".indexOf(cp) < 0 && cp != '\u2013' && cp != '\u2019') symbols++;
        }
        int letters = latin + other;
        if (letters > 0 && other * 10 >= letters * 3) return Reading.NON_LATIN;
        if (nonSpace > 0 && symbols * 10 > nonSpace * 3) return Reading.GARBLED;
        // wordlike tokens: three or more letters with a vowel and no run of four consonants
        int tokens = 0, wordlike = 0;
        for (String t : cleaned.split("[^A-Za-z]+")) {
            if (t.length() < 3) continue;
            tokens++;
            if (t.toLowerCase(java.util.Locale.ROOT).matches(".*[aeiouy].*") && !t.toLowerCase(java.util.Locale.ROOT).matches(".*[^aeiouy]{5,}.*")) wordlike++;
        }
        if (tokens >= 3 && wordlike * 2 < tokens) return Reading.GARBLED;
        if (latin + digits < 2) return Reading.EMPTY;
        if (meanConfidence > 0f && meanConfidence < MIN_CONFIDENCE) return Reading.LOW_CONFIDENCE;
        if (other >= 5) return Reading.PARTIAL_NON_LATIN;
        return Reading.OK;
    }

    /** Plain Tamil and plain English, one sentence each, for any reading that cannot be trusted. */
    public static final String CANNOT_READ_EN = "I cannot read Tamil writing yet. Please ask someone you trust to read it for you.";
    public static final String CANNOT_READ_TA = "தமிழ் எழுத்துகளை என்னால் இன்னும் படிக்க முடியாது. நம்பிக்கையானவரிடம் படித்துச் சொல்லச் சொல்லுங்கள்.";
    private static final String TIP_EN = " If it is English, hold the phone closer, straight and in the light, and try again.";
    private static final String TIP_TA = " ஆங்கிலம் என்றால், போனை அருகில், நேராக, வெளிச்சத்தில் பிடித்து மறுபடி முயற்சி செய்யுங்கள்.";
    private static final String MEDICINE_EN = " Do not guess the medicine. Ask the pharmacist.";
    private static final String MEDICINE_TA = " மருந்தை ஊகிக்காதீர்கள். மருந்துக்கடைக்காரரிடம் கேளுங்கள்.";
    private static final String PARTIAL_EN = " There is Tamil writing here as well, and I cannot read it yet. Please ask someone you trust.";
    private static final String PARTIAL_TA = " இங்கே தமிழ் எழுத்தும் இருக்கிறது, அதை என்னால் இன்னும் படிக்க முடியாது. நம்பிக்கையானவரிடம் கேளுங்கள்.";

    /**
     * What to say instead of reading or explaining, or null when the reading is fine.
     * {@code medicine}: the camera was pointed at a medicine strip (adds "ask the pharmacist").
     * A PARTIAL reading returns null here: use {@link #partialNote} after the explanation.
     */
    public static String unreadable(Reading r, boolean tamil, boolean medicine) {
        if (r == Reading.OK || r == Reading.PARTIAL_NON_LATIN) return null;
        StringBuilder b = new StringBuilder(tamil ? CANNOT_READ_TA : CANNOT_READ_EN);
        if (r == Reading.EMPTY || r == Reading.GARBLED || r == Reading.LOW_CONFIDENCE) b.append(tamil ? TIP_TA : TIP_EN);
        if (medicine) b.append(tamil ? MEDICINE_TA : MEDICINE_EN);
        return b.toString();
    }

    /** The extra sentence after an explanation of the English part, when Tamil writing sits beside it; "" otherwise. */
    public static String partialNote(Reading r, boolean tamil) {
        return r == Reading.PARTIAL_NON_LATIN ? (tamil ? PARTIAL_TA : PARTIAL_EN).trim() : "";
    }
}
