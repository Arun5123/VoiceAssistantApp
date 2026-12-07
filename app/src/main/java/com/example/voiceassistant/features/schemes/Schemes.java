package com.example.voiceassistant.features.schemes;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The bundled table of Indian small-savings schemes and big-bank fixed deposits, with the date each
 * rate was true, and the maturity arithmetic. Pure Java.
 *
 * <p>Small-savings rates are the Finance Ministry's for October to December 2026 (notified
 * 30 September 2026, unchanged from the quarter before). Bank rates come from press reports of
 * June and November 2026 and move often, so every answer says its as-of date. There is no free,
 * keyless source to refresh these from; the user can correct a rate by voice (see {@link SchemeRates}).
 */
public final class Schemes {
    private Schemes() {}

    /** How interest is added. */
    public enum Interest {
        /** Compounded once a year, paid at the end (PPF, NSC, KVP, SSY). */
        YEARLY,
        /** Compounded every quarter, paid at the end (bank FDs, post office RD). */
        QUARTERLY,
        /** Compounded quarterly but paid out every year (post office time deposits). */
        PAID_YEARLY,
        /** Paid out as it is earned, monthly or quarterly (MIS, SCSS). */
        PAID_OUT
    }

    public static final LocalDate SMALL_SAVINGS_AS_OF = LocalDate.of(2026, 10, 1);
    /** The last day the small-savings rates are known to hold. */
    public static final LocalDate SMALL_SAVINGS_UNTIL = LocalDate.of(2026, 12, 31);
    private static final LocalDate JUNE = LocalDate.of(2026, 6, 1);
    private static final LocalDate NOVEMBER = LocalDate.of(2026, 11, 1);

    public static final class Scheme {
        public final String id;
        public final String name;
        /** Percent a year. */
        public final double rate;
        /** Shortest and longest time the money stays, in days (equal for a fixed term; 0 = any time). */
        public final int minDays, maxDays;
        public final Interest interest;
        public final boolean bank;
        /** Not open to everyone: who it is for ("for people over 60"), else "". */
        public final String who, whoTa;
        public final String note, noteTa;
        public final LocalDate asOf;
        /** True when the user corrected the rate by voice. */
        public final boolean corrected;
        final String[] aliases;

        Scheme(String id, String name, double rate, int minDays, int maxDays, Interest interest, boolean bank, String who,
               String whoTa, String note, String noteTa, LocalDate asOf, boolean corrected, String... aliases) {
            this.id = id;
            this.name = name;
            this.rate = rate;
            this.minDays = minDays;
            this.maxDays = maxDays;
            this.interest = interest;
            this.bank = bank;
            this.who = who;
            this.whoTa = whoTa;
            this.note = note;
            this.noteTa = noteTa;
            this.asOf = asOf;
            this.corrected = corrected;
            this.aliases = aliases;
        }

        Scheme withRate(double newRate, LocalDate when) {
            return new Scheme(id, name, newRate, minDays, maxDays, interest, bank, who, whoTa, note, noteTa, when, true, aliases);
        }

        public boolean restricted() {
            return !who.isEmpty();
        }

        public boolean fixedTerm() {
            return minDays == maxDays && minDays > 0;
        }

        /** What one rupee-year really earns, in percent (quarterly compounding lifts 6.9 to 7.08). */
        public double effectiveRate() {
            switch (interest) {
                case QUARTERLY:
                case PAID_YEARLY:
                    return (Math.pow(1 + rate / 400, 4) - 1) * 100;
                default:
                    return rate;
            }
        }

        /** What {@code amount} becomes after {@code days}, interest paid out along the way included. */
        public double maturity(double amount, int days) {
            double years = days / 365.0;
            switch (interest) {
                case YEARLY:
                    return amount * Math.pow(1 + rate / 100, years);
                case QUARTERLY:
                    return amount * Math.pow(1 + rate / 400, 4 * years);
                case PAID_YEARLY:
                    return amount + amount * (Math.pow(1 + rate / 400, 4) - 1) * years;
                default:
                    return amount + amount * rate / 100 * years;
            }
        }
    }

    private static final int Y = 365;

    private static Scheme gov(String id, String name, double rate, int days, Interest interest, String who, String whoTa,
                              String note, String noteTa, String... aliases) {
        return new Scheme(id, name, rate, days, days, interest, false, who, whoTa, note, noteTa, SMALL_SAVINGS_AS_OF, false, aliases);
    }

