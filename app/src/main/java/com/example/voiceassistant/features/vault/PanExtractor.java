package com.example.voiceassistant.features.vault;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * PAN card: the number AAAAA9999A (5 letters, 4 digits, a letter; the 4th letter is the holder
 * type, P for a person), the name, father's name and date of birth. OCR mix-ups are repaired by
 * position (a "0" among the letters is an O, an "O" among the digits a 0).
 */
public final class PanExtractor {
    private PanExtractor() {}

    private static final Pattern CANDIDATE = Pattern.compile("(?<![A-Za-z0-9])([A-Za-z0-9]{5})[ \\-]?([A-Za-z0-9|]{4})[ \\-]?([A-Za-z0-9])(?![A-Za-z0-9])");
    static final Pattern VALID = Pattern.compile("[A-Z]{3}[PCHFATBLJG][A-Z][0-9]{4}[A-Z]");
    private static final Pattern WORDS = Pattern.compile("(?i)income\\s*tax|permanent\\s*account|\\bpan\\b|आयकर");
    private static final Pattern DOB = Pattern.compile("(?i)\\b(?:date of birth|dob|birth)\\b[^\\n0-9]{0,20}");
    private static final Pattern NAME_LABEL = Pattern.compile("(?im)^\\s*(?:name|नाम)\\s*(?:/\\s*name)?\\s*[:\\-]?\\s*(.*)$");
    private static final Pattern FATHER_LABEL = Pattern.compile("(?im)^\\s*(?:father'?s?\\s*name|पिता[^\\n]*)\\s*[:\\-]?\\s*(.*)$");

    static int score(String text) {
        int s = 0;
        if (WORDS.matcher(text).find()) s += 3;
        if (number(text) != null) s += 3;
        return s;
    }

    /** A PAN as spoken or typed ("abcde 1234 f"), cleaned and checked; null if it isn't one. */
    public static String clean(String s) {
        if (s == null) return null;
        String t = s.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9|]", "");
        if (t.length() != 10) return null;
        String fixed = OcrFix.toLetters(t.substring(0, 5)) + OcrFix.toDigits(t.substring(5, 9)) + OcrFix.toLetters(t.substring(9));
        return VALID.matcher(fixed).matches() ? fixed : null;
    }

    /** The PAN in the text, or null. */
    static String number(String text) {
        Matcher m = CANDIDATE.matcher(text);
        while (m.find()) {
            String head = m.group(1);
            String digits = m.group(2);
            // Most of the digit block must really be digits, and the letter block mostly letters.
            if (OcrFix.digitCount(digits) < 2 || OcrFix.digitCount(head) > 2) continue;
            String pan = clean(head + digits + m.group(3));
            if (pan != null) return pan;
        }
        return null;
    }

    public static VaultDoc extract(String raw) {
        String text = OcrFix.normalize(raw);
        String pan = number(text);
        if (pan == null) return null;
        VaultDoc d = new VaultDoc(DocType.PAN);
        d.number = pan;
        java.time.LocalDate dob = DocDates.after(text, DOB, 40);
        if (dob == null) dob = DocDates.first(text);
        if (dob != null) d.put(VaultDoc.DOB, dob.toString());
        d.name = labelled(text, NAME_LABEL);
        String father = labelled(text, FATHER_LABEL);
        if (father != null) d.put(VaultDoc.FATHER, father);
        if (d.name == null) d.name = nameAfterHeader(text);
        return d;
    }

    /** The value after a label on the same line, or on the next line when the label stands alone. */
    static String labelled(String text, Pattern label) {
        Matcher m = label.matcher(text);
        while (m.find()) {
            String same = m.group(1).trim();
            if (AadhaarExtractor.looksLikeName(same)) return AadhaarExtractor.titleCase(same);
            int next = text.indexOf('\n', m.end());
            if (next >= 0) {
                int stop = text.indexOf('\n', next + 1);
                String line = text.substring(next + 1, stop < 0 ? text.length() : stop);
                if (AadhaarExtractor.looksLikeName(line)) return AadhaarExtractor.titleCase(line);
            }
        }
        return null;
    }

    /** Old cards: the first name-like line after "GOVT. OF INDIA". */
    private static String nameAfterHeader(String text) {
        String[] lines = text.split("\n");
        boolean header = false;
        for (String l : lines) {
            String low = l.toLowerCase(Locale.ROOT);
            if (low.contains("govt") || low.contains("government")) {
                header = true;
                continue;
            }
            if (header && AadhaarExtractor.looksLikeName(l) && !low.contains("tax") && !low.contains("department")) {
                return AadhaarExtractor.titleCase(l);
            }
        }
        return null;
    }
}
