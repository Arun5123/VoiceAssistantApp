package com.example.voiceassistant.features.health;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Body-mass index with the Asian-Indian cut-offs (Indian consensus guidelines): under 18.5
 * underweight, 18.5-22.9 normal, 23-24.9 overweight, 25 and above obese.
 */
final class Bmi {
    private Bmi() {}

    enum Category { UNDERWEIGHT, NORMAL, OVERWEIGHT, OBESE }

    static final double NORMAL_LOW = 18.5;
    static final double NORMAL_HIGH = 22.9;

    /** Weight and height pulled from a sentence; NaN when not said. */
    static final class Input {
        final double weightKg;
        final double heightCm;

        Input(double weightKg, double heightCm) {
            this.weightKg = weightKg;
            this.heightCm = heightCm;
        }

        boolean hasWeight() {
            return !Double.isNaN(weightKg);
        }

        boolean hasHeight() {
            return !Double.isNaN(heightCm);
        }
    }

    private static final Pattern KG = Pattern.compile(
            "(\\d{2,3}(?:\\.\\d+)?)\\s*(?:kg|kgs|kilo|kilos|kilogram|kilograms|kilogramme|kilogrammes)\\b");
    private static final Pattern LB = Pattern.compile("(\\d{2,3}(?:\\.\\d+)?)\\s*(?:lb|lbs|pound|pounds)\\b");
    private static final Pattern WEIGH = Pattern.compile("\\b(?:weigh|weight is|weight)\\s+(?:is\\s+)?(?:about\\s+)?(\\d{2,3}(?:\\.\\d+)?)\\b(?!\\s*(?:cm|m\\b|feet|foot|ft|inch))");
    private static final Pattern CM = Pattern.compile(
            "(\\d{2,3}(?:\\.\\d+)?)\\s*(?:cm|cms|centimeter|centimeters|centimetre|centimetres)\\b");
    private static final Pattern METRES = Pattern.compile(
            "\\b([12](?:\\.\\d{1,2})?)\\s*(?:m|meter|meters|metre|metres|mtr|mtrs)\\b");
    // 5 feet 9 inches, 5 foot 9, 5 ft 9 in, 5'9
    private static final Pattern FEET = Pattern.compile(
            "\\b([3-7])\\s*(?:feet|foot|ft|')\\s*(?:(?:and\\s+)?(\\d{1,2}(?:\\.\\d+)?)\\s*(?:inches|inch|in\\b)?)?");
    // "5.9 feet": in India this usually means 5 feet 9 inches
    private static final Pattern FEET_DOT = Pattern.compile("\\b([3-7])\\.(\\d{1,2})\\s*(?:feet|foot|ft)\\b");
    private static final Pattern INCHES = Pattern.compile("\\b(\\d{2})\\s*(?:inches|inch)\\b");
    private static final Pattern HEIGHT_BARE = Pattern.compile(
            "\\b(?:height|tall)\\b\\D{0,12}?(\\d{1,3}(?:\\.\\d{1,2})?)\\b(?!\\s*(?:kg|kgs|kilo|lb|pound))|\\b(\\d{1,3}(?:\\.\\d{1,2})?)\\s+tall\\b");

    static Input parse(String command) {
        String t = NumberWords.toDigits(command == null ? "" : command.toLowerCase(Locale.ROOT))
                .replaceAll("\\bpoint\\s+(\\d)", ".$1").replaceAll("(\\d)\\s+\\.(\\d)", "$1.$2");
        return new Input(weight(t), height(t));
    }

    private static double weight(String t) {
        Matcher m = KG.matcher(t);
        if (m.find()) return range(Double.parseDouble(m.group(1)), 20, 300);
        m = LB.matcher(t);
        if (m.find()) return range(Double.parseDouble(m.group(1)) * 0.45359237, 20, 300);
        m = WEIGH.matcher(t);
        if (m.find()) return range(Double.parseDouble(m.group(1)), 20, 300);
        return Double.NaN;
    }

