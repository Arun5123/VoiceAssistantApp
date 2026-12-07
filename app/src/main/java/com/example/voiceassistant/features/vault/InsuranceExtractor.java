package com.example.voiceassistant.features.vault;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Insurance policy schedule (motor, health, life, travel, home): policy number, insurer, kind,
 * vehicle number for motor cover, premium, sum insured, and the expiry or next renewal date
 * ("Period of Insurance: 15/03/2025 to 14/03/2026", "Policy Expiry Date", "Next premium due").
 */
public final class InsuranceExtractor {
    private InsuranceExtractor() {}

    private static final Pattern POLICY_NO = Pattern.compile(
            "(?i)\\bpolicy\\s*(?:no|number|num|#)\\.?\\s*[:\\-.]?\\s*(?:\\n\\s*)?([A-Z0-9][A-Z0-9/\\-]{5,34}[A-Z0-9])(?![A-Za-z0-9])");
    private static final Pattern WORDS = Pattern.compile(
            "(?i)insurance|policy\\s*(?:schedule|no|number|holder|period)|premium|sum\\s*(?:insured|assured)|insured|nominee|\\bidv\\b|mediclaim|assurance");
    /** Next renewal for life/health policies paid yearly: the date that matters. */
    private static final Pattern RENEWAL = Pattern.compile(
            "(?i)next\\s*(?:premium\\s*)?(?:due|renewal)(?:\\s*date)?|due\\s*date\\s*of\\s*next\\s*premium|renewal\\s*(?:due\\s*)?date|date\\s*of\\s*next\\s*renewal");
    private static final Pattern EXPIRY = Pattern.compile(
            "(?i)policy\\s*expiry(?:\\s*date)?|expiry\\s*date|date\\s*of\\s*expiry|expires?\\s*on|policy\\s*end\\s*date|end\\s*date|risk\\s*end(?:\\s*date)?"
                    + "|valid\\s*(?:till|until|upto|up\\s*to)|cover\\s*(?:ends|end\\s*date)|to\\s*(?:mid\\s*night|midnight)\\s*(?:of)?");
    private static final Pattern PERIOD = Pattern.compile(
            "(?i)(?:period\\s*of\\s*(?:insurance|cover)|policy\\s*period|insurance\\s*period|policy\\s*term|cover\\s*period|period)");
    private static final Pattern PREMIUM = Pattern.compile(
            "(?i)\\b(total|gross|final|net|annual|installment|instalment)?\\s*premium(?:\\s*(?:amount|payable|paid))?"
                    + "(?:\\s*\\((?:rs\\.?|inr|₹|incl[^)]*)\\))?(?:\\s*\\(?(?:incl(?:uding|\\.)?|inclusive\\s*of)\\s*(?:gst|taxes?)\\)?)?"
                    + "\\s*[:\\-]?\\s*(?:rs\\.?|inr|₹)?\\s*([0-9OIlS][0-9OIlS,]*(?:\\.\\d{1,2})?)(?![0-9/\\-.]*[/\\-]\\d)");
    private static final Pattern SUM = Pattern.compile(
            "(?i)(?:sum\\s*(?:insured|assured)|\\bidv\\b|insured\\s*declared\\s*value)[^0-9\\n]{0,25}([0-9][0-9,]*(?:\\.\\d{1,2})?)");
    private static final Pattern MATURITY = Pattern.compile("(?i)date\\s*of\\s*maturity|maturity\\s*date");

    static int score(String text) {
        int s = 0;
        Matcher w = WORDS.matcher(text);
        while (w.find() && s < 6) s += 2;
        if (Items.insurer(text) != null) s += 2;
        if (policyNumber(text) != null) s += 2;
        return s;
    }

    static String policyNumber(String text) {
        Matcher m = POLICY_NO.matcher(text);
        while (m.find()) {
            String v = m.group(1).toUpperCase(Locale.ROOT);
            if (OcrFix.digitCount(v) >= 4) return v;
        }
        return null;
    }

