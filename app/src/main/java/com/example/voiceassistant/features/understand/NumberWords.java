package com.example.voiceassistant.features.understand;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Number words into digits, in English ("twenty five thousand", "2 lakh", "one and a half lakh"), Tamil script ("இருபத்தைந்து",
 * "இரண்டு லட்சம்", "ஐயாயிரம்", Tamil digits) and Tanglish ("irupathi anju", "rendu latcham"). Pure, no network. Batch 12, decision 14(2).
 * <p>
 * A lone small English word ("one", "ten") is left alone in English text (it is usually just a word: "one more time"); in Tamil and
 * Tanglish text a lone number word is a number ("ஐந்து மணிக்கு", "anju mani"). Digit-by-digit speech ("four nine nine two") is never
 * joined, so a card or phone number said in words does not become another number here.
 */
public final class NumberWords {
    private NumberWords() {}

    private static final int UNIT = 0, TENS = 1, HUNDRED = 2, SCALE = 3, HALF = 4, WEAK = 5;
    /** word -> {kind, value (HALF: hundredths)}. */
    private static final Map<String, long[]> W = new HashMap<>();
    /** Words that are English; a text with only these is English text. */
    private static final Set<String> ENGLISH = new HashSet<>();
    private static final Pattern DIGITS = Pattern.compile("\\d+(?:\\.\\d+)?");
    private static final Pattern TOKEN = Pattern.compile("[\\p{L}\\p{M}\\d.]+|[^\\p{L}\\p{M}\\d.]+");
    private static final Pattern K_SUFFIX = Pattern.compile("(?i)^(\\d+(?:\\.\\d+)?)k$");

    private static void w(int kind, long value, String... words) {
        for (String s : words) W.put(s, new long[]{kind, value});
    }

    private static void en(int kind, long value, String... words) {
        for (String s : words) {
            W.put(s, new long[]{kind, value});
            ENGLISH.add(s);
        }
    }

    /** A Tamil vowel letter as the sign it takes after a consonant ("" for அ). */
    private static String sign(char vowel) {
        switch (vowel) {
            case 'அ': return "";
            case 'ஆ': return "ா";
            case 'இ': return "ி";
            case 'ஈ': return "ீ";
            case 'உ': return "ு";
            case 'ஊ': return "ூ";
            case 'எ': return "ெ";
            case 'ஏ': return "ே";
            case 'ஐ': return "ை";
            case 'ஒ': return "ொ";
            case 'ஓ': return "ோ";
            default: return null;
        }
    }

    /** "இருபத்" + "ஐந்து" -> "இருபத்தைந்து"; a consonant-initial unit joins as "இருபத்து" + unit. */
    private static String join(String stem, String unit) {
        String sg = sign(unit.charAt(0));
        if (sg == null) return stem + stem.charAt(stem.length() - 2) + "ு" + unit; // இருபத்து + மூன்று
        // இருபத் + த + ை + ந்து: the consonant before the pulli doubles and takes the vowel sign
        return stem + stem.charAt(stem.length() - 2) + sg + unit.substring(1);
    }

