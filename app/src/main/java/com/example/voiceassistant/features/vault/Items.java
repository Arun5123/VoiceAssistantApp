package com.example.voiceassistant.features.vault;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Plain names for products, brands, insurers and insurance kinds, shared by the extractors and the questions. */
public final class Items {
    private Items() {}

    /** {canonical, regex of how it's printed or said}. Longer, more specific first. */
    private static final String[][] PRODUCTS = {
            {"washing machine", "washing machine|washer|front load|top load"},
            {"water purifier", "water purifier|ro purifier|ro water|purifier"},
            {"mixer", "mixer grinder|mixer|grinder|juicer"},
            {"microwave", "microwave|oven|otg"},
            {"geyser", "geyser|water heater"},
            {"AC", "air conditioner|split ac|window ac|inverter ac|\\bac\\b|a/c"},
            {"fridge", "refrigerator|fridge|frost free|double door"},
            {"TV", "television|led tv|smart tv|oled|\\btv\\b|\\bt\\.v\\b"},
            {"laptop", "laptop|notebook|macbook|chromebook"},
            {"tablet", "tablet|ipad"},
            {"phone", "smartphone|mobile phone|mobile|iphone|\\bphone\\b|handset"},
            {"watch", "smartwatch|smart watch|\\bwatch\\b"},
            {"earbuds", "earbuds|earphones|headphones|headset|airpods|neckband"},
            {"speaker", "speaker|soundbar|sound bar"},
            {"camera", "camera|dslr"},
            {"printer", "printer"},
            {"chimney", "chimney"},
            {"vacuum cleaner", "vacuum cleaner|vacuum"},
            {"dishwasher", "dishwasher"},
            {"inverter", "inverter|ups"},
            {"battery", "battery"},
            {"fan", "ceiling fan|table fan|\\bfan\\b"},
            {"iron", "\\biron box\\b|\\biron\\b"},
            {"induction stove", "induction"},
            {"stove", "gas stove|hob|stove"},
            {"cooler", "air cooler|cooler"},
            {"bike", "motorcycle|scooter|two wheeler|bike"},
            {"car", "\\bcar\\b"},
    };

    private static final String BRANDS = "samsung|lg|sony|whirlpool|godrej|haier|panasonic|philips|bosch|ifb|voltas|daikin|blue star"
            + "|hitachi|carrier|lloyd|mi|xiaomi|redmi|oneplus|realme|oppo|vivo|apple|dell|hp|lenovo|asus|acer|boat|jbl"
            + "|bajaj|prestige|havells|crompton|usha|orient|v-guard|kent|aquaguard|eureka forbes|preethi|butterfly|tcl"
            + "|vu|motorola|nokia|canon|nikon|epson|brother|faber|elica|luminous|exide|amaron|titan|fastrack|noise|fire-boltt";

