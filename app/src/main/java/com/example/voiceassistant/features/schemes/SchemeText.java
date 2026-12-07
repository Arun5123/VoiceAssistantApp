package com.example.voiceassistant.features.schemes;

import com.example.voiceassistant.features.money.Rupees;
import com.example.voiceassistant.features.schemes.Schemes.Scheme;
import com.example.voiceassistant.features.subscriptions.Dates;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The spoken interest-scheme answers, in English or Tamil; every one says how old its rates are. Pure Java. */
public final class SchemeText {
    private SchemeText() {}

    private static final String[] MONTHS = {"January", "February", "March", "April", "May", "June", "July", "August",
            "September", "October", "November", "December"};
    private static final String[] MONTHS_TA = {"ஜனவரி", "பிப்ரவரி", "மார்ச்", "ஏப்ரல்", "மே", "ஜூன்", "ஜூலை", "ஆகஸ்ட்", "செப்டம்பர்",
            "அக்டோபர்", "நவம்பர்", "டிசம்பர்"};

    static String pct(double rate, boolean ta) {
        String n = rate == Math.rint(rate) ? Long.toString((long) rate) : String.format(Locale.ROOT, "%.2f", rate).replaceAll("0$", "");
        return n + (ta ? " சதவீதம்" : " percent");
    }

    /** "1 October 2026" for the government's rates and corrections, "June 2026" for press-reported bank rates. */
    static String asOf(Scheme s, LocalDate today, boolean ta) {
        int m = s.asOf.getMonthValue() - 1;
        if (s.corrected) {
            return ta ? "நீங்கள் " + Dates.day(s.asOf, today, true) + " அன்று சொன்னபடி" : "as you told me on " + Dates.day(s.asOf, today, false);
        }
        if (s.bank) return ta ? s.asOf.getYear() + " " + MONTHS_TA[m] + " நிலவரம்" : "as of " + MONTHS[m] + " " + s.asOf.getYear();
        return ta ? s.asOf.getYear() + " " + MONTHS_TA[m] + " " + s.asOf.getDayOfMonth() + " நிலவரம்"
                : "as of " + s.asOf.getDayOfMonth() + " " + MONTHS[m] + " " + s.asOf.getYear();
    }

    /** "1 year", "5 years", "444 days", "115 months". */
    static String span(int days, boolean ta) {
        if (days % 365 == 0 || (days > 365 && days % 365 <= 1)) {
            int y = days / 365;
            return ta ? y + " வருடம்" : y + (y == 1 ? " year" : " years");
        }
        if (days == 444 || days == 555 || days == 666 || days < 60) return ta ? days + " நாட்கள்" : days + " days";
        long months = Math.round(days / 30.44);
        return ta ? months + " மாதங்கள்" : months + " months";
    }

    static String join(List<String> parts, boolean ta) {
        if (parts.isEmpty()) return "";
        if (parts.size() == 1) return parts.get(0);
        return String.join(", ", parts.subList(0, parts.size() - 1)) + (ta ? " மற்றும் " : " and ") + parts.get(parts.size() - 1);
    }

    private static Scheme firstGov(List<Scheme> table) {
        for (Scheme s : table) if (!s.bank) return s;
        return null;
    }

    /** Past the quarter the small-savings rates were set for: say they may have moved. */
    static String staleNote(LocalDate today, boolean ta) {
        boolean old = today.isAfter(Schemes.SMALL_SAVINGS_AS_OF.plusDays(Schemes.STALE_DAYS));
        if (!old && !today.isAfter(Schemes.SMALL_SAVINGS_UNTIL)) return "";
        String ago = old ? (ta ? " இந்த பட்டியல் " + Schemes.STALE_DAYS + " நாட்களுக்கு மேல் பழையது (" + date(Schemes.SMALL_SAVINGS_AS_OF, true) + ")."
                : " This table is from " + date(Schemes.SMALL_SAVINGS_AS_OF, false) + ", more than " + Schemes.STALE_DAYS + " days ago.") : "";
        return (ta ? " சிறுசேமிப்பு வட்டி ஒவ்வொரு காலாண்டும் மாறலாம்; புதிய விகிதத்தைச் சரிபார்க்கவும்."
                : " Small-savings rates are reviewed every quarter, so these may have changed since.") + ago;
    }

    /** "1 October 2026" / "2026 அக்டோபர் 1". */
    static String date(LocalDate d, boolean ta) {
        int m = d.getMonthValue() - 1;
        return ta ? d.getYear() + " " + MONTHS_TA[m] + " " + d.getDayOfMonth() : d.getDayOfMonth() + " " + MONTHS[m] + " " + d.getYear();
    }

