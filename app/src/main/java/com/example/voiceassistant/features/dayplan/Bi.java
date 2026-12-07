package com.example.voiceassistant.features.dayplan;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** An English and a Tamil sentence (pure Java), plus rupee formatting in the Indian way. */
public final class Bi {
    public final String en, ta;

    public Bi(String en, String ta) {
        this.en = en;
        this.ta = ta;
    }

    public String get(boolean tamil) {
        return tamil ? ta : en;
    }

    /** 118000 -> "1,18,000", 62.5 -> "62.50", 62 -> "62". */
    public static String num(double v) {
        boolean whole = Math.abs(v - Math.rint(v)) < 0.005;
        long whole0 = Math.round(Math.abs(v));
        String sign = v < 0 ? "-" : "";
        if (whole) return sign + group(whole0);
        long paise = Math.round(Math.abs(v) * 100);
        String frac = new DecimalFormat("00", DecimalFormatSymbols.getInstance(Locale.ROOT)).format(paise % 100);
        return sign + group(paise / 100) + "." + frac;
    }

    private static String group(long n) {
        String s = Long.toString(n);
        if (s.length() <= 3) return s;
        String last3 = s.substring(s.length() - 3);
        String rest = s.substring(0, s.length() - 3);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < rest.length(); i++) {
            if (i > 0 && (rest.length() - i) % 2 == 0) sb.append(',');
            sb.append(rest.charAt(i));
        }
        return sb + "," + last3;
    }

    public static String rupees(double v, boolean tamil) {
        return num(v) + (tamil ? " ரூபாய்" : " rupees");
    }
}