    /** Insurance kind from the wording: car, bike, health, life, travel, home; null when unclear. */
    static String kind(String text) {
        String t = text.toLowerCase(Locale.ROOT);
        if (t.matches("(?s).*(?:two[\\s-]*wheeler|motor\\s*cycle|scooter|\\bbike\\b|\\bmcwg\\b).*")) return "bike";
        if (t.matches("(?s).*(?:private\\s*car|motor\\s*(?:insurance|policy|package)|\\bcar\\b|four[\\s-]*wheeler|\\bidv\\b|vehicle).*")) return "car";
        if (t.matches("(?s).*(?:health|mediclaim|hospitali[sz]ation|medical|family\\s*floater|optima|star\\s*health|niva\\s*bupa|care\\s*health).*")) return "health";
        if (t.matches("(?s).*(?:travel|overseas|trip).*")) return "travel";
        if (t.matches("(?s).*(?:home\\s*insurance|householder|fire\\s*policy|building\\s*insurance|griha).*")) return "home";
        if (t.matches("(?s).*(?:life|term\\s*plan|sum\\s*assured|\\blic\\b|endowment|jeevan|maturity).*")) return "life";
        return null;
    }

    public static VaultDoc extract(String raw) {
        String text = OcrFix.normalize(raw);
        if (!WORDS.matcher(text).find() && Items.insurer(text) == null) return null;
        VaultDoc d = new VaultDoc(DocType.INSURANCE);
        d.number = policyNumber(text);
        String insurer = Items.insurer(text);
        if (insurer != null) d.put(VaultDoc.INSURER, insurer);
        String kind = kind(text);
        if (kind != null) d.put(VaultDoc.KIND, kind);
        if ("car".equals(kind) || "bike".equals(kind)) {
            String reg = RcExtractor.regNo(text.toUpperCase(Locale.ROOT));
            if (reg != null) d.put(VaultDoc.VEHICLE, reg);
        }
        d.expiry = expiry(text);
        String premium = amount(text, PREMIUM);
        if (premium != null) d.put(VaultDoc.PREMIUM, premium);
        Matcher s = SUM.matcher(text);
        if (s.find()) d.put(VaultDoc.SUM, s.group(1).replace(",", ""));
        LocalDate maturity = DocDates.after(text, MATURITY, 40);
        if (maturity != null) d.put(VaultDoc.MATURITY, maturity.toString());
        d.label = label(kind, insurer);
        if (d.number == null && d.expiry == null && insurer == null) return null;
        return d;
    }

    static String label(String kind, String insurer) {
        if (kind != null) return kind + " insurance";
        return insurer != null ? insurer + " insurance" : "insurance policy";
    }

    /** Renewal date first, then the stated expiry, then the end of the policy period. */
    static LocalDate expiry(String text) {
        LocalDate r = DocDates.after(text, RENEWAL, 50);
        if (r != null) return r;
        LocalDate e = DocDates.after(text, EXPIRY, 50);
        if (e != null) return e;
        // "Period of Insurance: From 15/03/2025 to 14/03/2026" (the second date on that line or the next).
        Matcher p = PERIOD.matcher(text);
        while (p.find()) {
            String tail = text.substring(p.end(), Math.min(text.length(), p.end() + 120));
            List<DocDates.Found> f = DocDates.all(tail);
            if (f.size() >= 2) return f.get(1).date.isAfter(f.get(0).date) ? f.get(1).date : f.get(0).date;
        }
        return null;
    }

    /** The amount after the best premium label ("total" over plain "premium"), in rupees without commas. */
    static String amount(String text, Pattern label) {
        String best = null;
        int bestRank = -1;
        Matcher m = label.matcher(text);
        while (m.find()) {
            String digits = OcrFix.toDigits(m.group(2)).replace(",", "");
            double v;
            try {
                v = Double.parseDouble(digits);
            } catch (NumberFormatException e) {
                continue;
            }
            if (v < 100) continue; // a stray number, not a premium
            String q = m.group(1) == null ? "" : m.group(1).toLowerCase(Locale.ROOT);
            int rank = q.matches("total|final|gross") ? 3 : q.isEmpty() ? 1 : 2;
            if (rank > bestRank) {
                bestRank = rank;
                best = digits.endsWith(".00") ? digits.substring(0, digits.length() - 3) : digits;
            }
        }
        return best;
    }
}