    private static String bankNote(LocalDate today, boolean ta) {
        LocalDate oldest = Schemes.oldestBankAsOf();
        String old = oldest != null && today.isAfter(oldest.plusDays(Schemes.STALE_DAYS))
                ? (ta ? " இங்குள்ள சில வங்கி விகிதங்கள் " + Schemes.STALE_DAYS + " நாட்களுக்கு மேல் பழையவை (" + MONTHS_TA[oldest.getMonthValue() - 1] + " " + oldest.getYear() + "); வங்கியிடம் உறுதி செய்யுங்கள்."
                : " Some bank rates here are from " + MONTHS[oldest.getMonthValue() - 1] + " " + oldest.getYear() + ", more than " + Schemes.STALE_DAYS + " days ago, so confirm with the bank.") : "";
        return (ta ? " வங்கி வட்டி அடிக்கடி மாறும்; மூத்த குடிமக்களுக்கு சுமார் அரை சதவீதம் கூடுதல். போடுவதற்கு முன் சரிபார்க்கவும்."
                : " Bank rates change often, and senior citizens usually get about half a percent more, so check before you book.") + old;
    }

    /** "Best interest scheme?" */
    public static String best(List<Scheme> table, LocalDate today, boolean ta) {
        List<String> restricted = new ArrayList<>();
        List<String> open = new ArrayList<>();
        double bankTop = 0, bankLow = 100;
        for (Scheme s : table) {
            if (s.bank) {
                bankTop = Math.max(bankTop, s.rate);
                bankLow = Math.min(bankLow, s.rate);
            } else if (s.restricted()) {
                restricted.add(ta ? s.name + " " + pct(s.rate, true) + " (" + s.whoTa + ")" : s.name + " at " + pct(s.rate, false) + ", " + s.who);
            } else if (open.size() < 5 && s.minDays > 0 && !s.id.equals("rd")) {
                open.add(ta ? s.name + " " + pct(s.rate, true) : s.name + " at " + pct(s.rate, false));
            }
        }
        Scheme gov = firstGov(table);
        String when = gov == null ? "" : asOf(gov, today, ta);
        StringBuilder sb = new StringBuilder();
        if (ta) {
            sb.append("அரசு சிறுசேமிப்புத் திட்டங்களில் (").append(when).append(") அதிக வட்டி: ").append(join(restricted, true)).append(". ");
            sb.append("யாருக்கும் கிடைப்பவை: ").append(join(open, true)).append(". ");
            sb.append("பெரிய வங்கிகளின் FD ").append(pct(bankLow, true)).append(" முதல் ").append(pct(bankTop, true)).append(" வரை.");
        } else {
            sb.append("Among government small-savings schemes, ").append(when).append(", the highest are ").append(join(restricted, false)).append(". ");
            sb.append("Open to anyone: ").append(join(open, false)).append(". ");
            sb.append("Big-bank fixed deposits are lower, about ").append(pct(bankLow, false).replace(" percent", "")).append(" to ").append(pct(bankTop, false)).append(".");
        }
        return sb + staleNote(today, ta);
    }

    /** "Best FD rates?" / "SBI FD rate". {@code only}: the bank's schemes when one was named, else empty. */
    public static String fdRates(List<Scheme> table, List<Scheme> only, LocalDate today, boolean ta) {
        List<Scheme> banks = new ArrayList<>();
        for (Scheme s : only.isEmpty() ? table : only) if (s.bank) banks.add(s);
        List<String> parts = new ArrayList<>();
        int single = only.isEmpty() ? 5 : 4;
        for (int k = 0; k < banks.size() && k < single; k++) {
            Scheme s = banks.get(k);
            parts.add(s.name + ", " + pct(s.rate, ta) + " (" + asOf(s, today, ta) + ")");
        }
        // The rest (the big banks' one-year deposits sit at the same rate) are read together, rate by rate.
        for (int k = single; k < banks.size(); ) {
            Scheme s = banks.get(k);
            List<String> names = new ArrayList<>();
            while (k < banks.size() && banks.get(k).rate == s.rate && banks.get(k).asOf.equals(s.asOf)) names.add(banks.get(k++).name);
            parts.add(join(names, ta) + ", " + pct(s.rate, ta) + " (" + asOf(s, today, ta) + ")");
        }
        StringBuilder sb = new StringBuilder();
        sb.append(ta ? "என்னிடம் உள்ள FD வட்டி விகிதங்கள்: " : only.isEmpty() ? "The fixed deposit rates I have on record, best first: " : "Here's what I have on record: ")
                .append(String.join("; ", parts)).append(". ");
        if (only.isEmpty()) {
            Scheme td1 = Schemes.byId("td1", table), td5 = Schemes.byId("td5", table);
            if (td1 != null && td5 != null) {
                sb.append(ta ? "தபால் நிலைய டெபாசிட்: 1 வருடத்திற்கு " + pct(td1.rate, true) + ", 5 வருடத்திற்கு " + pct(td5.rate, true) + " (" + asOf(td1, today, true) + ")."
                        : "The post office pays more: " + pct(td1.rate, false) + " for 1 year and " + pct(td5.rate, false) + " for 5 years, " + asOf(td1, today, false) + ".");
            }
        }
        return sb.toString().trim() + bankNote(today, ta) + staleNote(today, ta);
    }