    private static Scheme bank(String id, String name, double rate, int minDays, int maxDays, LocalDate asOf, String... aliases) {
        return new Scheme(id, name, rate, minDays, maxDays, Interest.QUARTERLY, true, "", "", "", "", asOf, false, aliases);
    }

    private static final List<Scheme> TABLE = Collections.unmodifiableList(java.util.Arrays.asList(
            gov("scss", "Senior Citizens Savings Scheme", 8.2, 5 * Y, Interest.PAID_OUT, "for people aged 60 and over", "60 வயதுக்கு மேற்பட்டவர்களுக்கு",
                    "5 years, interest paid every quarter, up to 30 lakh rupees", "5 வருடம், வட்டி மூன்று மாதத்திற்கு ஒருமுறை, அதிகபட்சம் 30 லட்சம்",
                    "scss", "senior citizens? savings? scheme", "senior citizens? scheme"),
            gov("ssy", "Sukanya Samriddhi", 8.2, 21 * Y, Interest.YEARLY, "for a daughter under 10", "10 வயதுக்குட்பட்ட பெண் குழந்தைக்கு",
                    "runs 21 years, tax-free, up to 1.5 lakh rupees a year", "21 வருடம், வரி இல்லை, வருடத்திற்கு 1.5 லட்சம் வரை",
                    "ssy", "sukanya samriddhi yojana", "sukanya samriddhi", "sukanya", "selvamagal"),
            gov("nsc", "National Savings Certificate", 7.7, 5 * Y, Interest.YEARLY, "", "",
                    "5 years, interest paid at the end, counts for section 80C", "5 வருடம், வட்டி முடிவில், 80C வரிச்சலுகை உண்டு",
                    "nsc", "national savings? certificates?"),
            gov("kvp", "Kisan Vikas Patra", 7.5, 3498, Interest.YEARLY, "", "",
                    "doubles your money in 115 months", "115 மாதங்களில் பணம் இரட்டிப்பாகும்",
                    "kvp", "kisan vikas patra"),
            gov("td5", "Post office 5-year time deposit", 7.5, 5 * Y, Interest.PAID_YEARLY, "", "",
                    "interest paid every year, counts for section 80C", "வட்டி வருடம் ஒருமுறை, 80C வரிச்சலுகை உண்டு",
                    "post office 5 years? (?:time deposit|td|fd|fixed deposit)", "5 years? post office (?:time deposit|td|fd|fixed deposit|deposit)"),
            gov("mis", "Post office Monthly Income Scheme", 7.4, 5 * Y, Interest.PAID_OUT, "", "",
                    "5 years, interest paid every month, up to 9 lakh rupees", "5 வருடம், வட்டி மாதம்தோறும், அதிகபட்சம் 9 லட்சம்",
                    "mis", "pomis", "(?:post office )?monthly income scheme", "post office monthly income"),
            gov("ppf", "PPF", 7.1, 15 * Y, Interest.YEARLY, "", "",
                    "15 years, tax-free, up to 1.5 lakh rupees a year", "15 வருடம், வரி இல்லை, வருடத்திற்கு 1.5 லட்சம் வரை",
                    "ppf", "public provident fund"),
            gov("td3", "Post office 3-year time deposit", 7.1, 3 * Y, Interest.PAID_YEARLY, "", "", "interest paid every year", "வட்டி வருடம் ஒருமுறை",
                    "post office 3 years? (?:time deposit|td|fd|fixed deposit)", "3 years? post office (?:time deposit|td|fd|fixed deposit|deposit)"),
            gov("td2", "Post office 2-year time deposit", 7.0, 2 * Y, Interest.PAID_YEARLY, "", "", "interest paid every year", "வட்டி வருடம் ஒருமுறை",
                    "post office 2 years? (?:time deposit|td|fd|fixed deposit)", "2 years? post office (?:time deposit|td|fd|fixed deposit|deposit)"),
            gov("td1", "Post office 1-year time deposit", 6.9, Y, Interest.PAID_YEARLY, "", "", "", "",
                    "post office (?:1|one) years? (?:time deposit|td|fd|fixed deposit)", "(?:1|one) years? post office (?:time deposit|td|fd|fixed deposit|deposit)",
                    "post office (?:time deposit|td|fd|fixed deposit)"),
            gov("rd", "Post office recurring deposit", 6.7, 5 * Y, Interest.QUARTERLY, "", "",
                    "5 years of monthly deposits", "5 வருடம், மாதம்தோறும் செலுத்த வேண்டும்",
                    "post office rd", "(?:post office )?recurring deposit", "rd"),
            gov("posb", "Post office savings account", 4.0, 0, Interest.YEARLY, "", "", "", "",
                    "post office savings? account", "post office savings"),
            bank("canara555", "Canara Bank 555-day FD", 6.75, 555, 555, NOVEMBER, "canara(?: bank)?"),
            bank("canara444", "Canara Bank 444-day FD", 6.65, 444, 444, NOVEMBER, "canara(?: bank)?"),
            bank("pnb444", "Punjab National Bank 444-day FD", 6.6, 444, 444, NOVEMBER, "pnb", "punjab national(?: bank)?"),
            bank("icici5", "ICICI Bank FD of 3 to 5 years", 6.6, 3 * Y + 1, 5 * Y, NOVEMBER, "icici(?: bank)?"),
            bank("pnb666", "Punjab National Bank 666-day FD", 6.5, 666, 666, NOVEMBER, "pnb", "punjab national(?: bank)?"),
            bank("kotak1", "Kotak Mahindra Bank 1-year FD", 6.5, Y, Y, JUNE, "kotak(?: mahindra)?(?: bank)?"),
            bank("canara5", "Canara Bank FD of 2 to 5 years", 6.25, 2 * Y, 5 * Y, NOVEMBER, "canara(?: bank)?"),
            bank("sbi1", "SBI 1-year FD", 6.25, Y, Y, JUNE, "sbi", "state bank(?: of india)?"),
            bank("hdfc1", "HDFC Bank 1-year FD", 6.25, Y, Y, JUNE, "hdfc(?: bank)?"),
            bank("icici1", "ICICI Bank 1-year FD", 6.25, Y, Y, JUNE, "icici(?: bank)?"),
            bank("axis1", "Axis Bank 1-year FD", 6.25, Y, Y, JUNE, "axis(?: bank)?")));

