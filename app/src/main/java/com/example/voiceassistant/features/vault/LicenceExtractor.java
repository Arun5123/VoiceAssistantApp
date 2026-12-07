package com.example.voiceassistant.features.vault;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Driving licence: the number (state, RTO, year of issue, 7 digits: "TN09 20110012345",
 * "KA-01-2015-0001234"), the holder, date of birth, issue date and validity (the non-transport
 * "valid till" date is the expiry).
 */
public final class LicenceExtractor {
    private LicenceExtractor() {}

    static final Set<String> STATES = new HashSet<>(Arrays.asList(
            "AN", "AP", "AR", "AS", "BR", "CH", "CG", "CT", "DD", "DL", "DN", "GA", "GJ", "HP", "HR", "JH", "JK", "KA", "KL",
            "LA", "LD", "MH", "ML", "MN", "MP", "MZ", "NL", "OD", "OR", "PB", "PY", "RJ", "SK", "TN", "TR", "TS", "TG", "UK",
            "UA", "UP", "WB"));
    private static final String G = "[" + OcrFix.DIGITISH + "]";
    private static final Pattern NUMBER = Pattern.compile(
            "(?<![A-Za-z0-9])([A-Za-z0-9]{2})[ \\-]?(" + G + "{2})[ \\-/]?((?:19|20|I9|2O|l9)" + G + "{2})[ \\-/]?(" + G + "{7})(?![A-Za-z0-9])");
    private static final Pattern LABELLED = Pattern.compile(
            "(?i)\\b(?:dl|licen[cs]e)\\s*(?:no|number|#)\\.?\\s*[:\\-]?\\s*([A-Z]{2}[A-Z0-9 \\-/]{6,18}[0-9])");
    private static final Pattern WORDS = Pattern.compile(
            "(?i)driving\\s*licen[cs]e|\\bdl\\s*no|licen[cs]e\\s*no|transport\\s*department|union\\s*of\\s*india|form\\s*7|\\bcov\\b|\\blmv\\b|\\bmcwg\\b");
    static final Pattern VALID_TILL = Pattern.compile(
            "(?i)\\b(?:valid\\s*(?:till|until|upto|up\\s*to|to)|validity(?:\\s*\\((?:nt|tr|non[- ]?transport|transport)\\))?|\\(nt\\)|\\bnt\\b|non[- ]?transport|expiry(?:\\s*date)?|date\\s*of\\s*expiry)\\s*[:\\-]?");
    private static final Pattern TRANSPORT = Pattern.compile("(?i)\\(tr\\)|\\btransport\\b(?!\\s*department)");
    private static final Pattern ISSUE = Pattern.compile("(?i)\\b(?:date\\s*of\\s*issue|doi|issued\\s*on|issue\\s*date|first\\s*issue)\\s*[:\\-]?");
    private static final Pattern DOB = Pattern.compile("(?i)\\b(?:date\\s*of\\s*birth|dob|d\\.o\\.b\\.?)\\s*[:\\-]?");
    private static final Pattern NAME_LABEL = Pattern.compile("(?im)^\\s*name\\s*[:\\-]?\\s*(.*)$");

    static int score(String text) {
        int s = 0;
        if (WORDS.matcher(text).find()) s += 3;
        if (number(text) != null) s += 3;
        return s;
    }

    /** A licence number as spoken or typed, cleaned; null if it isn't one. */
    public static String clean(String s) {
        if (s == null) return null;
        return number(s.toUpperCase(Locale.ROOT));
    }

    /** The licence number in the text, formatted "TN09 20110012345", or null. */
    static String number(String text) {
        Matcher m = NUMBER.matcher(text);
        while (m.find()) {
            String state = OcrFix.toLetters(m.group(1));
            if (!STATES.contains(state)) continue;
            String rto = OcrFix.toDigits(m.group(2));
            String year = OcrFix.toDigits(m.group(3));
            String serial = OcrFix.toDigits(m.group(4));
            if (!(rto + year + serial).matches("\\d{13}")) continue;
            int y = Integer.parseInt(year);
            if (y < 1950 || y > 2100) continue;
            return state + rto + " " + year + serial;
        }
        Matcher l = LABELLED.matcher(text);
        if (l.find()) {
            String v = l.group(1).toUpperCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
            if (OcrFix.digitCount(v) >= 6 && STATES.contains(v.substring(0, 2))) return v;
        }
        return null;
    }

    public static VaultDoc extract(String raw) {
        String text = OcrFix.normalize(raw);
        String no = number(text);
        if (no == null) return null;
        VaultDoc d = new VaultDoc(DocType.DRIVING_LICENCE);
        d.number = no;
        d.expiry = validity(text);
        LocalDate issued = DocDates.after(text, ISSUE, 30);
        if (issued != null) d.put(VaultDoc.ISSUED, issued.toString());
        LocalDate dob = DocDates.after(text, DOB, 30);
        if (dob != null) d.put(VaultDoc.DOB, dob.toString());
        d.name = PanExtractor.labelled(text, NAME_LABEL);
        return d;
    }

    /** The non-transport validity; the latest "valid till" date when the kinds aren't marked. */
    static LocalDate validity(String text) {
        LocalDate best = null;
        for (String line : text.split("\n")) {
            if (!VALID_TILL.matcher(line).find()) continue;
            boolean transportOnly = TRANSPORT.matcher(line).find() && !line.toLowerCase(Locale.ROOT).matches(".*(?:\\bnt\\b|non[- ]?transport).*");
            if (transportOnly) continue;
            List<DocDates.Found> f = DocDates.all(line);
            for (DocDates.Found x : f) if (best == null || x.date.isAfter(best)) best = x.date;
        }
        if (best == null) best = DocDates.after(text, VALID_TILL, 40);
        return best;
    }
}
