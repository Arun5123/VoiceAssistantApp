package com.example.voiceassistant.features.vault;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Aadhaar card / e-Aadhaar: the 12-digit number (printed "2345 6789 0123", checked with Verhoeff;
 * the 16-digit VID is skipped), a masked "XXXX XXXX 4321", the holder's name, date or year of birth
 * and gender.
 */
public final class AadhaarExtractor {
    private AadhaarExtractor() {}

    private static final String G = "[" + OcrFix.DIGITISH + "]";
    private static final Pattern NUMBER = Pattern.compile("(?<![0-9A-Za-z])(" + G + "{4})[ \\t]?(" + G + "{4})[ \\t]?(" + G + "{4})(?![0-9A-Za-z])");
    private static final Pattern MASKED = Pattern.compile("(?i)(?<![0-9A-Za-z])[x*•]{4}[ \\t]?[x*•]{4}[ \\t]?([0-9]{4})(?![0-9])");
    private static final Pattern WORDS = Pattern.compile(
            "(?i)aadhaa?r|adhaa?r|unique identification|uidai|\\bvid\\b|mera aadhaar|ஆதார்|आधार");
    private static final Pattern DOB = Pattern.compile("(?i)\\b(?:dob|d\\.o\\.b\\.?|date of birth|birth date)\\b\\s*[:\\-]?");
    private static final Pattern YOB = Pattern.compile("(?i)\\b(?:year of birth|yob)\\s*[:\\-]?\\s*((?:19|20)\\d{2})\\b");
    private static final Pattern GENDER = Pattern.compile("(?i)\\b(male|female|transgender)\\b");
    private static final Pattern NOT_NAME = Pattern.compile(
            "(?i)government|india|unique|authority|aadhaa?r|address|dob|birth|male|female|enrol|help|www|uidai|vid|issue|download|signature|valid|father|s/o|d/o|w/o|c/o");

    /** How strongly the text looks like an Aadhaar card. */
    static int score(String text) {
        int s = 0;
        if (WORDS.matcher(text).find()) s += 3;
        if (text.toLowerCase(Locale.ROOT).contains("government of india")) s += 1;
        if (bestNumber(text) != null) s += 2;
        if (MASKED.matcher(text).find()) s += 2;
        return s;
    }

    /** The details, or null when no Aadhaar number could be read. */
    public static VaultDoc extract(String raw) {
        String text = OcrFix.normalize(raw);
        VaultDoc d = new VaultDoc(DocType.AADHAAR);
        String[] best = bestNumber(text);
        if (best != null) {
            d.number = best[0];
            d.uncertain = best[1] != null;
        } else {
            Matcher m = MASKED.matcher(text);
            if (!m.find()) return null;
            d.number = m.group(1);
            d.masked = true;
        }
        Matcher yob = YOB.matcher(text);
        java.time.LocalDate dob = DocDates.after(text, DOB, 30);
        if (dob != null) d.put(VaultDoc.DOB, dob.toString());
        else if (yob.find()) d.put(VaultDoc.DOB, yob.group(1));
        Matcher g = GENDER.matcher(text);
        if (g.find()) d.put(VaultDoc.GENDER, g.group(1).toLowerCase(Locale.ROOT));
        d.name = name(text);
        return d;
    }

    /** {number, null} for a checksum-valid number, {number, "?"} for one that only looks right; null if none. */
    static String[] bestNumber(String text) {
        List<String> plausible = new ArrayList<>();
        for (String line : text.split("\n")) {
            if (line.toLowerCase(Locale.ROOT).matches(".*\\bvid\\b.*")) continue; // the Virtual ID, not the number
            Matcher m = NUMBER.matcher(line);
            while (m.find()) {
                if (partOfLonger(line, m.start(), m.end())) continue;
                String digits = OcrFix.toDigits(m.group(1) + m.group(2) + m.group(3));
                if (!digits.matches("\\d{12}") || OcrFix.digitCount(m.group()) < 7) continue;
                if (digits.charAt(0) == '0' || digits.charAt(0) == '1') continue; // never starts with 0 or 1
                if (Verhoeff.valid(digits)) return new String[] {digits, null};
                plausible.add(digits);
            }
        }
        return plausible.isEmpty() ? null : new String[] {plausible.get(0), "?"};
    }

    /** Whether the 12 digits are the middle of a longer run (a 16-digit VID, a phone number). */
    private static boolean partOfLonger(String line, int start, int end) {
        int i = start - 1;
        if (i >= 0 && (line.charAt(i) == ' ' || line.charAt(i) == '\t')) i--;
        if (i >= 0 && Character.isDigit(line.charAt(i))) return true;
        int j = end;
        if (j < line.length() && (line.charAt(j) == ' ' || line.charAt(j) == '\t')) j++;
        return j < line.length() && Character.isDigit(line.charAt(j));
    }

    /** The holder: the name line just above the date of birth (Aadhaar prints name, DOB, gender). */
    static String name(String text) {
        String[] lines = text.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String l = lines[i].toLowerCase(Locale.ROOT);
            if (l.matches(".*\\b(?:dob|d\\.o\\.b|date of birth|year of birth|yob)\\b.*")) {
                for (int k = i - 1; k >= 0 && k >= i - 2; k--) {
                    if (looksLikeName(lines[k])) return titleCase(lines[k]);
                }
            }
        }
        return null;
    }

    static boolean looksLikeName(String line) {
        String l = line.trim();
        if (!l.matches("[A-Za-z][A-Za-z .']{2,40}")) return false;
        if (NOT_NAME.matcher(l).find()) return false;
        String[] words = l.split("\\s+");
        return words.length >= 1 && words.length <= 4;
    }

    static String titleCase(String s) {
        StringBuilder b = new StringBuilder();
        for (String w : s.trim().split("\\s+")) {
            if (w.isEmpty()) continue;
            if (b.length() > 0) b.append(' ');
            if (w.length() <= 2 && w.endsWith(".")) b.append(w.toUpperCase(Locale.ROOT));
            else b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1).toLowerCase(Locale.ROOT));
        }
        return b.toString();
    }
}
