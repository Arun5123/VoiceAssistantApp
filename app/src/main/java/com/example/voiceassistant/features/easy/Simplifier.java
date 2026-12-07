package com.example.voiceassistant.features.easy;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Makes a reply easy to follow when it is spoken (pure Java, no Android): common words instead of hard
 * ones, short sentences, money and times said the everyday way, slower pace marks. The lead hooks
 * {@link #forSpeech} into replies when simple mode is on ({@link EasyStore#isSimple}).
 */
public final class Simplifier {
    private Simplifier() {}

    private static final int MAX_WORDS = 16;
    private static final int MAX_SPOKEN_CHARS = 420;

    private static final Map<String, String> EASY = new LinkedHashMap<>();

    static {
        String[][] pairs = {
                {"approximately", "about"}, {"utilize", "use"}, {"utilise", "use"}, {"commence", "start"}, {"terminate", "stop"},
                {"assistance", "help"}, {"immediately", "right away"}, {"insufficient", "not enough"}, {"authenticate", "check"},
                {"verify", "check"}, {"verification", "checking"}, {"transaction", "payment"}, {"transactions", "payments"},
                {"credited", "added"}, {"debited", "taken out"}, {"beneficiary", "the person getting it"}, {"documents", "papers"},
                {"document", "paper"}, {"unfortunately", "sadly"}, {"subsequently", "then"}, {"additional", "more"},
                {"purchase", "buy"}, {"obtain", "get"}, {"require", "need"}, {"requires", "needs"}, {"required", "needed"},
                {"currently", "now"}, {"however", "but"}, {"therefore", "so"}, {"regarding", "about"}, {"notification", "message"},
                {"notifications", "messages"}, {"temperature", "heat"}, {"precipitation", "rain"}, {"cancelled", "stopped"},
                {"confirm", "make sure"}, {"configuration", "setting"}, {"settings", "settings"}, {"recipient", "the person getting it"},
                {"sufficient", "enough"}, {"maximum", "most"}, {"minimum", "least"}, {"upcoming", "coming"}, {"expires", "ends"},
                {"expire", "end"}, {"expired", "ended"}, {"balance", "money left"}, {"authorised", "allowed"}, {"authorized", "allowed"},
        };
        for (String[] p : pairs) EASY.put(p[0], p[1]);
    }

    private static final Pattern WORD = Pattern.compile("\\b[A-Za-z]+\\b");
    private static final Pattern RUPEES = Pattern.compile("(?i)(?:₹|\\b(?:rs\\.?|inr|rupees)|ரூ\\.?)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)");
    private static final Pattern TIME12 = Pattern.compile("\\b(1[0-2]|0?[1-9])(?::([0-5][0-9]))?\\s?([ap])\\.?m\\.?\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern TIME24 = Pattern.compile("\\b([01]?[0-9]|2[0-3]):([0-5][0-9])\\b");
    private static final Pattern PARENS = Pattern.compile("\\s*\\([^)]{0,60}\\)");

    /** Rules shared by both languages: money and clock times said in words. */
    public static String speakNumbers(String text, boolean tamil) {
        if (text == null || text.isEmpty()) return "";
        String out = text;
        Matcher m = RUPEES.matcher(out);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String digits = m.group(1).replace(",", "");
            String words;
            try {
                double v = Double.parseDouble(digits);
                words = v >= 1e12 ? m.group() : Words.rupees(v, tamil);
            } catch (NumberFormatException e) {
                words = m.group();
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(words));
        }
        m.appendTail(sb);
        out = sb.toString();

        m = TIME12.matcher(out);
        sb = new StringBuffer();
        while (m.find()) {
            int h = Integer.parseInt(m.group(1)) % 12;
            if (m.group(3).equalsIgnoreCase("p")) h += 12;
            int min = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            m.appendReplacement(sb, Matcher.quoteReplacement(Words.clock(h, min, tamil)));
        }
        m.appendTail(sb);
        out = sb.toString();

        m = TIME24.matcher(out);
        sb = new StringBuffer();
        while (m.find()) {
            int h = Integer.parseInt(m.group(1));
            // "4:30" alone could be morning or evening: only say 24-hour times (13:00-23:59, 00:xx, 05:00) in words.
            boolean sure = h >= 13 || h == 0 || m.group(1).length() == 2 && m.group(1).startsWith("0");
            m.appendReplacement(sb, Matcher.quoteReplacement(sure ? Words.clock(h, Integer.parseInt(m.group(2)), tamil) : m.group()));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** Hard English words to common ones, whole words only, keeping the capital letter. */
    static String commonWords(String text) {
        Matcher m = WORD.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String w = m.group();
            String easy = EASY.get(w.toLowerCase());
            if (easy == null) {
                m.appendReplacement(sb, Matcher.quoteReplacement(w));
                continue;
            }
            if (Character.isUpperCase(w.charAt(0))) easy = Character.toUpperCase(easy.charAt(0)) + easy.substring(1);
            m.appendReplacement(sb, Matcher.quoteReplacement(easy));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** Breaks a long sentence at "and" / "but" / commas so no spoken sentence runs past about 16 words. */
    static String shorten(String text) {
        String[] sentences = text.split("(?<=[.!?।])\\s+");
        StringBuilder out = new StringBuilder();
        for (String s : sentences) {
            String t = s.trim();
            if (t.isEmpty()) continue;
            if (wordCount(t) > MAX_WORDS) t = splitLong(t);
            if (out.length() > 0) out.append(' ');
            out.append(t);
        }
        return out.toString();
    }

    private static String splitLong(String s) {
        String t = s.replaceAll("; ", ". ");
        if (wordCount(t) <= MAX_WORDS) return capitalise(t);
        String[] parts = t.split("(?<=,)\\s+|\\s+(?=(?:and|but|so|because|which|where|then|உடன்|ஆனால்)\\s)");
        StringBuilder out = new StringBuilder();
        StringBuilder cur = new StringBuilder();
        for (String p : parts) {
            String piece = p.trim();
            if (piece.isEmpty()) continue;
            if (cur.length() > 0 && wordCount(cur + " " + piece) > MAX_WORDS) {
                out.append(finish(cur.toString())).append(' ');
                cur.setLength(0);
            }
            if (cur.length() > 0) cur.append(' ');
            cur.append(piece);
        }
        if (cur.length() > 0) out.append(finish(cur.toString()));
        return out.toString().trim();
    }

    private static String finish(String piece) {
        String p = piece.replaceAll("[,;]+$", "").trim();
        p = p.replaceAll("^(?:and|but|so)\\s+", "");
        p = capitalise(p);
        return p.matches(".*[.!?।]$") ? p : p + ".";
    }

    private static String capitalise(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    static int wordCount(String s) {
        String t = s.trim();
        return t.isEmpty() ? 0 : t.split("\\s+").length;
    }

    /**
     * The reply as it should be spoken in simple mode. Tamil text only gets its numbers, clock times
     * and brackets cleaned (its wording is written simple already); English also gets common words
     * and short sentences. Very long replies are cut at a sentence end with a pointer to ask for more.
     */
    public static String forSpeech(String text, boolean tamil) {
        if (text == null) return "";
        String t = PARENS.matcher(text).replaceAll("");
        t = speakNumbers(t, tamil);
        if (!tamil) t = shorten(commonWords(t));
        t = t.replaceAll("\\s+", " ").trim();
        if (t.length() > MAX_SPOKEN_CHARS) {
            int cut = t.lastIndexOf('.', MAX_SPOKEN_CHARS);
            if (cut < 120) cut = MAX_SPOKEN_CHARS;
            t = t.substring(0, cut + 1).trim() + (tamil ? " மீதி வேணும்னா சொல்லுங்கள்." : " Say 'more' if you want the rest.");
        }
        return t;
    }

    /** Repeats the important last sentence ("Do not tell anyone your OTP.") so it sticks. */
    public static String repeatKey(String text, String key) {
        if (text == null || key == null || key.isEmpty()) return text;
        return text + " " + key;
    }
}
