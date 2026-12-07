package com.example.voiceassistant.features.easy;

import java.text.DecimalFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Everyday money sums said in plain words (pure Java): change, daily wage, moneylender interest, counting notes, weight times price. */
public final class Sums {
    private Sums() {}

    private static String fmt(double v) {
        DecimalFormat f = new DecimalFormat("0.##");
        return f.format(v);
    }

    private static Say rs(double v) {
        return new Say(Words.rupees(v, false), Words.rupees(v, true));
    }

    public static Say change(double paid, double price) {
        if (paid < price) {
            return new Say("You gave " + Words.rupees(paid, false) + " but it costs " + Words.rupees(price, false) + ". You still have to give " + Words.rupees(price - paid, false) + ".",
                    "நீங்கள் " + Words.rupees(paid, true) + " கொடுத்தீர்கள், ஆனால் விலை " + Words.rupees(price, true) + ". இன்னும் " + Words.rupees(price - paid, true) + " கொடுக்க வேண்டும்.");
        }
        if (paid == price) return new Say("No change. You gave exactly the right money.", "சில்லறை எதுவும் வராது. சரியான பணத்தைத்தான் கொடுத்திருக்கிறீர்கள்.");
        Say c = rs(paid - price);
        return new Say("You get " + c.en + " back. Count it before you leave.", "உங்களுக்கு " + c.ta + " திரும்ப வர வேண்டும். கிளம்பும் முன் எண்ணிப் பாருங்கள்.");
    }

    public static Say wage(double perDay, double days) {
        double total = perDay * days;
        Say t = rs(total);
        return new Say(fmt(days) + " days at " + Words.rupees(perDay, false) + " a day is " + t.en + ".",
                fmt(days) + " நாள், ஒரு நாளுக்கு " + Words.rupees(perDay, true) + " என்றால் மொத்தம் " + t.ta + ".");
    }

    /**
     * Interest from a money lender, simple interest at {@code monthlyPercent} a month (3 rupees per hundred a
     * month = 3 percent). Says the yearly rate, interest and total to give back.
     */
    public static Say loan(double principal, double monthlyPercent, double months) {
        double yearly = monthlyPercent * 12;
        double interest = principal * monthlyPercent / 100.0 * months;
        double total = principal + interest;
        Say i = rs(interest), t = rs(total), m = rs(principal * monthlyPercent / 100.0);
        String en = fmt(monthlyPercent) + " percent a month is " + fmt(yearly) + " percent a year. On " + Words.rupees(principal, false) + " you pay " + m.en
                + " every month as interest. For " + fmt(months) + (months == 1 ? " month" : " months") + " that is " + i.en + ". In all you give back " + t.en + ".";
        String ta = "மாதம் " + fmt(monthlyPercent) + " சதவீதம் என்றால் வருடத்துக்கு " + fmt(yearly) + " சதவீதம். " + Words.rupees(principal, true) + "க்கு மாதா மாதம் " + m.ta
                + " வட்டி. " + fmt(months) + " மாதத்துக்கு வட்டி " + i.ta + ". மொத்தமாகத் திருப்பிக் கொடுக்க வேண்டியது " + t.ta + ".";
        if (yearly >= 24) {
            en += " That is a high rate. A bank or a self help group charges much less.";
            ta += " இது அதிக வட்டி. வங்கி அல்லது சுய உதவிக் குழுவில் இதைவிடக் குறைவு.";
        }
        return new Say(en, ta);
    }

    private static final Map<String, Integer> DENOM_WORDS = new LinkedHashMap<>();

    static {
        DENOM_WORDS.put("two thousand", 2000);
        DENOM_WORDS.put("five hundred", 500);
        DENOM_WORDS.put("two hundred", 200);
        DENOM_WORDS.put("hundred", 100);
        DENOM_WORDS.put("fifty", 50);
        DENOM_WORDS.put("twenty", 20);
        DENOM_WORDS.put("ten", 10);
    }

    private static final String[] COUNT_WORDS = {"one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve"};

    /** "3 notes of 500, 4 hundreds and 2 fifties": pairs of count and note value from the sentence; empty when none. */
    public static Map<Integer, Integer> notes(String text) {
        Map<Integer, Integer> out = new LinkedHashMap<>();
        String t = text.toLowerCase();
        for (int i = 0; i < COUNT_WORDS.length; i++) t = t.replaceAll("\\b" + COUNT_WORDS[i] + "\\b(?= (?:notes? of |x )?(?:[0-9]|two thousand|five hundred|two hundred|hundred|fifty|twenty|ten))", String.valueOf(i + 1));
        Matcher m = Pattern.compile("\\b([0-9]{1,3})\\s*(?:notes? of|x|times|into|\\*)?\\s*(2000|500|200|100|50|20|10)(?:s|'s)?\\b").matcher(t);
        while (m.find()) out.merge(Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)), Integer::sum);
        for (Map.Entry<String, Integer> e : DENOM_WORDS.entrySet()) {
            Matcher w = Pattern.compile("\\b([0-9]{1,3})\\s*(?:notes? of )?" + e.getKey() + "(?:s|es)?\\b").matcher(t.replace("fifties", "fifty").replace("twenties", "twenty").replace("tens", "ten").replace("hundreds", "hundred"));
            while (w.find()) out.merge(e.getValue(), Integer.parseInt(w.group(1)), Integer::sum);
        }
        return out;
    }

    public static Say countNotes(Map<Integer, Integer> notes) {
        long total = 0;
        int count = 0;
        StringBuilder en = new StringBuilder(), ta = new StringBuilder();
        for (Map.Entry<Integer, Integer> e : notes.entrySet()) {
            total += (long) e.getKey() * e.getValue();
            count += e.getValue();
            if (en.length() > 0) {
                en.append(", ");
                ta.append(", ");
            }
            en.append(e.getValue()).append(" of ").append(e.getKey());
            ta.append(e.getKey()).append(" ரூபாய் நோட்டு ").append(e.getValue());
        }
        return new Say(en + ". That is " + count + " notes, " + Words.rupees(total, false) + " in all.",
                ta + ". மொத்தம் " + count + " நோட்டு, " + Words.rupees(total, true) + ".");
    }

    /** Price for a weight at a price per kilo: grams in, rupees per kilo in. */
    public static Say weight(double grams, double perKilo) {
        double price = grams / 1000.0 * perKilo;
        String gEn = grams >= 1000 ? fmt(grams / 1000) + " kilo" : fmt(grams) + " grams";
        String gTa = grams >= 1000 ? fmt(grams / 1000) + " கிலோ" : fmt(grams) + " கிராம்";
        Say p = rs(Math.round(price * 100) / 100.0);
        return new Say(gEn + " at " + Words.rupees(perKilo, false) + " a kilo comes to " + p.en + ".",
                gTa + ", கிலோ " + Words.rupees(perKilo, true) + " என்றால் " + p.ta + " ஆகும்.");
    }
}
