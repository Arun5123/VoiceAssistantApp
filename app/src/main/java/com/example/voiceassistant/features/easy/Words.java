package com.example.voiceassistant.features.easy;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;

/**
 * Numbers, money, clock and date said the everyday way (pure Java): "half past four in the afternoon",
 * "one lakh fifty thousand rupees", Tamil "மாலை நாலரை மணி".
 */
public final class Words {
    private Words() {}

    private static final String[] ONES = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
            "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen"};
    private static final String[] TENS = {"", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"};

    /** English number words, Indian grouping (lakh, crore): 150000 -> "one lakh fifty thousand". */
    public static String number(long n) {
        if (n < 0) return "minus " + number(-n);
        if (n < 20) return ONES[(int) n];
        if (n < 100) return TENS[(int) n / 10] + (n % 10 == 0 ? "" : " " + ONES[(int) n % 10]);
        if (n < 1000) return ONES[(int) n / 100] + " hundred" + (n % 100 == 0 ? "" : " " + number(n % 100));
        if (n < 100_000) return number(n / 1000) + " thousand" + (n % 1000 == 0 ? "" : " " + number(n % 1000));
        if (n < 10_000_000) return number(n / 100_000) + " lakh" + (n % 100_000 == 0 ? "" : " " + number(n % 100_000));
        return number(n / 10_000_000) + " crore" + (n % 10_000_000 == 0 ? "" : " " + number(n % 10_000_000));
    }

    /** "1 rupee", "450 rupees" in words (English) or "450 ரூபாய்" with lakh/thousand units (Tamil). */
    public static String rupees(double amount, boolean tamil) {
        long whole = (long) Math.floor(amount + 1e-9);
        long paise = Math.round((amount - whole) * 100);
        if (paise == 100) {
            whole++;
            paise = 0;
        }
        if (tamil) {
            if (whole == 0 && paise > 0) return paise + " பைசா";
            return tamilAmount(whole) + " ரூபாய்" + (paise > 0 ? " " + paise + " பைசா" : "");
        }
        String s = whole == 0 && paise > 0 ? "" : number(whole) + (whole == 1 ? " rupee" : " rupees");
        if (paise > 0) s = (s.isEmpty() ? "" : s + " and ") + number(paise) + " paise";
        return s;
    }

    static String tamilAmount(long n) {
        if (n < 1000) return String.valueOf(n);
        StringBuilder b = new StringBuilder();
        long crore = n / 10_000_000, lakh = n % 10_000_000 / 100_000, th = n % 100_000 / 1000, rest = n % 1000;
        if (crore > 0) b.append(crore == 1 ? "ஒரு" : String.valueOf(crore)).append(" கோடி ");
        if (lakh > 0) b.append(lakh == 1 ? "ஒரு" : String.valueOf(lakh)).append(" லட்சம் ");
        if (th > 0) b.append(th == 1 ? "" : th + " ").append("ஆயிரம் ");
        if (rest > 0) b.append(rest);
        return b.toString().trim();
    }

    // ------------------------------------------------------------------ clock

    private static final String[] TA_STEM = {"பன்னிரண்டு", "ஒண்ணு", "ரெண்டு", "மூணு", "நாலு", "அஞ்சு", "ஆறு", "ஏழு", "எட்டு", "ஒன்பது", "பத்து", "பதினொண்ணு", "பன்னிரண்டு"};
    private static final String[] TA_HALF = {"பன்னிரண்டரை", "ஒண்ணரை", "ரெண்டரை", "மூணரை", "நாலரை", "அஞ்சரை", "ஆறரை", "ஏழரை", "எட்டரை", "ஒன்பதரை", "பத்தரை", "பதினொன்றரை", "பன்னிரண்டரை"};
    private static final String[] TA_QPAST = {"பன்னிரண்டேகால்", "ஒண்ணேகால்", "ரெண்டேகால்", "மூணேகால்", "நாலேகால்", "அஞ்சேகால்", "ஆறேகால்", "ஏழேகால்", "எட்டேகால்", "ஒன்பதேகால்", "பத்தேகால்", "பதினொன்றேகால்", "பன்னிரண்டேகால்"};
    private static final String[] TA_QTO = {"பன்னிரண்டே முக்கால்", "ஒண்ணே முக்கால்", "ரெண்டே முக்கால்", "மூணே முக்கால்", "நாலே முக்கால்", "அஞ்சே முக்கால்", "ஆறே முக்கால்", "ஏழே முக்கால்", "எட்டே முக்கால்", "ஒன்பதே முக்கால்", "பத்தே முக்கால்", "பதினொன்றே முக்கால்", "பன்னிரண்டே முக்கால்"};

    /** Part of the day for an hour 0-23: "in the morning" / "காலை". */
    public static String period(int h24, boolean tamil) {
        int p = h24 >= 5 && h24 < 12 ? 0 : h24 >= 12 && h24 < 16 ? 1 : h24 >= 16 && h24 < 19 ? 2 : 3;
        if (tamil) return new String[]{"காலை", "மதியம்", "மாலை", "இரவு"}[p];
        return new String[]{"in the morning", "in the afternoon", "in the evening", "at night"}[p];
    }

    /** "half past four in the afternoon" / "மாலை நாலரை மணி". */
    public static String clock(int h24, int m, boolean tamil) {
        h24 = ((h24 % 24) + 24) % 24;
        m = Math.max(0, Math.min(59, m));
        int h12 = h24 % 12 == 0 ? 12 : h24 % 12;
        int next12 = h12 % 12 + 1;
        if (h24 == 12 && m == 0 && !tamil) return "twelve noon";
        if (h24 == 0 && m == 0 && !tamil) return "twelve midnight";
        if (tamil) {
            int idx = h12 % 12; // 12 -> 0
            String period = h24 == 12 && m < 30 ? "மதியம்" : period(h24, true);
            if (h24 == 0 && m == 0) return "நள்ளிரவு பன்னிரண்டு மணி";
            String body;
            if (m == 0) body = TA_STEM[idx] + " மணி";
            else if (m == 30) body = TA_HALF[idx] + " மணி";
            else if (m == 15) body = TA_QPAST[idx] + " மணி";
            else if (m == 45) body = TA_QTO[idx] + " மணி";
            else if (m < 30) body = TA_STEM[idx] + " மணி " + m + " நிமிஷம்";
            else body = TA_STEM[next12 % 12] + " மணிக்கு " + (60 - m) + " நிமிஷம் இருக்கு";
            return period + " " + body;
        }
        String body;
        if (m == 0) body = number(h12) + " o'clock";
        else if (m == 30) body = "half past " + number(h12);
        else if (m == 15) body = "quarter past " + number(h12);
        else if (m == 45) body = "quarter to " + number(next12);
        else if (m == 10 || m == 20 || m == 5 || m == 25) body = number(m) + " past " + number(h12);
        else if (m == 35 || m == 40 || m == 50 || m == 55) body = number(60 - m) + " to " + number(next12);
        else body = number(h12) + " " + (m < 10 ? "oh " : "") + number(m);
        return body + " " + period(h24, false);
    }

    // ------------------------------------------------------------------ date

    private static final String[] TA_DAY = {"திங்கட்கிழமை", "செவ்வாய்க்கிழமை", "புதன்கிழமை", "வியாழக்கிழமை", "வெள்ளிக்கிழமை", "சனிக்கிழமை", "ஞாயிற்றுக்கிழமை"};
    private static final String[] TA_MONTH = {"ஜனவரி", "பிப்ரவரி", "மார்ச்", "ஏப்ரல்", "மே", "ஜூன்", "ஜூலை", "ஆகஸ்ட்", "செப்டம்பர்", "அக்டோபர்", "நவம்பர்", "டிசம்பர்"};

    public static String ordinal(int d) {
        String[] special = {"", "first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth", "tenth", "eleventh",
                "twelfth", "thirteenth", "fourteenth", "fifteenth", "sixteenth", "seventeenth", "eighteenth", "nineteenth", "twentieth"};
        if (d <= 20) return special[d];
        if (d == 30) return "thirtieth";
        if (d < 30) return "twenty " + special[d - 20];
        return "thirty " + special[d - 30];
    }

    public static String dayName(DayOfWeek d, boolean tamil) {
        if (tamil) return TA_DAY[d.getValue() - 1];
        String s = d.name().toLowerCase();
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    public static String monthName(Month m, boolean tamil) {
        if (tamil) return TA_MONTH[m.getValue() - 1];
        String s = m.name().toLowerCase();
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** "Today is Saturday, the fourteenth of November." / "இன்று சனிக்கிழமை, நவம்பர் 14." */
    public static String today(LocalDate d, boolean tamil) {
        if (tamil) return "இன்று " + dayName(d.getDayOfWeek(), true) + ", " + monthName(d.getMonth(), true) + " " + d.getDayOfMonth() + ".";
        return "Today is " + dayName(d.getDayOfWeek(), false) + ", the " + ordinal(d.getDayOfMonth()) + " of "
                + monthName(d.getMonth(), false) + ".";
    }
}