    private static double height(String t) {
        Matcher m = CM.matcher(t);
        if (m.find()) return range(Double.parseDouble(m.group(1)), 100, 250);
        m = METRES.matcher(t);
        if (m.find()) return range(Double.parseDouble(m.group(1)) * 100, 100, 250);
        m = FEET_DOT.matcher(t);
        if (m.find()) {
            int inches = Integer.parseInt(m.group(2));
            if (m.group(2).length() == 1 || inches < 12) return feetInches(Integer.parseInt(m.group(1)), inches);
        }
        m = FEET.matcher(t);
        if (m.find()) {
            double inches = m.group(2) == null ? 0 : Double.parseDouble(m.group(2));
            if (inches < 12) return feetInches(Integer.parseInt(m.group(1)), inches);
        }
        m = INCHES.matcher(t);
        if (m.find()) return range(Integer.parseInt(m.group(1)) * 2.54, 100, 250);
        m = HEIGHT_BARE.matcher(t);
        if (m.find()) {
            String s = m.group(1) != null ? m.group(1) : m.group(2);
            double v = Double.parseDouble(s);
            if (v >= 100) return range(v, 100, 250);           // centimetres
            if (v >= 1.0 && v <= 2.5 && s.contains(".") && v < 3) return v * 100; // metres
            if (v >= 3 && v < 8) {                              // feet, "5.9" = 5'9"
                int feet = (int) v;
                String frac = s.contains(".") ? s.substring(s.indexOf('.') + 1) : "0";
                int inches = Integer.parseInt(frac);
                if (inches < 12) return feetInches(feet, inches);
            }
        }
        return Double.NaN;
    }

    private static double feetInches(int feet, double inches) {
        return range((feet * 12 + inches) * 2.54, 100, 250);
    }

    private static double range(double v, double lo, double hi) {
        return v >= lo && v <= hi ? v : Double.NaN;
    }

    static double value(double weightKg, double heightCm) {
        double m = heightCm / 100.0;
        return weightKg / (m * m);
    }

    /** Rounded to one decimal, the way it is spoken and categorised. */
    static double rounded(double bmi) {
        return Math.round(bmi * 10) / 10.0;
    }

    static Category category(double bmi) {
        double r = rounded(bmi);
        if (r < NORMAL_LOW) return Category.UNDERWEIGHT;
        if (r <= NORMAL_HIGH) return Category.NORMAL;
        if (r < 25.0) return Category.OVERWEIGHT;
        return Category.OBESE;
    }

    /** {low, high} healthy weight in kg for this height (BMI 18.5-22.9). */
    static long[] healthyRangeKg(double heightCm) {
        double m = heightCm / 100.0;
        return new long[]{Math.round(NORMAL_LOW * m * m), Math.round(NORMAL_HIGH * m * m)};
    }

    static String reply(double weightKg, double heightCm, boolean tamil) {
        double bmi = value(weightKg, heightCm);
        String v = String.format(Locale.ROOT, "%.1f", rounded(bmi));
        Category c = category(bmi);
        long[] range = healthyRangeKg(heightCm);
        if (tamil) {
            String cat;
            switch (c) {
                case UNDERWEIGHT: cat = "இது எடை குறைவு."; break;
                case NORMAL: cat = "இது இந்தியர்களுக்கான சரியான அளவு (18.5 முதல் 22.9)."; break;
                case OVERWEIGHT: cat = "இந்தியர்களுக்கு இது சற்று அதிக எடை (23 முதல் 24.9)."; break;
                default: cat = "இந்தியர்களுக்கு இது உடல் பருமன் வரம்பு (25 அல்லது அதற்கு மேல்)."; break;
            }
            return "உங்கள் BMI " + v + ". " + cat + " உங்கள் உயரத்துக்கு ஆரோக்கியமான எடை " + range[0]
                    + " முதல் " + range[1] + " கிலோ. இது ஒரு தோராயமான அளவுகோல் மட்டுமே, மருத்துவ ஆலோசனை அல்ல.";
        }
        String cat;
        switch (c) {
            case UNDERWEIGHT: cat = "That's underweight."; break;
            case NORMAL: cat = "That's in the normal range for Indian adults, 18.5 to 22.9."; break;
            case OVERWEIGHT: cat = "For Indian adults that's overweight, the 23 to 24.9 range."; break;
            default: cat = "For Indian adults that's in the obese range, 25 or above."; break;
        }
        return "Your BMI is " + v + ". " + cat + " A healthy weight for your height is " + range[0] + " to "
                + range[1] + " kilos. It's only a rough guide, not medical advice.";
    }
}