    static {
        String[] eng = {"one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen",
                "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen"};
        for (int i = 0; i < eng.length; i++) en(UNIT, i + 1, eng[i]);
        en(UNIT, 0, "zero");
        String[] tens = {"twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"};
        for (int i = 0; i < tens.length; i++) en(TENS, (i + 2) * 10L, tens[i]);
        en(TENS, 40, "fourty");
        en(HUNDRED, 100, "hundred");
        en(SCALE, 1000, "thousand");
        en(SCALE, 100000, "lakh", "lakhs", "lac", "lacs");
        en(SCALE, 10000000, "crore", "crores");
        en(HALF, 50, "half");

        String[] ta = {"ஒன்று", "இரண்டு", "மூன்று", "நான்கு", "ஐந்து", "ஆறு", "ஏழு", "எட்டு", "ஒன்பது", "பத்து", "பதினொன்று", "பன்னிரண்டு",
                "பதிமூன்று", "பதினான்கு", "பதினைந்து", "பதினாறு", "பதினேழு", "பதினெட்டு", "பத்தொன்பது"};
        for (int i = 0; i < ta.length; i++) w(UNIT, i + 1, ta[i]);
        w(UNIT, 1, "ஒன்னு", "ஒண்ணு");
        w(WEAK, 1, "ஒரு");
        w(UNIT, 2, "ரெண்டு", "இரெண்டு");
        w(UNIT, 3, "மூணு");
        w(UNIT, 4, "நாலு");
        w(UNIT, 5, "அஞ்சு");
        w(UNIT, 9, "ஒம்பது");
        w(UNIT, 13, "பதிமூணு");
        w(UNIT, 15, "பதினஞ்சு");
        w(UNIT, 0, "பூஜ்யம்", "சைபர்");
        // tens, with their joined forms: stem ends in a pulli-consonant ("இருபத்")
        String[][] stems = {{"இருபது", "இருபத்", "20"}, {"முப்பது", "முப்பத்", "30"}, {"நாற்பது", "நாற்பத்", "40"}, {"ஐம்பது", "ஐம்பத்", "50"},
                {"அறுபது", "அறுபத்", "60"}, {"எழுபது", "எழுபத்", "70"}, {"எண்பது", "எண்பத்", "80"}, {"தொண்ணூறு", "தொண்ணூற்", "90"}};
        String[] units = {"ஒன்று", "இரண்டு", "மூன்று", "நான்கு", "ஐந்து", "ஆறு", "ஏழு", "எட்டு", "ஒன்பது"};
        String[] colloquial = {"ஒண்ணு", "ரெண்டு", "மூணு", "நாலு", "அஞ்சு", "ஆறு", "ஏழு", "எட்டு", "ஒம்பது"};
        for (String[] s : stems) {
            long t = Long.parseLong(s[2]);
            w(TENS, t, s[0]);
            for (int i = 0; i < 9; i++) {
                w(UNIT, t + i + 1, join(s[1], units[i]));
                w(UNIT, t + i + 1, join(s[1], colloquial[i]));
            }
        }
        w(TENS, 40, "நாப்பது");
        w(TENS, 50, "அம்பது");
        w(HUNDRED, 100, "நூறு");
        w(HUNDRED, 200, "இருநூறு");
        w(HUNDRED, 300, "முந்நூறு");
        w(HUNDRED, 400, "நானூறு");
        w(HUNDRED, 500, "ஐநூறு");
        w(HUNDRED, 600, "அறுநூறு");
        w(HUNDRED, 700, "எழுநூறு");
        w(HUNDRED, 800, "எண்ணூறு");
        w(HUNDRED, 900, "தொள்ளாயிரம்");
        w(SCALE, 1000, "ஆயிரம்");
        w(SCALE, 100000, "லட்சம்", "லக்ஷம்", "லட்சத்து");
        w(SCALE, 10000000, "கோடி");
        // thousands in one word: இரண்டாயிரம், மூவாயிரம், ஐயாயிரம் ... (value of the whole word, a SCALE with its own count)
        String[][] th = {{"இரண்டாயிரம்", "2"}, {"மூவாயிரம்", "3"}, {"நாலாயிரம்", "4"}, {"நான்காயிரம்", "4"}, {"ஐயாயிரம்", "5"},
                {"ஆறாயிரம்", "6"}, {"ஏழாயிரம்", "7"}, {"எட்டாயிரம்", "8"}, {"ஒன்பதாயிரம்", "9"}, {"பத்தாயிரம்", "10"}};
        for (String[] p : th) w(SCALE, Long.parseLong(p[1]) * 1000, p[0]);
        w(HALF, 150, "ஒன்றரை");
        w(HALF, 250, "இரண்டரை");

        String[][] tl = {{"onnu", "ondru", "onru"}, {"rendu", "irandu", "rendu"}, {"moonu", "moondru", "munu"}, {"naalu", "naangu", "nalu"},
                {"anju", "ainthu", "ainju"}, {"aaru", "aaru", "aaru"}, {"ezhu", "elu", "yezhu"}, {"ettu", "ettu", "ettu"},
                {"onbadhu", "onbathu", "ombathu"}, {"pathu", "patthu", "pattu"}};
        for (int i = 0; i < tl.length; i++) for (String s : tl[i]) w(UNIT, i + 1, s);
        w(WEAK, 1, "oru");
        w(TENS, 20, "irupadhu", "irupathu", "irubathu", "irupathi", "irubathi");
        w(TENS, 30, "muppadhu", "muppathu", "muppathi");
        w(TENS, 40, "naarpadhu", "naarpathu", "nalupathu", "naapathu");
        w(TENS, 50, "aimbadhu", "aimbathu", "ambathu", "aimbathi");
        w(TENS, 60, "arubadhu", "arubathu", "arupathu");
        w(TENS, 70, "ezhubadhu", "ezhubathu", "ezhupathu");
        w(TENS, 80, "enbadhu", "enbathu", "embathu");
        w(TENS, 90, "thonnooru", "thonnuru");
        w(HUNDRED, 100, "nooru", "nuru");
        w(HUNDRED, 200, "irunooru");
        w(HUNDRED, 500, "ainooru", "ainuru");
        w(SCALE, 1000, "aayiram", "ayiram");
        w(SCALE, 5000, "ainjayiram");
        w(SCALE, 100000, "latcham", "laksham", "latchm");
        w(SCALE, 10000000, "kodi");
    }

