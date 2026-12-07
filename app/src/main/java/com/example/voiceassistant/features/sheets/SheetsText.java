package com.example.voiceassistant.features.sheets;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Spoken wording of the sheets feature. Pure Java. */
public final class SheetsText {
    private SheetsText() {}

    /** 19,200,000 ms -> "5 hours 20 minutes"; under a minute -> "less than a minute". */
    public static String duration(long ms, boolean tamil) {
        long mins = Math.round(ms / 60000.0);
        if (mins <= 0) return tamil ? "ஒரு நிமிடத்துக்கும் குறைவு" : "less than a minute";
        long h = mins / 60, m = mins % 60;
        StringBuilder sb = new StringBuilder();
        if (h > 0) sb.append(h).append(tamil ? " மணி" : h == 1 ? " hour" : " hours");
        if (m > 0) sb.append(sb.length() > 0 ? " " : "").append(m).append(tamil ? " நிமிடம்" : m == 1 ? " minute" : " minutes");
        return sb.toString();
    }

    /**
     * "You used Instagram for about 5 hours 20 minutes this week." When the stored history starts after the period began, says so.
     * {@code earliest} may be null.
     */
    public static String appAnswer(String appLabel, long ms, SheetPeriod period, LocalDate periodStart, LocalDate earliest, boolean tamil) {
        String when = period.spoken();
        String base;
        if (ms <= 0) {
            base = tamil ? when + " " + appLabel + " பயன்படுத்தியதாகப் பதிவு இல்லை." : "I have no use of " + appLabel + " recorded " + when + ".";
        } else {
            base = tamil ? when + " " + appLabel + " ஐ சுமார் " + duration(ms, true) + " பயன்படுத்தினீர்கள்."
                    : "You used " + appLabel + " for about " + duration(ms, false) + " " + when + ".";
        }
        if (earliest != null && earliest.isAfter(periodStart)) {
            String d = earliest.format(DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH));
            base += tamil ? " என்னிடம் " + d + " முதல் மட்டுமே தரவு உள்ளது." : " I only have data from " + d + " onwards.";
        }
        return base;
    }

    public static String unknownApp(String spoken, boolean tamil) {
        return tamil ? "\"" + spoken + "\" என்ற செயலியை என் பதிவில் காணவில்லை." : "I couldn't find an app called " + spoken + " in your usage.";
    }

    public static String noUsageAccess(boolean tamil) {
        return tamil ? "பயன்பாட்டு அணுகல் அனுமதி தேவை. அந்த அமைப்புப் பக்கத்தைத் திறக்கிறேன்; Jarvis ஐ இயக்குங்கள்."
                : "I need Usage access to count app hours. I'm opening that settings page; switch Jarvis on there.";
    }

    public static String locked(boolean tamil) {
        return tamil ? "முதலில் போனை அன்லாக் செய்யுங்கள்; பூட்டுத் திரையில் பணம், செயலி விவரங்களைக் காட்டவோ சொல்லவோ மாட்டேன்."
                : "Please unlock your phone first. I don't show or read money or app details on the lock screen.";
    }
}
