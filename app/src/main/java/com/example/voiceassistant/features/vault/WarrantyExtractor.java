package com.example.voiceassistant.features.vault;

import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Warranty card or purchase invoice: the product and brand, serial number, purchase date and the
 * warranty period ("1 year warranty", "Warranty: 24 months"), giving the expiry; an explicit
 * "warranty valid till" date wins.
 */
public final class WarrantyExtractor {
    private WarrantyExtractor() {}

    private static final String NUM = "(\\d{1,2}|one|two|three|four|five|six|seven|ten|twelve|eighteen|twenty[ -]?four|thirty[ -]?six)";
    private static final String UNIT = "(years?|yrs?|months?|mths?|mos?)";
    private static final Pattern PERIOD_BEFORE = Pattern.compile(
            "(?i)\\b" + NUM + "\\s*(?:\\(\\s*\\w+\\s*\\)\\s*)?[- ]?" + UNIT + "\\b[^\\n]{0,30}?\\b(?:warranty|guarantee)");
    private static final Pattern PERIOD_AFTER = Pattern.compile(
            "(?i)\\b(?:warranty|guarantee)(?:\\s*(?:period|term|duration|cover))?\\s*(?:of|for|is)?\\s*[:\\-]?\\s*" + NUM + "\\s*(?:\\(\\s*\\w+\\s*\\)\\s*)?[- ]?" + UNIT + "\\b");
    private static final Pattern VALID_TILL = Pattern.compile(
            "(?i)warranty\\s*(?:valid\\s*)?(?:till|until|upto|up\\s*to|expires?(?:\\s*on)?|expiry(?:\\s*date)?|end\\s*date|ends?(?:\\s*on)?)|valid\\s*(?:till|until|upto|up\\s*to)");
    private static final Pattern PURCHASE = Pattern.compile(
            "(?i)date\\s*of\\s*(?:purchase|sale|invoice|installation)|purchase\\s*date|purchased\\s*on|invoice\\s*date|bill\\s*date|sold\\s*on|inv\\.?\\s*date|\\bdated?\\b");
    private static final Pattern PRODUCT_LABEL = Pattern.compile(
            "(?im)^\\s*(?:product(?:\\s*name|\\s*description)?|item(?:\\s*description)?|description|model(?:\\s*name)?|appliance)\\s*[:\\-]\\s*(.+)$");
    private static final Pattern SERIAL = Pattern.compile(
            "(?i)\\b(?:serial\\s*(?:no|number)|s/?n|sr\\.?\\s*no|imei(?:\\s*(?:no|1))?)\\.?\\s*[:\\-]?\\s*([A-Z0-9][A-Z0-9\\-]{4,24})");
    private static final Pattern MODEL = Pattern.compile("(?i)\\bmodel\\s*(?:no|number|#)\\.?\\s*[:\\-]?\\s*([A-Z0-9][A-Z0-9\\-/.]{2,24})");
    private static final Pattern WORDS = Pattern.compile("(?i)warranty|guarantee|serial\\s*no|date\\s*of\\s*purchase|invoice");
    /** Lines about the service centre, not the product ("Customer care phone"). */
    private static final Pattern CONTACT_LINE = Pattern.compile("(?i)customer|care|call|toll|helpline|tel\\b|contact|e-?mail|www|http|service\\s*cent|sms|whatsapp|not\\s*covered|exclu");

    static int score(String text) {
        int s = 0;
        if (Pattern.compile("(?i)warranty|guarantee").matcher(text).find()) s += 4;
        if (WORDS.matcher(text).find()) s += 1;
        if (months(text) > 0) s += 2;
        return s;
    }

    static int number(String n) {
        String w = n.toLowerCase(Locale.ROOT).replaceAll("[ -]", "");
        switch (w) {
            case "one": return 1;
            case "two": return 2;
            case "three": return 3;
            case "four": return 4;
            case "five": return 5;
            case "six": return 6;
            case "seven": return 7;
            case "ten": return 10;
            case "twelve": return 12;
            case "eighteen": return 18;
            case "twentyfour": return 24;
            case "thirtysix": return 36;
            default:
                try {
                    return Integer.parseInt(w);
                } catch (NumberFormatException e) {
                    return 0;
                }
        }
    }

