package com.example.voiceassistant.answers;

import java.util.Locale;

/** Formats values so they read naturally when spoken by TTS. */
public final class SpokenText {
    private SpokenText() {}

    /** Removes pronunciation guides, brackets, links and markup that TTS would read aloud. */
    public static String toSpeakable(String text) {
        String t = text;
        // Nested brackets such as "(/ˈɛvərɪst/; Nepali: ...)" — remove innermost first.
        for (int i = 0; i < 3; i++) t = t.replaceAll("\\([^()]*\\)", "").replaceAll("\\[[^\\[\\]]*\\]", "");
        return t.replaceAll("https?://\\S+", "")
                .replaceAll("[*#_`>|]", "")
                .replaceAll("(?m)^\\s*[-•]\\s+", "")
                .replaceAll("\\s+([,.;:!?])", "$1")
                .replaceAll("\\s+", " ")
                .trim();
    }

    /** 1326093247 -> "1.33 billion" (English) or "132.6 கோடி" (Tamil, Indian numbering). */
    public static String bigNumber(double n, boolean tamil) {
        double abs = Math.abs(n);
        if (tamil) {
            if (abs >= 1e7) return trim(n / 1e7, 1) + " கோடி";
            if (abs >= 1e5) return trim(n / 1e5, 1) + " லட்சம்";
        } else {
            if (abs >= 1e9) return trim(n / 1e9, 2) + " billion";
            if (abs >= 1e6) return trim(n / 1e6, 1) + " million";
        }
        return abs >= 1000 ? String.format(Locale.ROOT, "%,d", Math.round(n)) : trim(n, 2);
    }

    static String trim(double v, int decimals) {
        String s = String.format(Locale.ROOT, "%." + decimals + "f", v);
        return s.contains(".") ? s.replaceAll("0+$", "").replaceAll("\\.$", "") : s;
    }

    private static final String[] MONTHS_EN = {"January", "February", "March", "April", "May", "June", "July",
            "August", "September", "October", "November", "December"};
    private static final String[] MONTHS_TA = {"ஜனவரி", "பிப்ரவரி", "மார்ச்", "ஏப்ரல்", "மே", "ஜூன்", "ஜூலை",
            "ஆகஸ்ட்", "செப்டம்பர்", "அக்டோபர்", "நவம்பர்", "டிசம்பர்"};

    /** Wikidata time "+1972-06-10T00:00:00Z" with precision 11 (day), 10 (month) or 9 (year). */
    public static String wikidataDate(String time, int precision, boolean tamil) {
        String t = time.startsWith("+") || time.startsWith("-") ? time.substring(1) : time;
        String[] parts = t.split("T")[0].split("-");
        if (parts.length < 3) return t;
        String year = String.valueOf(Integer.parseInt(parts[0]));
        if (time.startsWith("-")) year += tamil ? " கி.மு." : " BC";
        int month = Integer.parseInt(parts[1]);
        int day = Integer.parseInt(parts[2]);
        if (precision <= 9 || month == 0) return year;
        String monthName = (tamil ? MONTHS_TA : MONTHS_EN)[month - 1];
        if (precision == 10 || day == 0) return monthName + " " + year;
        return day + " " + monthName + " " + year;
    }

    /** Whole years between a Wikidata date and today's date, or -1. */
    public static int yearsSince(String time, int todayYear, int todayMonth, int todayDay) {
        if (time.startsWith("-")) return -1;
        String[] parts = time.substring(1).split("T")[0].split("-");
        if (parts.length < 3) return -1;
        int y = Integer.parseInt(parts[0]), m = Integer.parseInt(parts[1]), d = Integer.parseInt(parts[2]);
        int age = todayYear - y;
        if (m > 0 && (todayMonth < m || (todayMonth == m && d > 0 && todayDay < d))) age--;
        return age;
    }

    /** Wikidata unit item ids for the units questions actually use. */
    public static String unitName(String unitUri, boolean tamil) {
        String id = unitUri.substring(unitUri.lastIndexOf('/') + 1);
        switch (id) {
            case "Q11573": return tamil ? "மீட்டர்" : "metres";
            case "Q828224": return tamil ? "கிலோமீட்டர்" : "kilometres";
            case "Q174728": return tamil ? "சென்டிமீட்டர்" : "centimetres";
            case "Q3710": return tamil ? "அடி" : "feet";
            case "Q712226": return tamil ? "சதுர கிலோமீட்டர்" : "square kilometres";
            case "Q25343": return tamil ? "சதுர மீட்டர்" : "square metres";
            case "Q11570": return tamil ? "கிலோகிராம்" : "kilograms";
            default: return "";
        }
    }
}
