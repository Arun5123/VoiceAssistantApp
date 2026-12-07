package com.example.voiceassistant.features.fundamentals;

import com.example.voiceassistant.features.invest.InvestText;
import com.example.voiceassistant.features.invest.Quote;
import com.example.voiceassistant.features.money.Rupees;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What Jarvis says about a company's fundamentals, in English and Tamil. Facts only: it never says buy or sell,
 * every number carries the period it belongs to, and missing or old data is said, not guessed. Pure Java.
 */
public final class FundText {
    private FundText() {}

    /** A quarter older than this many days is called old. */
    static final int STALE_DAYS = 230;

    private static final String[] TA_MONTHS = {"ஜனவரி", "பிப்ரவரி", "மார்ச்", "ஏப்ரல்", "மே", "ஜூன்", "ஜூலை", "ஆகஸ்ட்", "செப்டம்பர்", "அக்டோபர்", "நவம்பர்", "டிசம்பர்"};
    private static final String[] EN_MONTHS = {"January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"};

    private static String t(boolean ta, String en, String tamil) {
        return ta ? tamil : en;
    }

    // ------------------------------------------------------------------ small formats

    static String monthYear(LocalDate d, boolean ta) {
        return (ta ? TA_MONTHS : EN_MONTHS)[d.getMonthValue() - 1] + " " + d.getYear();
    }

    /** "the quarter ended September 2026". */
    static String quarterEnded(LocalDate d, boolean ta) {
        return ta ? monthYear(d, true) + " உடன் முடிந்த காலாண்டில்" : "in the quarter ended " + monthYear(d, false);
    }

    static String yearEnded(LocalDate d, boolean ta) {
        return ta ? monthYear(d, true) + " உடன் முடிந்த ஆண்டில்" : "for the year ended " + monthYear(d, false);
    }

    static String one(double v) {
        return String.format(Locale.ROOT, "%.1f", v);
    }

