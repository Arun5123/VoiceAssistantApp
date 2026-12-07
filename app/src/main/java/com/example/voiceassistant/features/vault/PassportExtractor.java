package com.example.voiceassistant.features.vault;

import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Indian passport: the number (a letter and 7 digits, "M1234567"), name, date of birth and date of
 * expiry. The machine-readable lines at the bottom are preferred because they carry check digits.
 */
public final class PassportExtractor {
    private PassportExtractor() {}

    private static final Pattern MRZ2 = Pattern.compile(
            "([A-Z0-9<]{9})([0-9<OIlSB])([A-Z<]{3})([0-9OIlSB]{6})([0-9OIlSB<])([MFX<])([0-9OIlSB]{6})([0-9OIlSB<])");
    private static final Pattern MRZ1 = Pattern.compile("P[A-Z<]([A-Z<]{3})([A-Z<]{5,})");
    private static final Pattern LABELLED = Pattern.compile("(?i)passport\\s*(?:no|number|#)\\.?\\s*[:\\-/]?\\s*(?:[^\\n]*\\n)?\\s*([A-Z][0-9OIlSB]{7})(?![A-Za-z0-9])");
    private static final Pattern BARE = Pattern.compile("(?<![A-Za-z0-9])([A-Z])\\s?([0-9OIlSB]{7})(?![A-Za-z0-9])");
    private static final Pattern WORDS = Pattern.compile("(?i)passport|republic\\s*of\\s*india|p<ind|place\\s*of\\s*issue|nationality");
    static final Pattern EXPIRY = Pattern.compile("(?i)date\\s*of\\s*expiry|expiry\\s*date|valid\\s*(?:till|until|upto)|समाप्ति");
    private static final Pattern DOB = Pattern.compile("(?i)date\\s*of\\s*birth|\\bdob\\b");

    static int score(String text) {
        int s = 0;
        if (WORDS.matcher(text).find()) s += 3;
        if (mrz(text) != null) s += 4;
        return s;
    }

    /** A passport number as spoken or typed ("m 1 2 3 4 5 6 7"), cleaned; null if it isn't one. */
    public static String clean(String s) {
        if (s == null) return null;
        String t = s.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
        if (t.length() != 8 || !Character.isLetter(t.charAt(0))) return null;
        String fixed = OcrFix.toLetters(t.substring(0, 1)) + OcrFix.toDigits(t.substring(1));
        return fixed.matches("[A-Z][0-9]{7}") ? fixed : null;
    }

    /** ICAO 9303 check digit (weights 7, 3, 1). */
    static int check(String s) {
        int[] w = {7, 3, 1};
        int sum = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            int v = ch == '<' ? 0 : Character.isDigit(ch) ? ch - '0' : ch - 'A' + 10;
            sum += v * w[i % 3];
        }
        return sum % 10;
    }

    /** Parsed MRZ line 2: {number, dobYYMMDD, expiryYYMMDD}, or null when it's absent or fails its checks. */
    static String[] mrz(String text) {
        for (String line : text.split("\n")) {
            String l = line.replace(" ", "").toUpperCase(Locale.ROOT);
            if (l.length() < 28) continue;
            Matcher m = MRZ2.matcher(l);
            if (!m.find()) continue;
            String no = m.group(1);
            String noFixed = no.isEmpty() ? no : OcrFix.toLetters(no.substring(0, 1)) + OcrFix.toDigits(no.substring(1));
            String dob = OcrFix.toDigits(m.group(4));
            String exp = OcrFix.toDigits(m.group(7));
            boolean noOk = String.valueOf(check(noFixed)).equals(OcrFix.toDigits(m.group(2)));
            boolean dobOk = String.valueOf(check(dob)).equals(OcrFix.toDigits(m.group(5)));
            boolean expOk = String.valueOf(check(exp)).equals(OcrFix.toDigits(m.group(8)));
            if (noOk && (dobOk || expOk)) return new String[] {noFixed.replace("<", ""), dobOk ? dob : null, expOk ? exp : null};
        }
        return null;
    }

    static LocalDate yymmdd(String s, boolean expiry) {
        if (s == null) return null;
        try {
            int yy = Integer.parseInt(s.substring(0, 2));
            int year = expiry ? 2000 + yy : (yy > LocalDate.now().getYear() % 100 ? 1900 + yy : 2000 + yy);
            return LocalDate.of(year, Integer.parseInt(s.substring(2, 4)), Integer.parseInt(s.substring(4, 6)));
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static VaultDoc extract(String raw) {
        String text = OcrFix.normalize(raw);
        VaultDoc d = new VaultDoc(DocType.PASSPORT);
        String[] mrz = mrz(text);
        if (mrz != null) {
            d.number = mrz[0];
            d.expiry = yymmdd(mrz[2], true);
            LocalDate dob = yymmdd(mrz[1], false);
            if (dob != null) d.put(VaultDoc.DOB, dob.toString());
        } else {
            Matcher m = LABELLED.matcher(text);
            String no = m.find() ? clean(m.group(1)) : null;
            if (no == null && WORDS.matcher(text).find()) {
                Matcher b = BARE.matcher(text);
                while (b.find() && no == null) {
                    if (OcrFix.digitCount(b.group(2)) >= 5) no = clean(b.group(1) + b.group(2));
                }
            }
            if (no == null) return null;
            d.number = no;
        }
        if (d.expiry == null) d.expiry = DocDates.after(text, EXPIRY, 40);
        if (d.field(VaultDoc.DOB) == null) {
            LocalDate dob = DocDates.after(text, DOB, 40);
            if (dob != null) d.put(VaultDoc.DOB, dob.toString());
        }
        d.name = mrzName(text);
        return d;
    }

    /** "P<INDKUMAR<<RAVI<SHANKAR<<<" -> "Ravi Shankar Kumar". */
    static String mrzName(String text) {
        for (String line : text.split("\n")) {
            String l = line.replace(" ", "").toUpperCase(Locale.ROOT);
            Matcher m = MRZ1.matcher(l);
            if (!m.lookingAt() || !"IND".equals(m.group(1)) && !l.startsWith("P<")) continue;
            String[] parts = m.group(2).split("<<", 2);
            String surname = parts[0].replace('<', ' ').trim();
            String given = parts.length > 1 ? parts[1].replace('<', ' ').trim() : "";
            String full = (given + " " + surname).trim();
            if (!full.isEmpty()) return AadhaarExtractor.titleCase(full);
        }
        return null;
    }
}