    /** "PPF interest rate". */
    public static String rateOf(List<Scheme> named, LocalDate today, boolean ta) {
        boolean anyBank = false;
        List<String> parts = new ArrayList<>();
        for (Scheme s : named) {
            if (parts.size() >= 4) break;
            anyBank |= s.bank;
            StringBuilder sb = new StringBuilder();
            if (ta) {
                sb.append(s.name).append(" வட்டி வருடத்திற்கு ").append(pct(s.rate, true)).append(", ").append(asOf(s, today, true)).append(".");
                if (!s.whoTa.isEmpty()) sb.append(" இது ").append(s.whoTa).append(".");
                if (!s.noteTa.isEmpty()) sb.append(" ").append(s.noteTa).append(".");
            } else {
                sb.append(s.name).append(" pays ").append(pct(s.rate, false)).append(" a year, ").append(asOf(s, today, false)).append(".");
                if (!s.who.isEmpty()) sb.append(" It's ").append(s.who).append(".");
                if (!s.note.isEmpty()) sb.append(" ").append(Character.toUpperCase(s.note.charAt(0))).append(s.note.substring(1)).append(".");
            }
            parts.add(sb.toString());
        }
        boolean gov = false;
        for (Scheme s : named) gov |= !s.bank;
        return String.join(" ", parts) + (anyBank ? bankNote(today, ta) : "") + (gov ? staleNote(today, ta) : "");
    }

    /** One way to keep the money, with what it grows to. */
    public static final class Option {
        public final Scheme scheme;
        public final int days;
        public final double maturity;

        Option(Scheme scheme, int days, double amount) {
            this.scheme = scheme;
            this.days = days;
            this.maturity = scheme.maturity(amount, days);
        }

        double gainPerYear(double amount) {
            return (maturity - amount) / (days / 365.0);
        }
    }

    /** The open-to-all options for {@code days}, best yearly gain first: terms that fit, or fixed terms a little shorter. */
    public static List<Option> options(List<Scheme> table, double amount, int days) {
        List<Option> out = new ArrayList<>();
        for (Scheme s : table) {
            if (s.restricted() || s.minDays == 0 || s.id.equals("rd")) continue;
            if (s.fixedTerm()) {
                if (s.minDays <= days + 3 && s.minDays >= days * 0.6) out.add(new Option(s, s.minDays, amount));
            } else if (s.minDays <= days + 3 && days <= s.maxDays + 3) {
                out.add(new Option(s, days, amount));
            }
        }
        out.sort((a, b) -> Double.compare(b.gainPerYear(amount), a.gainPerYear(amount)));
        return out;
    }

    /** "Where should I keep 1 lakh for 1 year?" */
    public static String where(List<Scheme> table, double amount, int days, boolean assumedYear, LocalDate today, boolean ta) {
        List<Option> options = options(table, amount, days);
        String money = Rupees.speak(Math.round(amount), ta);
        if (options.isEmpty()) {
            Scheme posb = Schemes.byId("posb", table);
            return (ta ? span(days, true) + " போன்ற குறுகிய காலத்திற்கான டெபாசிட் விகிதங்கள் என்னிடம் இல்லை; ஒரு வருடம் அல்லது அதற்கு மேல் கேளுங்கள்."
                    : "I only have rates for deposits of about a year or longer, not for " + span(days, false) + ".")
                    + (posb == null ? "" : ta ? " தபால் நிலைய சேமிப்புக் கணக்கு " + pct(posb.rate, true) + " தரும்."
                    : " A post office savings account pays " + pct(posb.rate, false) + ", " + asOf(posb, today, false) + ".");
        }
        List<String> parts = new ArrayList<>();
        double lastRate = -1;
        for (Option o : options) {
            if (parts.size() >= 3) break;
            if (o.scheme.bank && o.scheme.rate == lastRate) continue; // several banks at the same rate: one is enough
            lastRate = o.scheme.rate;
            String term = o.days == days ? "" : ta ? " (" + span(o.days, true) + ")" : " (a " + span(o.days, false).replace(" years", "-year").replace(" year", "-year")
                    .replace(" months", "-month").replace(" days", "-day") + " term)";
            parts.add(ta ? o.scheme.name + term + ", " + pct(o.scheme.rate, true) + " (" + asOf(o.scheme, today, true) + "), முடிவில் சுமார் " + Rupees.speak(Math.round(o.maturity), true)
                    : o.scheme.name + term + ", " + pct(o.scheme.rate, false) + " (" + asOf(o.scheme, today, false) + "), which makes about "
                    + Rupees.speak(Math.round(o.maturity), false));
        }
        StringBuilder sb = new StringBuilder();
        sb.append(ta ? money + " ஐ " + span(days, true) + " வைக்க, என்னிடம் உள்ள விகிதங்களின்படி: " : "For " + money + " over " + span(days, false)
                + (assumedYear ? " (you didn't say how long, so I took a year)" : "") + ", going by the rates I have: ");
        sb.append(String.join("; ", parts)).append(".");
        Option top = options.get(0);
        Option stretch = null;
        for (Scheme s : table) {
            if (s.restricted() || !s.fixedTerm() || s.minDays <= days + 3 || s.minDays > days * 1.6) continue;
            Option o = new Option(s, s.minDays, amount);
            if (o.gainPerYear(amount) > top.gainPerYear(amount) && (stretch == null || o.gainPerYear(amount) > stretch.gainPerYear(amount))) stretch = o;
        }
        if (stretch != null) {
            sb.append(ta ? " " + span(stretch.days, true) + " வைக்க முடிந்தால் " + stretch.scheme.name + " " + pct(stretch.scheme.rate, true) + " தரும்."
                    : " If you can leave it for " + span(stretch.days, false) + ", " + stretch.scheme.name + " pays " + pct(stretch.scheme.rate, false) + ".");
        }
        if (days >= 5 * 365) {
            Scheme scss = Schemes.byId("scss", table);
            if (scss != null) {
                sb.append(ta ? " 60 வயதுக்கு மேல் என்றால் " + scss.name + " " + pct(scss.rate, true) + " தரும்."
                        : " If you're over 60, the " + scss.name + " pays " + pct(scss.rate, false) + ".");
            }
        }
        return sb + bankNote(today, ta) + staleNote(today, ta);
    }