    private static final String[][] INSURERS = {
            {"LIC", "\\blic\\b|life insurance corporation"},
            {"HDFC ERGO", "hdfc\\s*ergo"},
            {"HDFC Life", "hdfc\\s*life"},
            {"ICICI Lombard", "icici\\s*lombard"},
            {"ICICI Prudential", "icici\\s*pru"},
            {"Bajaj Allianz", "bajaj\\s*allianz|bajaj\\s*general"},
            {"Tata AIG", "tata\\s*aig"},
            {"Tata AIA", "tata\\s*aia"},
            {"New India Assurance", "new\\s*india\\s*assurance"},
            {"United India Insurance", "united\\s*india"},
            {"Oriental Insurance", "oriental\\s*insurance"},
            {"National Insurance", "national\\s*insurance"},
            {"Star Health", "star\\s*health"},
            {"Niva Bupa", "niva\\s*bupa|max\\s*bupa"},
            {"Care Health", "care\\s*health|religare"},
            {"SBI General", "sbi\\s*general"},
            {"SBI Life", "sbi\\s*life"},
            {"Reliance General", "reliance\\s*general"},
            {"Go Digit", "go\\s*digit|digit\\s*insurance|digit\\s*general"},
            {"Acko", "\\backo\\b"},
            {"Kotak", "kotak\\s*(?:mahindra\\s*)?(?:general|life)"},
            {"IFFCO Tokio", "iffco\\s*tokio"},
            {"Chola MS", "chola(?:mandalam)?\\s*ms"},
            {"Royal Sundaram", "royal\\s*sundaram"},
            {"Future Generali", "future\\s*generali"},
            {"Max Life", "max\\s*life|axis\\s*max"},
            {"Aditya Birla", "aditya\\s*birla"},
            {"ManipalCigna", "manipal\\s*cigna|cigna\\s*ttk"},
            {"Liberty General", "liberty\\s*(?:general|videocon)"},
            {"Shriram General", "shriram\\s*general"},
            {"Universal Sompo", "universal\\s*sompo"},
            {"Zuno", "\\bzuno\\b|edelweiss\\s*general"},
            {"PNB MetLife", "pnb\\s*metlife|metlife"},
            {"Bajaj Allianz Life", "bajaj\\s*allianz\\s*life"},
    };

    private static final Pattern BRAND = Pattern.compile("(?i)\\b(" + BRANDS + ")\\b");

    /** The plain product name in the text ("fridge"), or null. */
    public static String product(String text) {
        if (text == null) return null;
        String t = text.toLowerCase(Locale.ROOT);
        for (String[] p : PRODUCTS) {
            if (Pattern.compile("(?:" + p[1] + ")").matcher(t).find()) return p[0];
        }
        return null;
    }

    /** "refrigerator" -> "fridge"; unknown words stay as they are. */
    public static String canonical(String word) {
        if (word == null) return "";
        String w = word.toLowerCase(Locale.ROOT).trim();
        for (String[] p : PRODUCTS) {
            if (w.matches("(?:" + p[1] + ")") || w.equals(p[0].toLowerCase(Locale.ROOT))) return p[0].toLowerCase(Locale.ROOT);
        }
        return w;
    }

    /** The brand name in the text, as printed in title case ("Samsung"), or null. */
    public static String brand(String text) {
        if (text == null) return null;
        Matcher m = BRAND.matcher(text);
        if (!m.find()) return null;
        String b = m.group(1);
        if (b.length() <= 3) return b.toUpperCase(Locale.ROOT);
        return Character.toUpperCase(b.charAt(0)) + b.substring(1).toLowerCase(Locale.ROOT);
    }

    /** The insurer's name, or null. */
    public static String insurer(String text) {
        if (text == null) return null;
        String t = text.toLowerCase(Locale.ROOT);
        String best = null;
        int bestAt = Integer.MAX_VALUE;
        for (String[] i : INSURERS) {
            Matcher m = Pattern.compile(i[1]).matcher(t);
            // The insurer's own name is usually printed first (the header), before any bank partner.
            if (m.find() && m.start() < bestAt) {
                best = i[0];
                bestAt = m.start();
            }
        }
        if ("Bajaj Allianz".equals(best) && t.matches("(?s).*bajaj\\s*allianz\\s*life.*")) return "Bajaj Allianz Life";
        return best;
    }

    /** Whether an insurance kind and a spoken word mean the same ("bike" and "two wheeler"). */
    public static boolean sameKind(String kind, String word) {
        String k = kind.toLowerCase(Locale.ROOT);
        String w = word.toLowerCase(Locale.ROOT);
        if (k.equals(w)) return true;
        if (k.equals("car")) return w.matches("motor|vehicle|four wheeler|car");
        if (k.equals("bike")) return w.matches("motor|vehicle|two wheeler|scooter|scooty|motorcycle|bike");
        if (k.equals("health")) return w.matches("medical|mediclaim|hospital|family|health");
        if (k.equals("life")) return w.matches("term|life|lic|endowment");
        return false;
    }
}