    /** The warranty length in months (the longest one printed, e.g. compressor cover), or 0. */
    static int months(String text) {
        int best = 0;
        for (Pattern p : new Pattern[] {PERIOD_BEFORE, PERIOD_AFTER}) {
            Matcher m = p.matcher(text);
            while (m.find()) {
                int n = number(m.group(1));
                boolean years = m.group(2).toLowerCase(Locale.ROOT).startsWith("y");
                int months = years ? n * 12 : n;
                if (months > 0 && months <= 240 && months > best) best = months;
            }
        }
        return best;
    }

    /** The main (standard) warranty: the first period printed, which is the product's own cover. */
    static int mainMonths(String text) {
        int at = Integer.MAX_VALUE;
        int months = 0;
        for (Pattern p : new Pattern[] {PERIOD_BEFORE, PERIOD_AFTER}) {
            Matcher m = p.matcher(text);
            while (m.find()) {
                int n = number(m.group(1));
                int v = m.group(2).toLowerCase(Locale.ROOT).startsWith("y") ? n * 12 : n;
                if (v > 0 && v <= 240 && m.start() < at) {
                    at = m.start();
                    months = v;
                }
            }
        }
        return months;
    }

    public static VaultDoc extract(String raw) {
        String text = OcrFix.normalize(raw);
        VaultDoc d = new VaultDoc(DocType.WARRANTY);
        String product = productLine(text);
        String item = Items.product(product != null ? product : productText(text));
        String brand = Items.brand(text);
        if (product != null) d.put(VaultDoc.MODEL, product);
        if (item != null) d.put(VaultDoc.ITEM, item);
        if (brand != null) d.put(VaultDoc.BRAND, brand);
        Matcher s = SERIAL.matcher(text);
        if (s.find() && OcrFix.digitCount(s.group(1)) >= 2) {
            d.number = s.group(1).toUpperCase(Locale.ROOT);
            d.put(VaultDoc.SERIAL, d.number);
        }
        Matcher mo = MODEL.matcher(text);
        if (mo.find() && d.field(VaultDoc.MODEL) == null) d.put(VaultDoc.MODEL, mo.group(1));
        LocalDate purchase = DocDates.after(text, PURCHASE, 40);
        if (purchase == null) purchase = DocDates.first(text);
        int months = mainMonths(text);
        if (purchase != null) d.put(VaultDoc.PURCHASE, purchase.toString());
        if (months > 0) d.put(VaultDoc.MONTHS, String.valueOf(months));
        LocalDate till = DocDates.after(text, VALID_TILL, 40);
        if (till != null && (purchase == null || till.isAfter(purchase))) d.expiry = till;
        else if (purchase != null && months > 0) d.expiry = purchase.plusMonths(months).minusDays(1);
        d.label = label(brand, item);
        if (item == null && brand == null && d.number == null && d.expiry == null && purchase == null) return null;
        return d;
    }

    static String label(String brand, String item) {
        if (item != null && brand != null) return brand + " " + item + " warranty";
        if (item != null) return item + " warranty";
        if (brand != null) return brand + " warranty";
        return "warranty card";
    }

    /** The "Product: ..." line, if printed. */
    private static String productLine(String text) {
        Matcher m = PRODUCT_LABEL.matcher(text);
        while (m.find()) {
            String v = m.group(1).replaceAll("\\s+", " ").trim();
            if (v.length() >= 2 && !CONTACT_LINE.matcher(v).find()) return v;
        }
        return null;
    }

    /** The text without the service-centre lines, where the product is named. */
    private static String productText(String text) {
        StringBuilder b = new StringBuilder();
        for (String line : text.split("\n")) {
            if (!CONTACT_LINE.matcher(line).find()) b.append(line).append('\n');
        }
        return b.toString();
    }
}