    static String two(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    /** "13,884 crore rupees", "1.4 lakh crore rupees". */
    static String crore(double rupees, boolean ta) {
        double cr = Math.abs(rupees) / 1e7;
        String sign = rupees < 0 ? t(ta, "minus ", "கழித்தல் ") : "";
        if (cr >= 100_000) {
            return sign + String.format(Locale.ROOT, "%.1f", cr / 100_000) + t(ta, " lakh crore rupees", " லட்சம் கோடி ரூபாய்");
        }
        if (cr >= 1) return sign + Rupees.format(Math.round(cr)) + t(ta, " crore rupees", " கோடி ரூபாய்");
        return sign + Rupees.format(Math.round(Math.abs(rupees) / 1e5)) + t(ta, " lakh rupees", " லட்சம் ரூபாய்");
    }

    /** An amount in the currency it was reported in; null for a currency not handled. */
    static String money(Fund.Point p, boolean ta) {
        if (p == null) return null;
        if (p.currency.equals("INR")) return crore(p.value, ta);
        if (p.currency.equals("USD")) {
            double a = Math.abs(p.value);
            String sign = p.value < 0 ? t(ta, "minus ", "கழித்தல் ") : "";
            if (a >= 1e9) return sign + one(a / 1e9) + t(ta, " billion dollars", " பில்லியன் டாலர்");
            return sign + Rupees.format(Math.round(a / 1e6)) + t(ta, " million dollars", " மில்லியன் டாலர்");
        }
        return null;
    }

    private static String upDown(double pct, boolean ta) {
        return t(ta, pct >= 0 ? "up " : "down ", "") + InvestText.pct(pct, ta) + (ta ? (pct >= 0 ? " உயர்வு" : " சரிவு") : "");
    }

    /** "up 0.3 points" or "unchanged". */
    private static String pointsChange(double now, double before, boolean ta) {
        if (Double.isNaN(now) || Double.isNaN(before)) return null;
        double d = Math.round((now - before) * 10) / 10.0;
        if (Math.abs(d) < 0.05) return t(ta, "unchanged", "மாற்றமில்லை");
        String n = one(Math.abs(d));
        return ta ? n + " புள்ளி " + (d > 0 ? "உயர்வு" : "சரிவு") : (d > 0 ? "up " : "down ") + n + (Math.abs(d) == 1 ? " point" : " points");
    }

    private static boolean stale(LocalDate d, LocalDate today) {
        return d != null && ChronoUnit.DAYS.between(d, today) > STALE_DAYS;
    }

    // ------------------------------------------------------------------ valuation

    /** Words for how a P/E compares with its benchmark. */
    static String versus(double pe, double bench, boolean ta) {
        double r = pe / bench;
        if (r < 0.8) return t(ta, "well below", "மிகக் குறைவாக");
        if (r < 0.95) return t(ta, "a little below", "சற்றுக் குறைவாக");
        if (r <= 1.05) return t(ta, "about the same as", "கிட்டத்தட்ட சமமாக");
        if (r <= 1.25) return t(ta, "a little above", "சற்று அதிகமாக");
        return t(ta, "well above", "மிக அதிகமாக");
    }

    /** One or two sentences on P/E against the sector (or the market). */
    public static String valuation(Fund f, String name, boolean ta, boolean detail) {
        if (Double.isNaN(f.pe)) {
            Fund.Point q = f.qProfit.last() != null ? f.qProfit.last() : f.aProfit.last();
            if (q != null && q.value < 0) {
                return t(ta, name + " made a loss in its latest reported period, so a P/E isn't meaningful.",
                        name + " கடைசி அறிக்கையில் நஷ்டம் அடைந்தது, அதனால் P/E அர்த்தமுள்ளதல்ல.");
            }
            return t(ta, "I couldn't get a P/E for " + name + ". It may be making a loss, or the figure isn't published.",
                    name + " க்கு P/E கிடைக்கவில்லை. நஷ்டத்தில் இருக்கலாம் அல்லது தகவல் இல்லை.");
        }
        if (!detail) {
            String pe = one(f.pe);
            if (Double.isNaN(f.benchmarkPe)) {
                return t(ta, name + "'s P/E is " + pe + "; I couldn't get a sector P/E to compare.", name + " இன் P/E " + pe + "; ஒப்பிட துறை P/E கிடைக்கவில்லை.");
            }
            String bench = FundParsers.indexName(f.benchmarkIndex, ta);
            String how = versus(f.pe, f.benchmarkPe, ta);
            return t(ta, name + "'s P/E is " + pe + ", " + how + " the " + bench + " at " + one(f.benchmarkPe) + ".",
                    name + " இன் P/E " + pe + "; " + bench + " இன் " + one(f.benchmarkPe) + " ஐவிட " + how + ".");
        }
        StringBuilder sb = new StringBuilder();
        String pe = one(f.pe);
        sb.append(t(ta, name + " trades at a P/E of " + pe + ", so you pay about " + Math.round(f.pe) + " rupees for each rupee of its yearly profit.",
                name + " இன் P/E " + pe + "; அதாவது ஆண்டு லாபத்தில் ஒரு ரூபாய்க்கு சுமார் " + Math.round(f.pe) + " ரூபாய் கொடுக்கிறீர்கள்."));
        if (!Double.isNaN(f.benchmarkPe)) {
            String bench = FundParsers.indexName(f.benchmarkIndex, ta);
            String how = versus(f.pe, f.benchmarkPe, ta);
            sb.append(' ').append(t(ta, "The " + bench + " is at " + one(f.benchmarkPe) + ", so it is priced " + how + " that benchmark.",
                    bench + " இன் P/E " + one(f.benchmarkPe) + "; எனவே இது அதைவிட " + how + " மதிப்பிடப்படுகிறது."));
            if (detail) {
                boolean cheaper = f.pe < f.benchmarkPe * 0.95, dearer = f.pe > f.benchmarkPe * 1.05;
                if (cheaper) {
                    sb.append(' ').append(t(ta, "The market pays less for each rupee of its profit; that can mean good value or lower expected growth.",
                            "சந்தை இதன் லாபத்துக்குக் குறைவாகக் கொடுக்கிறது; நல்ல மதிப்பாகவோ குறைந்த வளர்ச்சி எதிர்பார்ப்பாகவோ இருக்கலாம்."));
                } else if (dearer) {
                    sb.append(' ').append(t(ta, "The market pays more for each rupee of its profit; that can mean high growth hopes or an expensive price.",
                            "சந்தை இதன் லாபத்துக்கு அதிகம் கொடுக்கிறது; அதிக வளர்ச்சி நம்பிக்கையாகவோ விலை அதிகமாகவோ இருக்கலாம்."));
                }
            }
        } else {
            sb.append(' ').append(t(ta, "I couldn't get a sector P/E to compare with.", "ஒப்பிட துறை P/E கிடைக்கவில்லை."));
        }
        if (detail) {
            if (!Double.isNaN(f.pb)) {
                sb.append(' ').append(t(ta, "Its price to book value is " + one(f.pb) + ".", "விலை-புத்தக மதிப்பு விகிதம் " + one(f.pb) + "."));
            }
            if (!Double.isNaN(f.forwardPe)) {
                sb.append(' ').append(t(ta, "On next year's expected earnings the P/E is " + one(f.forwardPe) + ".",
                        "அடுத்த ஆண்டு எதிர்பார்க்கும் லாபத்தில் P/E " + one(f.forwardPe) + "."));
            }
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ profit

    /** Latest quarter's profit growth: {growth percent, 1 = against the same quarter last year / 0 = against the previous quarter}; null when unknown. */
    public static double[] quarterGrowth(Fund f) {
        Fund.Point q = f.qProfit.last();
        if (q == null) return null;
        Fund.Point y = f.qProfit.near(q.date.minusYears(1));
        if (y != null && y != q) return new double[] {Fund.growth(y.value, q.value), 1};
        Fund.Point p = f.qProfit.previous();
        if (p != null) {
            long gap = ChronoUnit.DAYS.between(p.date, q.date);
            if (gap >= 60 && gap <= 130) return new double[] {Fund.growth(p.value, q.value), 0};
        }
        return null;
    }

    private static String against(boolean yearAgo, boolean ta) {
        return yearAgo ? t(ta, "the same quarter last year", "கடந்த ஆண்டின் அதே காலாண்டு") : t(ta, "the quarter before", "முந்தைய காலாண்டு");
    }

    /** The latest quarter, the year, and a note when the data is old. */
    public static String profit(Fund f, String name, LocalDate today, boolean ta, boolean detail) {
        StringBuilder sb = new StringBuilder();
        Fund.Point q = f.qProfit.last();
        if (q != null) {
            String when = quarterEnded(q.date, ta);
            String amount = money(q, ta);
            double[] g = quarterGrowth(f);
            Fund.Point base = g == null ? null : g[1] == 1 ? f.qProfit.near(q.date.minusYears(1)) : f.qProfit.previous();
            if (q.value < 0) {
                sb.append(t(ta, name + " made a loss" + (amount == null ? "" : " of " + amount.replace("minus ", "")) + " " + when + ".",
                        when + " " + name + " நஷ்டம் அடைந்தது" + (amount == null ? "." : ": " + amount.replace("கழித்தல் ", "") + ".")));
            } else {
                String head = t(ta, name + "'s net profit " + when + (amount == null ? "" : " was " + amount), when + " " + name + " இன் நிகர லாபம்" + (amount == null ? "" : " " + amount));
                if (g == null) {
                    sb.append(head).append('.');
                } else if (Double.isNaN(g[0])) {
                    sb.append(head).append(t(ta, ", compared with a loss in " + against(g[1] == 1, false) + ".", ", " + against(g[1] == 1, true) + " நஷ்டத்துடன் ஒப்பிடும்போது."));
                } else if (Math.abs(g[0]) < 0.5) {
                    sb.append(head).append(t(ta, ", about flat against " + against(g[1] == 1, false) + ".", ", " + against(g[1] == 1, true) + " உடன் கிட்டத்தட்ட சமம்."));
                } else {
                    sb.append(head).append(t(ta, ", " + upDown(g[0], false) + " from " + against(g[1] == 1, false) + ".",
                            ", " + against(g[1] == 1, true) + " உடன் ஒப்பிட " + upDown(g[0], true) + "."));
                }
            }
            if (detail && g != null && g[1] == 0) {
                sb.append(' ').append(t(ta, "(Last year's same quarter isn't in the data I could get.)", "(கடந்த ஆண்டின் அதே காலாண்டு தகவல் கிடைக்கவில்லை.)"));
            }
            Fund.Point rev = f.qRevenue.near(q.date);
            Fund.Point revBase = rev == null ? null : (g != null && g[1] == 1 ? f.qRevenue.near(q.date.minusYears(1)) : (g != null ? prevOf(f.qRevenue, rev) : null));
            if (detail && rev != null && revBase != null && revBase != rev) {
                double rg = Fund.growth(revBase.value, rev.value);
                String rm = money(rev, ta);
                if (!Double.isNaN(rg)) {
                    sb.append(' ').append(t(ta, "Sales were " + (rm == null ? "" : rm + ", ") + upDown(rg, false) + ".",
                            "விற்பனை " + (rm == null ? "" : rm + ", ") + upDown(rg, true) + "."));
                }
            }
            if (stale(q.date, today)) {
                sb.append(' ').append(t(ta, "That is the latest quarter I could find, and it is old, so newer results may exist.",
                        "இதுவே எனக்குக் கிடைத்த கடைசி காலாண்டு; இது பழையது, புதிய முடிவுகள் இருக்கலாம்."));
            }
        }
        Fund.Point a = f.aProfit.last();
        if (a != null && (q == null || detail || f.aProfit.points.size() >= 2)) {
            Fund.Point ap = f.aProfit.previous();
            String am = money(a, ta);
            double ag = ap == null ? Double.NaN : Fund.growth(ap.value, a.value);
            int dir = f.yearlyProfitDirection();
            String trend = dir > 0 ? t(ta, "Yearly profit has risen in each of the last few years.", "ஆண்டு லாபம் கடந்த சில ஆண்டுகளாக ஒவ்வொன்றிலும் உயர்ந்துள்ளது.")
                    : dir < 0 ? t(ta, "Yearly profit has fallen in each of the last few years.", "ஆண்டு லாபம் கடந்த சில ஆண்டுகளாக ஒவ்வொன்றிலும் சரிந்துள்ளது.")
                    : t(ta, "Yearly profit has gone up and down.", "ஆண்டு லாபம் ஏறி இறங்கியுள்ளது.");
            String yr = yearEnded(a.date, ta);
            if (sb.length() > 0) sb.append(' ');
            if (detail || q == null) {
                sb.append(t(ta, "Net profit " + yr + (am == null ? "" : " was " + am) + (Double.isNaN(ag) ? "" : ", " + upDown(ag, false) + " on the year before") + ". " + trend,
                        yr + " நிகர லாபம்" + (am == null ? "" : " " + am) + (Double.isNaN(ag) ? "" : ", முந்தைய ஆண்டைவிட " + upDown(ag, true)) + ". " + trend));
            } else {
                sb.append(trend);
            }
        }
        if (sb.length() == 0) {
            return t(ta, "I couldn't get profit figures for " + name + " just now.", name + " க்கான லாபக் கணக்கு இப்போது கிடைக்கவில்லை.");
        }
        return sb.toString();
    }

    private static Fund.Point prevOf(Fund.Series s, Fund.Point p) {
        int i = s.points.indexOf(p);
        return i > 0 ? s.points.get(i - 1) : null;
    }

    // ------------------------------------------------------------------ debt

    static String debtWord(double de, boolean ta) {
        if (de < 0.1) return t(ta, "very low", "மிகக் குறைவு");
        if (de < 0.4) return t(ta, "low", "குறைவு");
        if (de < 1.0) return t(ta, "moderate", "நடுத்தரம்");
        if (de < 2.0) return t(ta, "high", "அதிகம்");
        return t(ta, "very high", "மிக அதிகம்");
    }

    public static String debt(Fund f, String name, boolean ta, boolean detail) {
        if (f.isFinancial() && !detail) {
            return t(ta, name + " is a lender, so a debt ratio says little here.", name + " ஒரு கடன் வழங்கும் நிறுவனம், எனவே கடன் விகிதம் இங்கு அதிகம் சொல்லாது.");
        }
        if (f.isFinancial()) {
            return t(ta, name + " is a lender, so its borrowings are what it lends from and a debt ratio says little. For such companies bad loans and capital matter, "
                            + "and I can't get those free.",
                    name + " ஒரு கடன் வழங்கும் நிறுவனம்; அதன் கடன் தொகை தொழிலின் பகுதி, எனவே கடன் விகிதம் அதிகம் சொல்லாது. வாராக் கடனும் மூலதனமும் முக்கியம்; அவை இலவசமாகக் கிடைக்கவில்லை.");
        }
        double de = f.debtToEquity();
        if (Double.isNaN(de)) {
            return t(ta, "I couldn't get debt figures for " + name + " just now.", name + " க்கான கடன் விவரம் இப்போது கிடைக்கவில்லை.");
        }
        LocalDate d = f.debtDate();
        StringBuilder sb = new StringBuilder();
        String word = debtWord(de, ta);
        if (!detail) {
            double cv = f.interestCover();
            String cover = Double.isNaN(cv) ? "" : t(ta, ", and operating profit covers interest about " + (cv >= 10 ? Math.round(cv) : one(cv)) + " times",
                    ", இயக்க லாபம் வட்டியை சுமார் " + (cv >= 10 ? Math.round(cv) : one(cv)) + " மடங்கு ஈடுசெய்கிறது");
            return t(ta, "Debt is " + word + ": " + two(de) + " times shareholders' funds" + cover + ".",
                    "கடன் " + word + ": பங்குதாரர் நிதியின் " + two(de) + " மடங்கு" + cover + ".");
        }
        sb.append(t(ta, name + "'s total borrowings are about " + two(de) + " times its shareholders' funds" + (d == null ? "" : " (balance sheet of " + monthYear(d, false) + ")")
                        + ", which is " + word + ".",
                name + " இன் மொத்தக் கடன் பங்குதாரர் நிதியின் சுமார் " + two(de) + " மடங்கு" + (d == null ? "" : " (" + monthYear(d, true) + " இருப்புநிலை)") + "; இது " + word + "."));
        String ind = f.industry.toLowerCase(Locale.ROOT);
        if (de >= 1.0 && (ind.contains("utilit") || ind.contains("power") || ind.contains("infrastructure") || ind.contains("construction")
                || ind.contains("telecom") || ind.contains("real estate") || ind.contains("airlines") || ind.contains("steel"))) {
            sb.append(' ').append(t(ta, "That is common for a capital-heavy business.", "மூலதனம் அதிகம் தேவைப்படும் தொழிலில் இது வழக்கம்."));
        }
        double cover = f.interestCover();
        if (!Double.isNaN(cover)) {
            String how = cover < 2 ? t(ta, "only thinly", "மிகக் குறைவாக") : cover < 4 ? t(ta, "modestly", "ஓரளவு") : t(ta, "comfortably", "வசதியாக");
            sb.append(' ').append(t(ta, "Its operating profit covers the interest cost " + how + ", about " + (cover >= 10 ? Math.round(cover) : one(cover)) + " times.",
                    "இயக்க லாபம் வட்டிச் செலவை " + how + " ஈடுசெய்கிறது, சுமார் " + (cover >= 10 ? Math.round(cover) : one(cover)) + " மடங்கு."));
        }
        if (detail) {
            Fund.Point p = pointAt(f.qDebt, d);
            if (p == null) p = pointAt(f.aDebt, d);
            String m = money(p, ta);
            if (m != null) sb.append(' ').append(t(ta, "Total debt, including lease liabilities, is " + m + ".", "குத்தகைப் பொறுப்புகள் உட்பட மொத்தக் கடன் " + m + "."));
        }
        return sb.toString();
    }

    private static Fund.Point pointAt(Fund.Series s, LocalDate d) {
        return d == null ? null : s.near(d);
    }

    // ------------------------------------------------------------------ who holds it

    private static String holderClause(String who, double now, double before, boolean ta) {
        if (Double.isNaN(now)) return null;
        String ch = pointsChange(now, before, ta);
        return t(ta, who + " " + one(now) + " percent" + (ch == null ? "" : ", " + ch), who + " " + one(now) + " சதவீதம்" + (ch == null ? "" : ", " + ch));
    }

    private static double promoterBefore(Fund f) {
        return f.holdersBefore != null ? f.holdersBefore.promoter : f.promoterHistory.size() > 1 ? f.promoterHistory.get(1)[0] : Double.NaN;
    }

    private static double promoterNow(Fund f) {
        return f.holders != null && !Double.isNaN(f.holders.promoter) ? f.holders.promoter : f.promoterHistory.isEmpty() ? Double.NaN : f.promoterHistory.get(0)[0];
    }

    private static LocalDate holdingDate(Fund f) {
        return f.holders != null ? f.holders.date : f.promoterDates.isEmpty() ? null : f.promoterDates.get(0);
    }

    private static LocalDate holdingBefore(Fund f) {
        return f.holdersBefore != null ? f.holdersBefore.date : f.promoterDates.size() > 1 ? f.promoterDates.get(1) : null;
    }

    static boolean hasHolding(Fund f) {
        return f.holders != null || !f.promoterHistory.isEmpty();
    }


    /** Promoters, foreign and domestic institutions, with the change from the quarter before. */
    public static String holders(Fund f, String name, boolean ta, boolean detail) {
        if (!hasHolding(f)) {
            return t(ta, "I couldn't get the shareholding of " + name + " just now.", name + " இன் பங்குதாரர் விவரம் இப்போது கிடைக்கவில்லை.");
        }
        LocalDate d = holdingDate(f), b = holdingBefore(f);
        double prom = promoterNow(f);
        List<String> parts = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        String as = d == null ? "" : t(ta, " as of " + monthYear(d, false), " (" + monthYear(d, true) + " நிலவரம்)");
        if (!Double.isNaN(prom) && prom < 0.05) {
            sb.append(t(ta, name + " has no promoter group; it is held by institutions and the public" + as + ".",
                    name + " க்கு புரமோட்டர் குழு இல்லை; நிறுவனங்களும் பொதுமக்களும் வைத்திருக்கின்றனர்" + as + "."));
        } else {
            String c = holderClause(t(ta, "Promoters hold", "புரமோட்டர்கள் வைத்திருப்பது"), prom, promoterBefore(f), ta);
            if (c != null) parts.add(c);
        }
        if (f.holders != null) {
            String c1 = holderClause(t(ta, "foreign institutions", "வெளிநாட்டு நிறுவனங்கள்"), f.holders.fii, f.holdersBefore == null ? Double.NaN : f.holdersBefore.fii, ta);
            String c2 = holderClause(t(ta, "domestic institutions", "உள்நாட்டு நிறுவனங்கள்"), f.holders.dii, f.holdersBefore == null ? Double.NaN : f.holdersBefore.dii, ta);
            if (c1 != null) parts.add(c1);
            if (c2 != null) parts.add(c2);
            if (detail) {
                String c3 = holderClause(t(ta, "mutual funds", "மியூச்சுவல் ஃபண்டுகள்"), f.holders.mutualFunds, f.holdersBefore == null ? Double.NaN : f.holdersBefore.mutualFunds, ta);
                if (c3 != null) parts.add(c3);
            }
        }
        if (!parts.isEmpty()) {
            if (sb.length() > 0) sb.append(' ');
            String joined = String.join("; ", parts);
            if (sb.length() > 0 && !ta) joined = Character.toUpperCase(joined.charAt(0)) + joined.substring(1);
            sb.append(joined).append(t(ta, as.isEmpty() ? "" : ", " + as.trim(), as));
            if (detail) {
                sb.append(t(ta, b == null ? "." : ", against " + monthYear(b, false) + ".", b == null ? "." : "; ஒப்பீடு " + monthYear(b, true) + "."));
            } else {
                sb.append('.');
            }
        }
        if (f.holders == null) {
            sb.append(' ').append(t(ta, "I couldn't get the split between foreign and domestic institutions.", "வெளிநாட்டு உள்நாட்டு நிறுவன விவரம் கிடைக்கவில்லை."));
        }
        if (!Double.isNaN(f.pledgedPct) && f.pledgedPct > 0 && prom >= 0.05) {
            sb.append(' ').append(t(ta, one(f.pledgedPct) + " percent of the promoters' shares are pledged.", "புரமோட்டர் பங்குகளில் " + one(f.pledgedPct) + " சதவீதம் அடமானத்தில் உள்ளது."));
        }
        return sb.toString().trim();
    }

    /** "promoter", "fii", "dii" or "all": the answer to one holder's question. */
    public static String holder(Fund f, String name, String who, boolean ta) {
        if (!hasHolding(f)) return holders(f, name, ta, false);
        LocalDate d = holdingDate(f), b = holdingBefore(f);
        String asOf = d == null ? "" : monthYear(d, ta);
        String since = b == null ? t(ta, "the previous quarter", "முந்தைய காலாண்டு") : monthYear(b, ta);
        double now, before;
        String label;
        switch (who) {
            case "promoter":
                now = promoterNow(f);
                before = promoterBefore(f);
                label = t(ta, "Promoters", "புரமோட்டர்கள்");
                if (!Double.isNaN(now) && now < 0.05) return holders(f, name, ta, false);
                break;
            case "fii":
                if (f.holders == null) return t(ta, "I couldn't get the foreign institutions' holding of " + name + " just now.", name + " இல் வெளிநாட்டு நிறுவனங்களின் பங்கு கிடைக்கவில்லை.");
                now = f.holders.fii;
                before = f.holdersBefore == null ? Double.NaN : f.holdersBefore.fii;
                label = t(ta, "Foreign institutions (FIIs)", "வெளிநாட்டு நிறுவனங்கள் (FII)");
                break;
            case "dii":
                if (f.holders == null) return t(ta, "I couldn't get the domestic institutions' holding of " + name + " just now.", name + " இல் உள்நாட்டு நிறுவனங்களின் பங்கு கிடைக்கவில்லை.");
                now = f.holders.dii;
                before = f.holdersBefore == null ? Double.NaN : f.holdersBefore.dii;
                label = t(ta, "Domestic institutions (DIIs, including mutual funds and insurers)", "உள்நாட்டு நிறுவனங்கள் (DII)");
                break;
            default:
                return holders(f, name, ta, true);
        }
        if (Double.isNaN(now)) return holders(f, name, ta, false);
        StringBuilder sb = new StringBuilder();
        double diff = Double.isNaN(before) ? Double.NaN : Math.round((now - before) * 10) / 10.0;
        sb.append(t(ta, label + " held " + one(now) + " percent of " + name + " at the end of " + asOf, name + " இல் " + asOf + " நிலவரப்படி " + label + " " + one(now) + " சதவீதம்"));
        if (Double.isNaN(diff)) {
            sb.append(t(ta, ", and I don't have the quarter before to compare.", "; ஒப்பிட முந்தைய காலாண்டு தகவல் இல்லை."));
        } else if (Math.abs(diff) < 0.05) {
            sb.append(t(ta, ", unchanged from " + since + ".", ", " + since + " உடன் மாற்றமில்லை."));
            if (who.equals("fii") || who.equals("dii")) sb.append(' ').append(t(ta, "So they neither bought nor sold much that quarter.", "எனவே அந்தக் காலாண்டில் பெரிதாக வாங்கவோ விற்கவோ இல்லை."));
        } else {
            sb.append(t(ta, ", " + (diff > 0 ? "up " : "down ") + one(Math.abs(diff)) + " points from " + since + ".",
                    ", " + since + " உடன் ஒப்பிட " + one(Math.abs(diff)) + " புள்ளி " + (diff > 0 ? "உயர்வு." : "சரிவு.")));
            if (Math.abs(diff) < 0.3 && !who.equals("promoter")) {
                sb.append(' ').append(t(ta, "That is a very small move, so there was no big buying or selling.", "இது மிகச் சிறிய மாற்றம், பெரிய வாங்கல் விற்பனை இல்லை."));
            } else if (who.equals("fii") || who.equals("dii")) {
                sb.append(' ').append(t(ta, "So they were net " + (diff > 0 ? "buyers" : "sellers") + " over that quarter.",
                        "எனவே அந்தக் காலாண்டில் நிகர " + (diff > 0 ? "வாங்குபவர்களாக" : "விற்பவர்களாக") + " இருந்தனர்."));
            } else {
                sb.append(' ').append(t(ta, diff > 0 ? "The promoters raised their stake." : "The promoters reduced their stake.",
                        diff > 0 ? "புரமோட்டர்கள் தங்கள் பங்கை உயர்த்தினர்." : "புரமோட்டர்கள் தங்கள் பங்கைக் குறைத்தனர்."));
            }
        }
        if (who.equals("fii") || who.equals("dii")) {
            sb.append(' ').append(t(ta, "This is quarterly data; day-to-day FII and DII flows aren't available free.",
                    "இது காலாண்டுத் தகவல்; தினசரி FII DII வரவு செலவு இலவசமாகக் கிடைக்காது."));
        }
        return sb.toString();
    }

    public static String pledge(Fund f, String name, boolean ta) {
        double prom = promoterNow(f);
        if (!Double.isNaN(prom) && prom < 0.05) {
            return t(ta, name + " has no promoter group, so there are no promoter shares to pledge.", name + " க்கு புரமோட்டர் குழு இல்லை, அடமானம் வைக்க புரமோட்டர் பங்குகளும் இல்லை.");
        }
        if (Double.isNaN(f.pledgedPct)) {
            return t(ta, "I couldn't get the promoter pledge data for " + name + " just now.", name + " இன் புரமோட்டர் அடமானத் தகவல் இப்போது கிடைக்கவில்லை.");
        }
        String when = f.pledgeDate == null ? "" : t(ta, " as of " + monthYear(f.pledgeDate, false), " (" + monthYear(f.pledgeDate, true) + " நிலவரம்)");
        if (f.pledgedPct < 0.005) {
            return t(ta, "None of the promoters' shares in " + name + " are pledged" + when + ".", name + " இல் புரமோட்டர் பங்குகள் எதுவும் அடமானத்தில் இல்லை" + when + ".");
        }
        String level = f.pledgedPct < 10 ? t(ta, "a small part", "சிறிய பகுதி") : f.pledgedPct < 40 ? t(ta, "a sizeable part", "கணிசமான பகுதி") : t(ta, "a large part", "பெரிய பகுதி");
        return t(ta, one(f.pledgedPct) + " percent of the promoters' shares in " + name + " are pledged" + when + ", " + level + " of their holding.",
                name + " இல் புரமோட்டர் பங்குகளில் " + one(f.pledgedPct) + " சதவீதம் அடமானத்தில் உள்ளது" + when + ", அவர்கள் பங்கில் " + level + ".");
    }

    // ------------------------------------------------------------------ single numbers

    public static String marketCap(Fund f, String name, boolean ta) {
        if (Double.isNaN(f.marketCap)) return t(ta, "I couldn't get the market value of " + name + " just now.", name + " இன் சந்தை மதிப்பு இப்போது கிடைக்கவில்லை.");
        double cr = f.marketCap / 1e7;
        String size = cr >= 100_000 ? t(ta, "a large company", "பெரிய நிறுவனம்") : cr >= 30_000 ? t(ta, "a mid-sized company", "நடுத்தர நிறுவனம்") : t(ta, "a smaller company", "சிறிய நிறுவனம்");
        return t(ta, name + " has a market value of about " + crore(f.marketCap, false) + ". Roughly, that makes it " + size + " by Indian standards.",
                name + " இன் சந்தை மதிப்பு சுமார் " + crore(f.marketCap, true) + ". இந்திய அளவில் இது தோராயமாக " + size + ".");
    }

    public static String pe(Fund f, String name, boolean ta) {
        return valuation(f, name, ta, true);
    }

    /** "Is TCS expensive?": the facts that bear on it, and no verdict on buying. */
    public static String expensive(Fund f, String name, Quote q, LocalDate today, boolean ta) {
        StringBuilder sb = new StringBuilder(valuation(f, name, ta, true));
        double[] g = quarterGrowth(f);
        if (!Double.isNaN(f.pe) && g != null && !Double.isNaN(g[0])) {
            sb.append(' ').append(t(ta, "For context, its latest quarter profit is " + upDown(g[0], false) + (g[1] == 1 ? " on a year ago" : " on the quarter before") + ".",
                    "சூழலுக்காக, கடைசி காலாண்டு லாபம் " + upDown(g[0], true) + "."));
        }
        if (q != null && !q.index && !Double.isNaN(q.high52) && q.high52 > 0) {
            double below = (q.high52 - q.price) / q.high52 * 100;
            if (below >= 3) sb.append(' ').append(t(ta, "The price is " + InvestText.pct(below, false) + " below its 52-week high.", "விலை 52 வார உச்சத்தைவிட " + InvestText.pct(below, true) + " குறைவு."));
        }
        sb.append(' ').append(t(ta, "Whether that is cheap or expensive depends on how fast it grows, so treat it as a fact, not a call.",
                "இது மலிவா விலை அதிகமா என்பது வளர்ச்சி வேகத்தைப் பொறுத்தது; இதை ஒரு தகவலாகப் பாருங்கள், பரிந்துரையாக அல்ல."));
        return sb.toString();
    }

    /** "eps", "pb" or "roe". */
    public static String metric(Fund f, String name, String which, Quote q, LocalDate today, boolean ta) {
        switch (which) {
            case "eps": {
                Fund.Point p = f.aEps.last();
                Fund.Point tq = f.qEps.last();
                if (p == null && Double.isNaN(f.pe)) break;
                StringBuilder sb = new StringBuilder();
                if (p != null && p.currency.equals("INR")) {
                    sb.append(t(ta, "Earnings per share of " + name + " " + yearEnded(p.date, false) + " was " + InvestText.rupees(p.value, false) + ".",
                            yearEnded(p.date, true) + " " + name + " இன் ஒரு பங்கு வருவாய் " + InvestText.rupees(p.value, true) + "."));
                } else if (p != null && p.currency.equals("USD")) {
                    sb.append(t(ta, name + " reports in dollars: earnings per share " + yearEnded(p.date, false) + " was " + two(p.value) + " dollars.",
                            name + " டாலரில் அறிக்கை தருகிறது: " + yearEnded(p.date, true) + " ஒரு பங்கு வருவாய் " + two(p.value) + " டாலர்."));
                }
                if (q != null && !Double.isNaN(f.pe) && !q.index) {
                    sb.append(sb.length() == 0 ? "" : " ").append(t(ta, "From the price and the P/E, the last twelve months' earnings are about " + InvestText.rupees(q.price / f.pe, false) + " a share.",
                            "விலை மற்றும் P/E இலிருந்து கடந்த பன்னிரண்டு மாத வருவாய் சுமார் " + InvestText.rupees(q.price / f.pe, true) + " ஒரு பங்குக்கு."));
                }
                if (tq != null && sb.length() == 0 && tq.currency.equals("INR")) {
                    sb.append(t(ta, "Earnings per share " + quarterEnded(tq.date, false) + " were " + InvestText.rupees(tq.value, false) + ".",
                            quarterEnded(tq.date, true) + " ஒரு பங்கு வருவாய் " + InvestText.rupees(tq.value, true) + "."));
                }
                if (sb.length() > 0) return sb.toString();
                break;
            }
            case "pb": {
                if (Double.isNaN(f.pb)) break;
                String s = t(ta, name + " trades at " + one(f.pb) + " times its book value, so you pay " + one(f.pb) + " rupees for each rupee of net assets.",
                        name + " புத்தக மதிப்பைப் போல " + one(f.pb) + " மடங்கில் வர்த்தகம் ஆகிறது; நிகரச் சொத்தில் ஒரு ரூபாய்க்கு " + one(f.pb) + " ரூபாய் கொடுக்கிறீர்கள்.");
                if (q != null && !q.index) {
                    s += t(ta, " That is a book value of about " + InvestText.rupees(q.price / f.pb, false) + " a share.", " அதாவது ஒரு பங்கின் புத்தக மதிப்பு சுமார் " + InvestText.rupees(q.price / f.pb, true) + ".");
                }
                if (!Double.isNaN(f.benchmarkPb)) {
                    s += t(ta, " The " + FundParsers.indexName(f.benchmarkIndex, false) + " is at " + one(f.benchmarkPb) + ".", " " + FundParsers.indexName(f.benchmarkIndex, true) + " " + one(f.benchmarkPb) + ".");
                }
                return s;
            }
            case "roe": {
                double roe = f.roe();
                if (Double.isNaN(roe)) break;
                Fund.Point a = f.aProfit.last();
                return t(ta, name + " earned about " + one(roe) + " percent on its shareholders' funds " + yearEnded(a.date, false)
                                + " (net profit divided by equity at the year end, so only a rough figure).",
                        yearEnded(a.date, true) + " " + name + " பங்குதாரர் நிதியில் சுமார் " + one(roe) + " சதவீதம் ஈட்டியது (நிகர லாபம் / ஆண்டு இறுதி நிதி; தோராயம் மட்டுமே).");
            }
            default:
                break;
        }
        return t(ta, "I couldn't get that figure for " + name + " just now.", name + " க்கு அந்த எண் இப்போது கிடைக்கவில்லை.");
    }

    // ------------------------------------------------------------------ price context, summary, detail

    /** "TCS is at 2,408 rupees, 28 percent below its 52-week high." */
    public static String priceContext(String name, Quote q, boolean ta) {
        if (q == null || q.index || Double.isNaN(q.price)) return null;
        String at = InvestText.rupees(q.price, ta);
        String s = t(ta, name + " is at " + at, name + " இப்போது " + at);
        if (!Double.isNaN(q.high52) && q.high52 > 0 && !Double.isNaN(q.low52)) {
            double below = (q.high52 - q.price) / q.high52 * 100;
            double above = q.low52 > 0 ? (q.price - q.low52) / q.low52 * 100 : Double.NaN;
            if (below >= 3) s += t(ta, ", " + InvestText.pct(below, false) + " below its 52-week high.", ", 52 வார உச்சத்தைவிட " + InvestText.pct(below, true) + " குறைவு.");
            else if (!Double.isNaN(above) && above < 10) s += t(ta, ", near its 52-week low.", ", 52 வார குறைந்தபட்சத்துக்கு அருகில்.");
            else s += t(ta, ", near its 52-week high.", ", 52 வார உச்சத்துக்கு அருகில்.");
        } else {
            s += ".";
        }
        return s;
    }

    private static String shortProfit(Fund f, String name, LocalDate today, boolean ta) {
        return profit(f, name, today, ta, false);
    }

    /** The four or five spoken sentences of "analyse TCS". */
    public static String summary(Fund f, String name, Quote q, LocalDate today, boolean ta) {
        List<String> out = new ArrayList<>();
        String p = priceContext(name, q, ta);
        if (p != null) out.add(p);
        out.add(valuation(f, name, ta, false));
        out.add(shortProfit(f, name, today, ta));
        out.add(debt(f, name, ta, false));
        out.add(holders(f, name, ta, false));
        return String.join(" ", out);
    }

    /** The longer text for the notification and the screen. */
    public static String detail(Fund f, String name, Quote q, LocalDate today, boolean ta) {
        List<String> out = new ArrayList<>();
        String p = priceContext(name, q, ta);
        if (p != null) out.add(p);
        if (f.industry != null && !f.industry.isEmpty()) out.add(t(ta, "Business: " + f.industry + ".", "தொழில்: " + f.industry + "."));
        if (!Double.isNaN(f.marketCap)) out.add(marketCap(f, name, ta));
        out.add(t(ta, "VALUATION: ", "மதிப்பீடு: ") + valuation(f, name, ta, true));
        out.add(t(ta, "PROFIT: ", "லாபம்: ") + profit(f, name, today, ta, true));
        double roe = f.roe();
        if (!Double.isNaN(roe)) out.add(metric(f, name, "roe", q, today, ta));
        out.add(t(ta, "DEBT: ", "கடன்: ") + debt(f, name, ta, true));
        out.add(t(ta, "HOLDERS: ", "பங்குதாரர்: ") + holders(f, name, ta, true));
        if (!Double.isNaN(f.pledgedPct) || f.holders != null) out.add(pledge(f, name, ta));
        String miss = missing(f, ta);
        if (miss != null) out.add(miss);
        out.add(t(ta, "Sources: Yahoo Finance and NSE, free public data; facts only, not advice.", "ஆதாரம்: Yahoo Finance மற்றும் NSE இலவசப் பொதுத் தகவல்; தகவல் மட்டுமே, ஆலோசனை அல்ல."));
        return String.join("\n\n", out);
    }

    /** One sentence naming what could not be fetched, or null. */
    public static String missing(Fund f, boolean ta) {
        if (f.missing.isEmpty()) return null;
        List<String> names = new ArrayList<>();
        for (String m : f.missing) {
            switch (m) {
                case "ratios": names.add(t(ta, "price ratios and results", "விலை விகிதங்களும் முடிவுகளும்")); break;
                case "holdings": names.add(t(ta, "shareholding", "பங்குதாரர் விவரம்")); break;
                case "pledge": names.add(t(ta, "promoter pledge", "புரமோட்டர் அடமானம்")); break;
                case "sector": names.add(t(ta, "sector P/E", "துறை P/E")); break;
                default: names.add(m);
            }
        }
        return t(ta, "I couldn't get: " + InvestText.join(names, false) + ".", "கிடைக்காதவை: " + InvestText.join(names, true) + ".");
    }

    // ------------------------------------------------------------------ compare

    private static String peWord(Fund f, boolean ta) {
        return Double.isNaN(f.pe) ? t(ta, "no P/E", "P/E இல்லை") : one(f.pe);
    }

    private static String growthWord(Fund f, boolean ta) {
        double[] g = quarterGrowth(f);
        if (g == null) return t(ta, "no quarterly figure", "காலாண்டுத் தகவல் இல்லை");
        if (Double.isNaN(g[0])) return t(ta, "swung from a loss", "நஷ்டத்திலிருந்து மாற்றம்");
        String s = upDown(g[0], ta);
        return g[1] == 1 ? s : s + t(ta, " on the quarter before", " முந்தைய காலாண்டைவிட");
    }

    private static String debtWordShort(Fund f, boolean ta) {
        if (f.isFinancial()) return t(ta, "n/a (a lender)", "பொருந்தாது (கடன் வழங்குநர்)");
        double de = f.debtToEquity();
        return Double.isNaN(de) ? t(ta, "no data", "தகவல் இல்லை") : two(de) + " (" + debtWord(de, ta) + ")";
    }

    /** Side by side on valuation, profit, debt and holders. */
    public static String compare(Fund a, String an, Fund b, String bn, boolean ta) {
        List<String> out = new ArrayList<>();
        String va = peWord(a, ta), vb = peWord(b, ta);
        String line = t(ta, "Valuation: " + an + " has a P/E of " + va + " and " + bn + " " + vb + ".", "மதிப்பீடு: " + an + " P/E " + va + ", " + bn + " P/E " + vb + ".");
        if (!Double.isNaN(a.pe) && !Double.isNaN(b.pe) && Math.abs(a.pe - b.pe) / Math.max(a.pe, b.pe) > 0.05) {
            String cheaper = a.pe < b.pe ? an : bn;
            line += t(ta, " So " + cheaper + " is the cheaper of the two on that measure.", " எனவே அந்த அளவீட்டில் " + cheaper + " மலிவானது.");
        }
        if (!Double.isNaN(a.benchmarkPe) && !Double.isNaN(b.benchmarkPe) && a.benchmarkIndex.equals(b.benchmarkIndex)) {
            line += t(ta, " Their sector is at " + one(a.benchmarkPe) + ".", " துறை P/E " + one(a.benchmarkPe) + ".");
        }
        out.add(line);
        out.add(t(ta, "Profit, latest quarter: " + an + " " + growthWord(a, false) + "; " + bn + " " + growthWord(b, false) + ".",
                "லாபம், கடைசி காலாண்டு: " + an + " " + growthWord(a, true) + "; " + bn + " " + growthWord(b, true) + "."));
        out.add(t(ta, "Debt to equity: " + an + " " + debtWordShort(a, false) + "; " + bn + " " + debtWordShort(b, false) + ".",
                "கடன்-பங்கு விகிதம்: " + an + " " + debtWordShort(a, true) + "; " + bn + " " + debtWordShort(b, true) + "."));
        out.add(t(ta, "Holders: " + holdersShort(a, an, false) + "; " + holdersShort(b, bn, false) + ".",
                "பங்குதாரர்: " + holdersShort(a, an, true) + "; " + holdersShort(b, bn, true) + "."));
        return String.join(" ", out);
    }

    private static String holdersShort(Fund f, String name, boolean ta) {
        if (!hasHolding(f)) return t(ta, name + ": no data", name + ": தகவல் இல்லை");
        double p = promoterNow(f);
        List<String> parts = new ArrayList<>();
        if (!Double.isNaN(p)) parts.add(p < 0.05 ? t(ta, "no promoter", "புரமோட்டர் இல்லை") : t(ta, "promoters " + one(p), "புரமோட்டர் " + one(p)));
        if (f.holders != null && !Double.isNaN(f.holders.fii)) parts.add(t(ta, "foreign " + one(f.holders.fii), "வெளிநாட்டு " + one(f.holders.fii)));
        if (f.holders != null && !Double.isNaN(f.holders.dii)) parts.add(t(ta, "domestic " + one(f.holders.dii), "உள்நாட்டு " + one(f.holders.dii)));
        return name + " " + String.join(", ", parts) + t(ta, " percent", " சதவீதம்");
    }

    // ------------------------------------------------------------------ portfolio

    /** One company's line in the portfolio ranking. */
    public static final class Row {
        public final String name;
        public final Fund fund;

        public Row(String name, Fund fund) {
            this.name = name;
            this.fund = fund;
        }
    }

    /** Ranked by P/E: the dearest three and the cheapest two spoken, the whole table in the detail. */
    public static String[] portfolio(List<Row> rows, int notFetched, boolean profitToo, boolean ta) {
        List<Row> withPe = new ArrayList<>();
        List<String> noPe = new ArrayList<>();
        for (Row r : rows) {
            if (!Double.isNaN(r.fund.pe)) withPe.add(r);
            else noPe.add(r.name);
        }
        withPe.sort((x, y) -> Double.compare(y.fund.pe, x.fund.pe));
        StringBuilder say = new StringBuilder(), full = new StringBuilder();
        if (withPe.isEmpty()) {
            String s = t(ta, "I couldn't get a P/E for any of your " + rows.size() + " stocks just now.", "உங்கள் " + rows.size() + " பங்குகளில் எதற்கும் P/E இப்போது கிடைக்கவில்லை.");
            return new String[] {s, s};
        }
        List<String> top = new ArrayList<>(), low = new ArrayList<>();
        for (int i = 0; i < Math.min(3, withPe.size()); i++) top.add(withPe.get(i).name + " " + one(withPe.get(i).fund.pe));
        for (int i = withPe.size() - 1; i >= Math.max(3, withPe.size() - 2) && i >= 0; i--) low.add(withPe.get(i).name + " " + one(withPe.get(i).fund.pe));
        say.append(t(ta, "By P/E, the most expensive of your " + rows.size() + " stocks are " + InvestText.join(top, false) + ".",
                "உங்கள் " + rows.size() + " பங்குகளில் P/E படி விலை அதிகமானவை " + InvestText.join(top, true) + "."));
        if (!low.isEmpty()) say.append(' ').append(t(ta, "The cheapest are " + InvestText.join(low, false) + ".", "மலிவானவை " + InvestText.join(low, true) + "."));
        if (!noPe.isEmpty()) {
            say.append(' ').append(t(ta, "No P/E for " + InvestText.join(noPe, false) + ", which may be making losses.", InvestText.join(noPe, true) + " க்கு P/E இல்லை, நஷ்டத்தில் இருக்கலாம்."));
        }
        if (profitToo) {
            List<String> up = new ArrayList<>(), down = new ArrayList<>();
            for (Row r : rows) {
                double[] g = quarterGrowth(r.fund);
                if (g == null || Double.isNaN(g[0])) continue;
                if (g[0] >= 0.5) up.add(r.name);
                else if (g[0] <= -0.5) down.add(r.name);
            }
            if (!up.isEmpty()) say.append(' ').append(t(ta, "Latest quarter profit is up in " + InvestText.join(up, false) + ".", "கடைசி காலாண்டு லாபம் உயர்ந்தவை: " + InvestText.join(up, true) + "."));
            if (!down.isEmpty()) say.append(' ').append(t(ta, "It is down in " + InvestText.join(down, false) + ".", "சரிந்தவை: " + InvestText.join(down, true) + "."));
        }
        if (notFetched > 0) say.append(' ').append(t(ta, "I couldn't reach the data for " + notFetched + " of them.", "அவற்றில் " + notFetched + " க்கு தகவல் கிடைக்கவில்லை."));
        for (Row r : withPe) {
            double[] g = quarterGrowth(r.fund);
            full.append(r.name).append(": P/E ").append(one(r.fund.pe));
            if (!Double.isNaN(r.fund.benchmarkPe)) full.append(t(ta, " (sector ", " (துறை ")).append(one(r.fund.benchmarkPe)).append(')');
            if (g != null && !Double.isNaN(g[0])) full.append(t(ta, ", latest quarter profit ", ", கடைசி காலாண்டு லாபம் ")).append(upDown(g[0], ta));
            full.append('\n');
        }
        for (String n : noPe) full.append(n).append(t(ta, ": no P/E\n", ": P/E இல்லை\n"));
        return new String[] {say.toString(), full.toString().trim()};
    }

    // ------------------------------------------------------------------ shared lines

    public static String offline(boolean ta) {
        return InvestText.offline(ta);
    }

    public static String noData(String name, boolean ta) {
        return t(ta, "I couldn't get any fundamentals for " + name + ". It may be too small or newly listed for the free sources, or the connection failed.",
                name + " க்கு அடிப்படைத் தகவல் எதுவும் கிடைக்கவில்லை. இலவச ஆதாரங்களில் இல்லாத சிறிய அல்லது புதிய பங்காக இருக்கலாம், அல்லது இணைப்பு தோல்வி.");
    }

    public static String emptyList(boolean ta) {
        return t(ta, "You have no stocks in your portfolio or watchlist yet. Say, for example, add Infosys to my watchlist.",
                "உங்கள் போர்ட்ஃபோலியோ அல்லது கண்காணிப்புப் பட்டியலில் பங்குகள் இல்லை. உதாரணமாக, இன்ஃபோசிஸை என் வாட்ச்லிஸ்டில் சேர் என்று சொல்லுங்கள்.");
    }

    public static String notifyHint(boolean ta) {
        return t(ta, "The full details are in a notification.", "முழு விவரம் அறிவிப்பில் உள்ளது.");
    }
}
