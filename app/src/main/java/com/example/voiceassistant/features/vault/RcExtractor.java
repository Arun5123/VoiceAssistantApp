package com.example.voiceassistant.features.vault;

import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Vehicle registration certificate (RC): the registration number ("TN 09 AB 1234", "KA01MJ2345",
 * Bharat series "22 BH 1234 AA"), owner, maker/model and registration validity.
 */
public final class RcExtractor {
    private RcExtractor() {}

    private static final String G = "[" + OcrFix.DIGITISH + "]";
    private static final Pattern REG = Pattern.compile(
            "(?<![A-Za-z0-9])([A-Za-z0-9]{2})[ \\-.]?(" + G + "{1,2})[ \\-.]?([A-Za-z]{1,3})[ \\-.]?(" + G + "{4})(?![A-Za-z0-9])");
    private static final Pattern BH = Pattern.compile("(?<![A-Za-z0-9])(\\d{2})[ \\-]?BH[ \\-]?(\\d{4})[ \\-]?([A-Z]{1,2})(?![A-Za-z0-9])");
    private static final Pattern WORDS = Pattern.compile(
            "(?i)registration\\s*certificate|certificate\\s*of\\s*registration|regn\\.?\\s*no|reg(?:istration)?\\.?\\s*no|chassis|engine\\s*no|form\\s*23|maker'?s?\\s*name|vehicle\\s*class|fuel\\s*(?:type|used)");
    private static final Pattern VALID = Pattern.compile(
            "(?i)(?:regn?\\.?\\s*|registration\\s*)?(?:validity|valid\\s*(?:upto|up\\s*to|till|until))|reg(?:n|istration)?\\.?\\s*upto|fitness\\s*(?:upto|valid)");
    private static final Pattern OWNER = Pattern.compile("(?im)^\\s*(?:owner'?s?\\s*name|owner|name)\\s*[:\\-]?\\s*(.*)$");
    private static final Pattern MAKER = Pattern.compile("(?im)^\\s*(?:maker'?s?\\s*name|maker|make|model|maker\\s*/\\s*model)\\s*[:\\-]?\\s*(.+)$");

    static int score(String text) {
        int s = 0;
        if (WORDS.matcher(text).find()) s += 3;
        if (regNo(text) != null) s += 2;
        return s;
    }

    /** A registration number as spoken or typed ("tn 09 ab 1234"), cleaned; null if it isn't one. */
    public static String clean(String s) {
        if (s == null) return null;
        return regNo(s.toUpperCase(Locale.ROOT));
    }

    /** The registration number formatted "TN 09 AB 1234", or null. */
    public static String regNo(String text) {
        Matcher b = BH.matcher(text);
        if (b.find()) return b.group(1) + " BH " + b.group(2) + " " + b.group(3);
        Matcher m = REG.matcher(text);
        while (m.find()) {
            String state = OcrFix.toLetters(m.group(1));
            if (!LicenceExtractor.STATES.contains(state)) continue;
            String rto = OcrFix.toDigits(m.group(2));
            String series = m.group(3).toUpperCase(Locale.ROOT);
            String num = OcrFix.toDigits(m.group(4));
            if (!rto.matches("\\d{1,2}") || !num.matches("\\d{4}")) continue;
            if (OcrFix.digitCount(m.group(4)) < 3) continue;
            if (rto.length() == 1) rto = "0" + rto;
            return state + " " + rto + " " + series + " " + num;
        }
        return null;
    }

    public static VaultDoc extract(String raw) {
        String text = OcrFix.normalize(raw);
        String reg = regNo(text.toUpperCase(Locale.ROOT));
        if (reg == null) return null;
        VaultDoc d = new VaultDoc(DocType.VEHICLE_RC);
        d.number = reg;
        LocalDate valid = DocDates.after(text, VALID, 40);
        d.expiry = valid;
        d.name = PanExtractor.labelled(text, OWNER);
        Matcher mk = MAKER.matcher(text);
        if (mk.find()) d.put(VaultDoc.MODEL, mk.group(1).replaceAll("\\s+", " ").trim());
        String kind = Items.product(text);
        String low = text.toLowerCase(Locale.ROOT);
        if (low.matches("(?s).*(?:motor\\s*cycle|m\\.?cycle|scooter|two\\s*wheeler|mcwg|\\bmc\\b).*")) d.put(VaultDoc.KIND, "bike");
        else if (low.matches("(?s).*(?:motor\\s*car|\\blmv\\b|\\bcar\\b|four\\s*wheeler|sedan|hatchback|suv).*")) d.put(VaultDoc.KIND, "car");
        else if ("bike".equals(kind) || "car".equals(kind)) d.put(VaultDoc.KIND, kind);
        String vehicle = d.field(VaultDoc.KIND);
        d.label = vehicle == null ? "vehicle RC" : vehicle + " RC";
        return d;
    }
}