    /** How old the bundled table may get before it asks to be checked (batch 12, decision 15). */
    public static final int STALE_DAYS = 90;

    /** The date of the oldest bank rate in the bundled table (the bank rates are press-reported and move often). */
    public static LocalDate oldestBankAsOf() {
        LocalDate oldest = null;
        for (Scheme s : TABLE) if (s.bank && (oldest == null || s.asOf.isBefore(oldest))) oldest = s.asOf;
        return oldest;
    }

    /** The table with the user's corrections applied ({@code id -> "rate|yyyy-mm-dd"}), highest rate first. */
    public static List<Scheme> all(Map<String, String> corrections) {
        List<Scheme> out = new ArrayList<>();
        for (Scheme s : TABLE) {
            String fix = corrections == null ? null : corrections.get(s.id);
            Scheme use = s;
            if (fix != null) {
                try {
                    String[] p = fix.split("\\|");
                    LocalDate when = LocalDate.parse(p[1]);
                    // A correction older than the bundled figure (after an app update) no longer applies.
                    if (!when.isBefore(s.asOf)) use = s.withRate(Double.parseDouble(p[0]), when);
                } catch (RuntimeException ignored) {
                    // a damaged correction is dropped
                }
            }
            out.add(use);
        }
        out.sort((a, b) -> Double.compare(b.rate, a.rate));
        return out;
    }

    /** The schemes named in the sentence, most specific name first; banks only when {@code banks} (an FD was mentioned). */
    public static List<Scheme> named(String text, List<Scheme> table, boolean banks) {
        List<Scheme> out = new ArrayList<>();
        if (text == null) return out;
        String t = text.toLowerCase(Locale.ROOT);
        int best = 0;
        for (Scheme s : table) {
            if (s.bank && !banks) continue;
            for (String alias : s.aliases) {
                java.util.regex.Matcher m = Pattern.compile("\\b" + alias + "\\b").matcher(t);
                if (!m.find()) continue;
                int len = m.end() - m.start();
                // "post office 5 year time deposit" beats the plain "post office time deposit" of the 1-year one.
                if (!s.bank && len > best) {
                    out.removeIf(o -> !o.bank);
                    best = len;
                }
                if (s.bank || len >= best) out.add(s);
                break;
            }
        }
        return out;
    }

    public static Scheme byId(String id, List<Scheme> table) {
        for (Scheme s : table) if (s.id.equals(id)) return s;
        return null;
    }
}
