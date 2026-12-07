package com.example.voiceassistant.features.money;

import java.util.Locale;

/** Formats rupee amounts the Indian way ("1,25,000"), which TTS reads as lakhs. Pure Java. */
public final class Rupees {
    private Rupees() {}

    /** 125000 -> "1,25,000"; 99.5 -> "99.50". */
    public static String format(double amount) {
        long paise = Math.round(Math.abs(amount) * 100);
        long whole = paise / 100;
        int fraction = (int) (paise % 100);
        String digits = Long.toString(whole);
        StringBuilder sb = new StringBuilder();
        int len = digits.length();
        if (len <= 3) {
            sb.append(digits);
        } else {
            String head = digits.substring(0, len - 3);
            // Groups of two before the last three digits.
            int first = head.length() % 2;
            if (first > 0) sb.append(head, 0, first);
            for (int i = first; i < head.length(); i += 2) {
                if (sb.length() > 0) sb.append(',');
                sb.append(head, i, i + 2);
            }
            sb.append(',').append(digits.substring(len - 3));
        }
        if (fraction != 0) sb.append(String.format(Locale.ROOT, ".%02d", fraction));
        return (amount < 0 ? "-" : "") + sb;
    }

    /** "1,250 rupees" / "1,250 ரூபாய்". */
    public static String speak(double amount, boolean tamil) {
        String n = format(amount);
        if (tamil) return n + " ரூபாய்";
        return n + (Math.abs(amount) == 1 ? " rupee" : " rupees");
    }
}