    private static String asciiDigits(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            b.append(c >= '௦' && c <= '௯' ? (char) ('0' + c - '௦') : c);
        }
        return b.toString();
    }

    private static boolean hasTamilScript(String t) {
        for (int i = 0; i < t.length(); i++) if (t.charAt(i) >= '஀' && t.charAt(i) <= '௿') return true;
        return false;
    }

    /** True when the text is Tamil or Tanglish for this purpose: Tamil script, or a number word that is not English. */
    private static boolean tamilish(String text) {
        if (hasTamilScript(text)) return true;
        for (String t : text.toLowerCase(Locale.ROOT).split("[^a-z]+")) if (W.containsKey(t) && !ENGLISH.contains(t)) return true;
        return false;
    }

    private static long[] word(String t) {
        return W.get(t.toLowerCase(Locale.ROOT));
    }

    private static boolean isNum(String t) {
        return !t.isEmpty() && (DIGITS.matcher(t).matches() || word(t) != null);
    }

    private static boolean filler(String t) {
        String u = t.toLowerCase(Locale.ROOT);
        return u.equals("and") || u.equals("a");
    }

    private static String fmt(double v) {
        return v == Math.rint(v) ? Long.toString((long) v) : Double.toString(v);
    }

    /** The text with number words as digits; unchanged text comes back as an equal string. */
    public static String normalise(String text) {
        if (text == null) return "";
        if (text.isEmpty()) return text;
        String s = asciiDigits(text);
        boolean ta = tamilish(s);
        List<String> toks = new ArrayList<>();
        Matcher m = TOKEN.matcher(s);
        while (m.find()) toks.add(m.group());
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < toks.size()) {
            String t = toks.get(i);
            Matcher k = K_SUFFIX.matcher(t);
            if (k.matches()) {
                out.append(fmt(Double.parseDouble(k.group(1)) * 1000));
                i++;
                continue;
            }
            if (!isNum(t)) {
                out.append(t);
                i++;
                continue;
            }
            // a run: number tokens joined by single spaces and "and"/"a"
            List<String> run = new ArrayList<>();
            run.add(t);
            int end = i;
            int j = i + 1;
            while (j < toks.size()) {
                String sp = toks.get(j);
                if (!sp.equals(" ") || j + 1 >= toks.size()) break;
                String nx = toks.get(j + 1);
                if (isNum(nx)) {
                    run.add(nx);
                    end = j + 1;
                    j += 2;
                    continue;
                }
                // "and a half", "and ten": fillers, each followed by a space, then a number
                int q2 = j + 1;
                while (q2 + 1 < toks.size() && filler(toks.get(q2)) && toks.get(q2 + 1).equals(" ")) q2 += 2;
                if (q2 > j + 1 && q2 < toks.size() && isNum(toks.get(q2))) {
                    run.add(toks.get(q2));
                    end = q2;
                    j = q2 + 1;
                    continue;
                }
                break;
            }
            String conv = convert(run, ta);
            if (conv == null) {
                for (int q = i; q <= end; q++) out.append(toks.get(q));
            } else {
                // "a hundred rupees" -> "100 rupees": drop a spoken "a" right before a bare hundred / thousand / lakh
                String so = out.toString();
                long[] first = word(run.get(0));
                if (first != null && (first[0] == HUNDRED || first[0] == SCALE) && so.toLowerCase(Locale.ROOT).matches("(?s).*(?:^|\\s)a ")) {
                    out.setLength(so.length() - 2);
                }
                out.append(conv);
            }
            i = end + 1;
        }
        return out.toString().replaceAll("\\s+", " ").trim();
    }

    /** The run as digits, or null to leave it as spoken. */
    private static String convert(List<String> run, boolean ta) {
        boolean anyDigits = false, bigWord = false, weak = false, scaleWord = false, allSingle = true;
        for (String t : run) {
            long[] w = word(t);
            if (DIGITS.matcher(t).matches()) {
                anyDigits = true;
                allSingle = false;
                continue;
            }
            if (w[0] == WEAK) weak = true;
            if (w[0] == HUNDRED || w[0] == SCALE) scaleWord = true;
            if (w[0] == TENS || w[0] == HUNDRED || w[0] == SCALE || w[0] == HALF) bigWord = true;
            if (w[0] != UNIT || w[1] > 9) allSingle = false;
        }
        if (!scaleWord && weak) return null;
        // digits alone are already numbers; digits plus a scale word ("2 lakh") are converted
        if (anyDigits && !scaleWord && run.size() == 1) return null;
        if (!anyDigits && run.size() == 1 && !ta && !bigWord) return null;
        if (!anyDigits && run.size() > 1 && allSingle) return null;
        double total = 0, current = 0;
        boolean joined = false;
        StringBuilder rest = new StringBuilder();
        for (int i = 0; i < run.size(); i++) {
            String t = run.get(i);
            long[] w = word(t);
            if (DIGITS.matcher(t).matches()) {
                long[] nx = i + 1 < run.size() ? word(run.get(i + 1)) : null;
                if (nx != null && (nx[0] == HUNDRED || nx[0] == SCALE)) {
                    current += Double.parseDouble(t);
                    joined = true;
                } else {
                    rest.append(rest.length() > 0 ? " " : "").append(t);
                }
                continue;
            }
            joined = true;
            switch ((int) w[0]) {
                case UNIT: case TENS: case WEAK:
                    current += w[1];
                    break;
                case HALF:
                    current += w[1] / 100.0;
                    break;
                case HUNDRED:
                    if (w[1] == 100) current = (current == 0 ? 1 : current) * 100;
                    else current += w[1];
                    break;
                default: // SCALE
                    if (w[1] % 1000 == 0 && w[1] != 1000 && w[1] < 100000) {
                        total += (current == 0 ? 1 : current) * 0 + w[1]; // இரண்டாயிரம் is the whole word
                    } else {
                        total += (current == 0 ? 1 : current) * w[1];
                    }
                    current = 0;
            }
        }
        if (!joined) return null;
        String v = fmt(total + current);
        return rest.length() > 0 ? v + " " + rest : v;
    }
}
