package com.example.voiceassistant.features.world;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Number and time wording shared by the brief, the screen and the widget. Pure Java. */
public final class WorldFmt {
    private WorldFmt() {}

    static String t(boolean ta, String tamil, String english) {
        return ta ? tamil : english;
    }

    /** 1234567 -> "12,34,567" (Indian grouping, whole rupees). */
    public static String indian(double v) {
        long n = Math.round(Math.abs(v));
        String s = Long.toString(n);
        String out;
        if (s.length() <= 3) {
            out = s;
        } else {
            String head = s.substring(0, s.length() - 3);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < head.length(); i++) {
                if (i > 0 && (head.length() - i) % 2 == 0) sb.append(',');
                sb.append(head.charAt(i));
            }
            out = sb + "," + s.substring(s.length() - 3);
        }
        return (v < 0 ? "-" : "") + out;
    }

    /** 2 decimals, "84.20". */
    public static String two(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    /** One decimal percent without sign, "0.4". */
    public static String pct(double v) {
        return String.format(Locale.ROOT, "%.1f", Math.abs(v));
    }

    /** Up arrow, down arrow or a dash for a change. */
    public static String arrow(double pct) {
        if (Double.isNaN(pct) || Math.abs(pct) < 0.005) return "-";
        return pct > 0 ? "▲" : "▼";
    }

    /** "as of 4:35 pm" in the phone's own style, or "" when unknown. */
    public static String asOf(long millis, boolean tamil) {
        if (millis <= 0) return "";
        String time = new SimpleDateFormat("h:mm a", Locale.ENGLISH).format(new Date(millis));
        return t(tamil, time + " நிலவரப்படி", "as of " + time);
    }
}