    /** "How much will 1 lakh become in NSC?" */
    public static String maturity(Scheme s, double amount, int days, LocalDate today, boolean ta) {
        int term = s.fixedTerm() ? s.minDays : days > 0 ? Math.max(days, s.minDays) : Math.max(s.minDays, 365);
        double value = s.maturity(amount, term);
        boolean paidOut = s.interest == Schemes.Interest.PAID_OUT || s.interest == Schemes.Interest.PAID_YEARLY;
        String base = ta ? Rupees.speak(Math.round(amount), true) + " ஐ " + s.name + " இல் " + pct(s.rate, true) + " வட்டியில் " + span(term, true) + " வைத்தால் "
                + (paidOut ? "வட்டியுடன் சேர்த்து மொத்தம் சுமார் " : "சுமார் ") + Rupees.speak(Math.round(value), true) + " கிடைக்கும் (" + asOf(s, today, true) + ")."
                : Rupees.speak(Math.round(amount), false) + " in " + s.name + " at " + pct(s.rate, false) + " for " + span(term, false) + (paidOut ? " returns about " : " grows to about ")
                + Rupees.speak(Math.round(value), false) + (paidOut ? " in all, counting the interest paid out along the way" : "") + ", " + asOf(s, today, false) + ".";
        return base + (s.bank ? bankNote(today, ta) : staleNote(today, ta));
    }

    /**
     * The fact for "any investment ideas": open-to-all government schemes that pay more than the
     * user's own FD. "" when the user's rate isn't known or nothing beats it.
     */
    public static String beatsFd(List<Scheme> table, double fdRate, LocalDate today, boolean ta) {
        if (Double.isNaN(fdRate) || fdRate <= 0) return "";
        List<String> better = new ArrayList<>();
        Scheme first = null;
        for (Scheme s : table) {
            if (s.bank || s.restricted() || s.minDays == 0 || s.id.equals("rd") || s.rate <= fdRate || better.size() >= 3) continue;
            if (first == null) first = s;
            better.add(ta ? s.name + " " + pct(s.rate, true) + " (" + span(s.minDays, true) + ")" : s.name + " at " + pct(s.rate, false) + " for " + span(s.minDays, false));
        }
        if (first == null) {
            return ta ? "உங்கள் FD வட்டி " + pct(fdRate, true) + "; யாருக்கும் கிடைக்கும் அரசுத் திட்டங்கள் எதுவும் அதைவிட அதிகம் தரவில்லை."
                    : "Your FD earns " + pct(fdRate, false) + "; none of the open-to-all government schemes pays more than that right now.";
        }
        return ta ? "உங்கள் FD வட்டி " + pct(fdRate, true) + "; அதைவிட அதிகம் தருபவை (" + asOf(first, today, true) + "): " + join(better, true) + "."
                : "Your FD earns " + pct(fdRate, false) + "; these pay more, " + asOf(first, today, false) + ": " + join(better, false)
                + ". They lock the money in for longer than most FDs.";
    }
}
