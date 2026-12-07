package com.example.voiceassistant.features.dayplan;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The shop-counter calculator: GST added or removed, "30 percent off 1200", tip. Every phrase needs "gst", "discount",
 * "percent off" or "tip" plus an amount, so plain arithmetic ("18 percent of 2500") stays with the calculator.
 */
public final class BillMath {
    private BillMath() {}

    public enum Type { ADD_GST, REMOVE_GST, DISCOUNT, TIP }

    public static final class Ask {
        public final Type type;
        public final double amount, percent;
        public final boolean percentGiven;

        Ask(Type type, double amount, double percent, boolean percentGiven) {
            this.type = type;
            this.amount = amount;
            this.percent = percent;
            this.percentGiven = percentGiven;
        }
    }

    private static final String NUM = "(\\d+(?:\\.\\d+)?)(?: (thousand|lakh|k|hundred))?";
    private static final String PCT = "(\\d+(?:\\.\\d+)?)(?: ?%| percent| per cent)";
    private static final String RS = "(?:rs\\.? |rupees |₹)?";

    private static final Pattern GST_REMOVE = Pattern.compile(
            "(?:remove|take out|take off|minus|without|excluding|before|less) (?:" + PCT + " )?gst(?: of| at)?(?: " + PCT + ")?(?: from| on| for| of)? " + RS + NUM
                    + "|" + RS + NUM + "(?: rupees)? (?:includes|including|with|has|inclusive of) (?:" + PCT + " )?gst"
                    + "(?:.*(?:without|before|excluding|actual|base|original) (?:price|amount|cost|gst))?"
                    + "|(?:price|amount|cost) (?:without|before|excluding) (?:" + PCT + " )?gst(?: (?:of|for|on) )?" + RS + NUM);
    private static final Pattern GST_ADD = Pattern.compile(
            "(?:add|plus|with|including|include|put|apply) (?:" + PCT + " )?gst(?: of| at)?(?: " + PCT + ")?(?: to| on| for| of)? " + RS + NUM
                    + "|" + RS + NUM + "(?: rupees)? (?:plus|\\+|and|with) (?:" + PCT + " )?gst"
                    + "|(?:what(?:'s| is) )?(?:the )?gst (?:on|for|of) " + RS + NUM + "(?: (?:at|of) " + PCT + ")?"
                    + "|(?:price|total|amount|cost) (?:with|after|including) gst(?: of| for| on)? " + RS + NUM);
    private static final Pattern DISC1 = Pattern.compile(PCT + " (?:off|discount)(?: on| for| of| from)? " + RS + NUM);
    private static final Pattern DISC2 = Pattern.compile(RS + NUM + "(?: rupees)? (?:with|after|at|less|minus|and) (?:a |an )?" + PCT + " (?:off|discount)");
    private static final Pattern DISC3 = Pattern.compile("(?:price|cost|amount|total) after (?:a |an )?" + PCT + " discount(?: on| for| of)? " + RS + NUM);
    private static final Pattern DISC4 = Pattern.compile("(?:discount|off) of " + PCT + " (?:on|for|of|from) " + RS + NUM);
    private static final Pattern TIP1 = Pattern.compile("tip (?:on|for|of) " + RS + NUM + "(?: (?:at|of) " + PCT + ")?");
    private static final Pattern TIP2 = Pattern.compile("(?:" + PCT + " tip (?:on|for|of) " + RS + NUM + ")");
    private static final Pattern TIP3 = Pattern.compile("(?:what )?(?:should|shall|do) i tip(?: on| for)? " + RS + NUM + "(?: (?:at|of) " + PCT + ")?");
    private static final Pattern TIP4 = Pattern.compile("(?:bill|total) (?:of |is )?" + RS + NUM + " (?:with|plus|and|at) (?:a )?" + PCT + " tip");

    private static double amount(String n, String unit) {
        double v = Double.parseDouble(n);
        if (unit == null) return v;
        switch (unit) {
            case "thousand": case "k": return v * 1000;
            case "lakh": return v * 100000;
            case "hundred": return v * 100;
            default: return v;
        }
    }

    private static double pct(String s, double fallback) {
        return s == null ? fallback : Double.parseDouble(s);
    }

    /** Null when not a shop-counter calculation. */
    public static Ask parse(String c) {
        if (c == null) return null;
        String s = c.trim();
        if (!(s.contains("gst") || s.contains("discount") || s.contains(" off") || s.contains("tip"))) return null;
        s = s.replace(",", "");
        Matcher m;
        if ((m = GST_REMOVE.matcher(s)).find() && !s.startsWith("add ")) return gst(m, Type.REMOVE_GST);
        if ((m = GST_ADD.matcher(s)).find()) return gst(m, Type.ADD_GST);
        if ((m = DISC1.matcher(s)).find()) return new Ask(Type.DISCOUNT, amount(m.group(2), m.group(3)), pct(m.group(1), 0), true);
        if ((m = DISC2.matcher(s)).find()) return new Ask(Type.DISCOUNT, amount(m.group(1), m.group(2)), pct(m.group(3), 0), true);
        if ((m = DISC3.matcher(s)).find()) return new Ask(Type.DISCOUNT, amount(m.group(2), m.group(3)), pct(m.group(1), 0), true);
        if ((m = DISC4.matcher(s)).find()) return new Ask(Type.DISCOUNT, amount(m.group(2), m.group(3)), pct(m.group(1), 0), true);
        if ((m = TIP2.matcher(s)).find()) return new Ask(Type.TIP, amount(m.group(2), m.group(3)), pct(m.group(1), 10), true);
        if ((m = TIP1.matcher(s)).find()) return new Ask(Type.TIP, amount(m.group(1), m.group(2)), pct(m.group(3), 10), m.group(3) != null);
        if ((m = TIP3.matcher(s)).find()) return new Ask(Type.TIP, amount(m.group(1), m.group(2)), pct(m.group(3), 10), m.group(3) != null);
        if ((m = TIP4.matcher(s)).find()) return new Ask(Type.TIP, amount(m.group(1), m.group(2)), pct(m.group(3), 10), true);
        return null;
    }

    /** The percent is the first "N percent" in the matched text, the amount the last other number. */
    private static Ask gst(Matcher m, Type type) {
        String pct = null, num = null, unit = null;
        String text = m.group();
        Matcher p = Pattern.compile(PCT).matcher(text);
        if (p.find()) pct = p.group(1);
        Matcher n = Pattern.compile(NUM + "(?! ?%| percent| per cent)").matcher(text.replaceAll(PCT, " "));
        while (n.find()) {
            num = n.group(1);
            unit = n.group(2);
        }
        if (num == null) return null;
        return new Ask(type, amount(num, unit), pct(pct, 18), pct != null);
    }

    public static Bi answer(Ask a) {
        double p = a.percent;
        double amt = a.amount;
        String pctText = Bi.num(p);
        switch (a.type) {
            case ADD_GST: {
                double gst = amt * p / 100;
                double half = gst / 2;
                return new Bi("GST at " + pctText + " percent on " + Bi.rupees(amt, false) + " is " + Bi.rupees(gst, false) + ", so you pay "
                        + Bi.rupees(amt + gst, false) + " in all. That's " + Bi.rupees(half, false) + " CGST and " + Bi.rupees(half, false) + " SGST."
                        + (a.percentGiven ? "" : " I used 18 percent; say the rate if it's different."),
                        pctText + " சதவீத ஜிஎஸ்டி " + Bi.rupees(amt, true) + " மீது " + Bi.rupees(gst, true) + ". மொத்தம் " + Bi.rupees(amt + gst, true)
                                + " கொடுக்க வேண்டும். இதில் சிஜிஎஸ்டி " + Bi.rupees(half, true) + ", எஸ்ஜிஎஸ்டி " + Bi.rupees(half, true) + "."
                                + (a.percentGiven ? "" : " நான் 18 சதவீதம் எடுத்தேன்; வேறு விகிதம் என்றால் சொல்லுங்கள்."));
            }
            case REMOVE_GST: {
                double base = amt / (1 + p / 100);
                double gst = amt - base;
                return new Bi(Bi.rupees(amt, false) + " with " + pctText + " percent GST included is " + Bi.rupees(base, false) + " before GST. The GST part is "
                        + Bi.rupees(gst, false) + "." + (a.percentGiven ? "" : " I used 18 percent; say the rate if it's different."),
                        removeGstTa(amt, p, base, gst, a.percentGiven));
            }
            case DISCOUNT: {
                double off = amt * p / 100;
                return new Bi(pctText + " percent off " + Bi.rupees(amt, false) + " takes " + Bi.rupees(off, false) + " off, so you pay " + Bi.rupees(amt - off, false) + ".",
                        Bi.rupees(amt, true) + " மீது " + pctText + " சதவீத தள்ளுபடி: " + Bi.rupees(off, true) + " குறையும். நீங்கள் கொடுக்க வேண்டியது " + Bi.rupees(amt - off, true) + ".");
            }
            default: {
                double tip = amt * p / 100;
                return new Bi("A " + pctText + " percent tip on " + Bi.rupees(amt, false) + " is " + Bi.rupees(tip, false) + ". The total comes to " + Bi.rupees(amt + tip, false)
                        + (a.percentGiven ? "." : ". I used 10 percent; say another figure if you like."),
                        Bi.rupees(amt, true) + " க்கு " + pctText + " சதவீத டிப் " + Bi.rupees(tip, true) + ". மொத்தம் " + Bi.rupees(amt + tip, true)
                                + (a.percentGiven ? "." : ". நான் 10 சதவீதம் எடுத்தேன்."));
            }
        }
    }

    private static String removeGstTa(double amt, double p, double base, double gst, boolean given) {
        return Bi.rupees(amt, true) + " இல் " + Bi.num(p) + " சதவீத ஜிஎஸ்டி சேர்ந்திருந்தால், ஜிஎஸ்டி இல்லாத விலை " + Bi.rupees(base, true)
                + ". ஜிஎஸ்டி தொகை " + Bi.rupees(gst, true) + "." + (given ? "" : " நான் 18 சதவீதம் எடுத்தேன்.");
    }

}
