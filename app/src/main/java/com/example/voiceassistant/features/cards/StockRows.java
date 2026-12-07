package com.example.voiceassistant.features.cards;

import com.example.voiceassistant.features.fundamentals.Fund;
import com.example.voiceassistant.features.invest.DividendEvent;
import com.example.voiceassistant.features.invest.Portfolio;
import com.example.voiceassistant.features.invest.Quote;
import com.example.voiceassistant.features.money.Rupees;
import com.example.voiceassistant.features.trader.PriceAlert;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Turns stock data into the label/value rows of each card section; pure, Tamil labels when asked. Missing numbers are skipped. */
public final class StockRows {
    private StockRows() {}

    static String t(boolean ta, String en, String tamil) {
        return ta ? tamil : en;
    }

    public static String notAvailable(boolean ta) {
        return t(ta, "Not available", "கிடைக்கவில்லை");
    }

    public static String loading(boolean ta) {
        return t(ta, "Loading...", "ஏற்றுகிறேன்...");
    }

    public static String footer(boolean ta) {
        return t(ta, "Information, not investment advice.", "இது தகவல் மட்டுமே, முதலீட்டு ஆலோசனை அல்ல.");
    }

    public static String heading(StockCardModel.Section s, boolean ta) {
        switch (s) {
            case PRICE: return t(ta, "Price", "விலை");
            case VALUATION: return t(ta, "Valuation", "மதிப்பீடு");
            case RESULTS: return t(ta, "Results", "முடிவுகள்");
            case DEBT: return t(ta, "Debt", "கடன்");
            case HOLDERS: return t(ta, "Holders", "பங்குதாரர்கள்");
            case DIVIDENDS: return t(ta, "Dividends", "டிவிடெண்ட்");
            case POSITION: return t(ta, "Your position", "உங்கள் நிலை");
            default: return t(ta, "Latest news", "சமீபத்திய செய்திகள்");
        }
    }

    // ------------------------------------------------------------------ number formats

    /** 3512.4 -> "₹3,512"; 283.7 -> "₹283.70". */
    public static String rupees(double v) {
        if (Double.isNaN(v)) return null;
        String s = Rupees.format(Math.abs(v) >= 1000 ? Math.round(v) : Math.round(v * 100) / 100.0);
        return (v < 0 ? "-" : "") + "₹" + s;
    }

    /** "+1.2%" / "-0.4%". */
    public static String pct(double p) {
        if (Double.isNaN(p)) return null;
        double a = Math.round(p * 10) / 10.0;
        return (a > 0 ? "+" : "") + String.format(Locale.ROOT, "%.1f", a) + "%";
    }

    /** Plain percentage without a sign: "71.8%". */
    static String share(double p) {
        return Double.isNaN(p) ? null : String.format(Locale.ROOT, "%.1f", p) + "%";
    }

    static String one(double v) {
        return String.format(Locale.ROOT, "%.1f", v);
    }

    static String two(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    /** Rupee amounts reported in crores: "13,884 cr", "1.4 lakh cr". */
    static String crore(double rupees, boolean ta) {
        double cr = Math.abs(rupees) / 1e7;
        String sign = rupees < 0 ? "-" : "";
        String cru = t(ta, " cr", " கோடி");
        if (cr >= 100_000) return sign + "₹" + one(cr / 100_000) + t(ta, " lakh cr", " லட்சம் கோடி");
        if (cr >= 1) return sign + "₹" + Rupees.format(Math.round(cr)) + cru;
        return sign + "₹" + Rupees.format(Math.round(Math.abs(rupees) / 1e5)) + t(ta, " lakh", " லட்சம்");
    }

    static String money(Fund.Point p, boolean ta) {
        if (p == null) return null;
        if (p.currency.equals("INR")) return crore(p.value, ta);
        if (p.currency.equals("USD")) {
            double a = Math.abs(p.value);
            String sign = p.value < 0 ? "-" : "";
            if (a >= 1e9) return sign + "$" + one(a / 1e9) + t(ta, " billion", " பில்லியன்");
            return sign + "$" + Rupees.format(Math.round(a / 1e6)) + t(ta, " million", " மில்லியன்");
        }
        return null;
    }

    static String month(LocalDate d, boolean ta) {
        if (d == null) return "";
        return d.getMonth().getDisplayName(TextStyle.SHORT, ta ? new Locale("ta", "IN") : Locale.ENGLISH) + " " + d.getYear();
    }

    static String day(LocalDate d, boolean ta) {
        if (d == null) return "";
        return d.getDayOfMonth() + " " + d.getMonth().getDisplayName(TextStyle.SHORT, ta ? new Locale("ta", "IN") : Locale.ENGLISH) + " " + d.getYear();
    }

    private static void add(List<String[]> out, String label, String value) {
        if (value != null && !value.isEmpty()) out.add(new String[] {label, value});
    }

    private static String signedMoney(double v) {
        if (Double.isNaN(v)) return null;
        return (v > 0 ? "+" : v < 0 ? "-" : "") + rupees(Math.abs(v));
    }

    // ------------------------------------------------------------------ sections

    /** Price, day change, day range, 52-week range and position, 1-month and 1-year change. */
    public static List<String[]> price(Quote q, LocalDate today, boolean ta) {
        List<String[]> r = new ArrayList<>();
        if (q == null) return r;
        boolean stale = q.day != null && today != null && q.day.isBefore(today);
        add(r, stale ? t(ta, "Last close (" + day(q.day, false) + ")", "கடைசி முடிவு (" + day(q.day, true) + ")") : t(ta, "Price", "விலை"), rupees(q.price));
        if (!Double.isNaN(q.prevClose)) {
            add(r, t(ta, "Day change", "இன்றைய மாற்றம்"), signedMoney(q.dayChange()) + " (" + pct(q.dayPct()) + ")");
        }
        if (!Double.isNaN(q.dayLow) && !Double.isNaN(q.dayHigh)) {
            add(r, t(ta, "Day range", "இன்றைய வரம்பு"), rupees(q.dayLow) + " - " + rupees(q.dayHigh));
        }
        if (!Double.isNaN(q.low52) && !Double.isNaN(q.high52)) {
            add(r, t(ta, "52-week range", "52 வார வரம்பு"), rupees(q.low52) + " - " + rupees(q.high52));
            double pos = q.position();
            if (!Double.isNaN(pos)) {
                add(r, t(ta, "Position in range", "வரம்பில் நிலை"), Math.round(pos * 100) + t(ta, "% of the way up", "% உயரத்தில்"));
            }
        }
        add(r, t(ta, "1 month", "1 மாதம்"), pct(q.monthPct()));
        add(r, t(ta, "1 year", "1 ஆண்டு"), pct(q.yearPct()));
        return r;
    }

    /** P/E against the sector's index, P/B, forward P/E, EPS, market cap. */
    public static List<String[]> valuation(Fund f, boolean ta) {
        List<String[]> r = new ArrayList<>();
        if (f == null) return r;
        if (!Double.isNaN(f.pe)) {
            String v = one(f.pe);
            if (!Double.isNaN(f.benchmarkPe) && !f.benchmarkIndex.isEmpty()) v += "  (" + f.benchmarkIndex + " " + one(f.benchmarkPe) + ")";
            add(r, t(ta, "P/E", "P/E"), v);
        }
        if (!Double.isNaN(f.pb)) {
            String v = two(f.pb);
            if (!Double.isNaN(f.benchmarkPb) && !f.benchmarkIndex.isEmpty()) v += "  (" + f.benchmarkIndex + " " + two(f.benchmarkPb) + ")";
            add(r, t(ta, "P/B", "P/B"), v);
        }
        if (!Double.isNaN(f.forwardPe)) add(r, t(ta, "Forward P/E", "முன்னோக்கு P/E"), one(f.forwardPe));
        Fund.Point eps = f.aEps.last();
        if (eps != null && (eps.currency.equals("INR") || eps.currency.isEmpty())) {
            add(r, t(ta, "EPS (year to " + month(eps.date, false) + ")", "EPS (" + month(eps.date, true) + " வரை)"), "₹" + two(eps.value));
        }
        if (!Double.isNaN(f.marketCap)) add(r, t(ta, "Market cap", "சந்தை மதிப்பு"), crore(f.marketCap, ta));
        if (!f.sector.isEmpty()) add(r, t(ta, "Sector", "துறை"), f.sector);
        return r;
    }

    /** Latest quarter revenue, profit and growth, yearly direction and the next results date. */
    public static List<String[]> results(Fund f, LocalDate nextResults, boolean ta) {
        List<String[]> r = new ArrayList<>();
        if (f != null) {
            Fund.Point p = f.qProfit.last();
            Fund.Point rev = p == null ? f.qRevenue.last() : f.qRevenue.near(p.date);
            if (p != null || rev != null) {
                LocalDate d = p != null ? p.date : rev.date;
                add(r, t(ta, "Quarter ended", "காலாண்டு முடிவு"), month(d, ta));
                add(r, t(ta, "Revenue", "வருவாய்"), money(rev, ta));
                add(r, t(ta, "Net profit", "நிகர லாபம்"), money(p, ta));
                if (p != null) {
                    Fund.Point y = f.qProfit.near(p.date.minusYears(1));
                    if (y != null && y != p && !Double.isNaN(Fund.growth(y.value, p.value))) {
                        add(r, t(ta, "Profit vs year ago", "லாபம் (கடந்த ஆண்டு ஒப்பீடு)"), pct(Fund.growth(y.value, p.value)));
                    } else if (f.qProfit.previous() != null && !Double.isNaN(Fund.growth(f.qProfit.previous().value, p.value))) {
                        add(r, t(ta, "Profit vs last quarter", "லாபம் (முந்தைய காலாண்டு ஒப்பீடு)"), pct(Fund.growth(f.qProfit.previous().value, p.value)));
                    }
                }
            }
            int dir = f.yearlyProfitDirection();
            if (!f.aProfit.isEmpty()) {
                add(r, t(ta, "Yearly profit", "ஆண்டு லாபம்"), dir > 0 ? t(ta, "rising", "உயர்கிறது") : dir < 0 ? t(ta, "falling", "குறைகிறது") : t(ta, "mixed", "கலவையாக"));
            }
        }
        if (nextResults != null) add(r, t(ta, "Next results", "அடுத்த முடிவுகள்"), day(nextResults, ta));
        return r;
    }

    /** Debt to equity, interest cover, total borrowings; a lender gets a plain note instead of a ratio. */
    public static List<String[]> debt(Fund f, boolean ta) {
        List<String[]> r = new ArrayList<>();
        if (f == null) return r;
        if (f.isFinancial()) {
            add(r, t(ta, "Debt ratio", "கடன் விகிதம்"), t(ta, "not meaningful for a lender", "கடன் வழங்கும் நிறுவனத்துக்குப் பொருந்தாது"));
            return r;
        }
        double de = f.debtToEquity();
        if (!Double.isNaN(de)) add(r, t(ta, "Debt / equity", "கடன் / பங்கு மூலதனம்"), two(de) + "x");
        double ic = f.interestCover();
        if (!Double.isNaN(ic)) add(r, t(ta, "Interest cover", "வட்டி ஈடு"), one(ic) + "x");
        Fund.Point d = f.qDebt.last() != null ? f.qDebt.last() : f.aDebt.last();
        add(r, t(ta, "Total borrowings", "மொத்தக் கடன்"), money(d, ta));
        return r;
    }

    /** Promoter, FII, DII, mutual funds with the change since the quarter before, and the pledge. */
    public static List<String[]> holders(Fund f, boolean ta) {
        List<String[]> r = new ArrayList<>();
        if (f == null) return r;
        double prom = Double.NaN, promBefore = Double.NaN;
        LocalDate date = null;
        if (!f.promoterHistory.isEmpty()) {
            prom = f.promoterHistory.get(0)[0];
            if (f.promoterHistory.size() > 1) promBefore = f.promoterHistory.get(1)[0];
            if (!f.promoterDates.isEmpty()) date = f.promoterDates.get(0);
        }
        if (Double.isNaN(prom) && f.holders != null) prom = f.holders.promoter;
        if (f.holders != null) {
            if (f.holdersBefore != null && Double.isNaN(promBefore)) promBefore = f.holdersBefore.promoter;
            if (date == null) date = f.holders.date;
        }
        if (!Double.isNaN(prom) && prom < 0.05) {
            add(r, t(ta, "Promoters", "புரமோட்டர்கள்"), t(ta, "none (widely held)", "இல்லை"));
        } else {
            add(r, t(ta, "Promoters", "புரமோட்டர்கள்"), withChange(prom, promBefore, ta));
        }
        if (f.holders != null) {
            Fund.Holders b = f.holdersBefore;
            add(r, t(ta, "Foreign (FII)", "வெளிநாட்டு (FII)"), withChange(f.holders.fii, b == null ? Double.NaN : b.fii, ta));
            add(r, t(ta, "Domestic (DII)", "உள்நாட்டு (DII)"), withChange(f.holders.dii, b == null ? Double.NaN : b.dii, ta));
            add(r, t(ta, "Mutual funds", "மியூச்சுவல் ஃபண்ட்"), withChange(f.holders.mutualFunds, b == null ? Double.NaN : b.mutualFunds, ta));
        }
        if (!Double.isNaN(f.pledgedPct) && (Double.isNaN(prom) || prom >= 0.05)) {
            add(r, t(ta, "Promoter pledge", "புரமோட்டர் அடமானம்"), f.pledgedPct <= 0 ? t(ta, "none", "இல்லை") : share(f.pledgedPct) + t(ta, " of their shares", " அவர்கள் பங்குகளில்"));
        }
        if (!r.isEmpty() && date != null) add(r, t(ta, "As of", "நிலவரம்"), month(date, ta));
        return r;
    }

    /** "71.8% (unchanged)" / "9.0% (down 0.1)". */
    static String withChange(double now, double before, boolean ta) {
        if (Double.isNaN(now)) return null;
        String s = share(now);
        if (Double.isNaN(before)) return s;
        double d = Math.round((now - before) * 10) / 10.0;
        if (d == 0) return s + t(ta, " (unchanged)", " (மாற்றமில்லை)");
        return s + (d > 0 ? t(ta, " (up " + one(d) + ")", " (" + one(d) + " உயர்வு)") : t(ta, " (down " + one(-d) + ")", " (" + one(-d) + " சரிவு)"));
    }

    /** Last dividend, trailing yield and the next ex-date when one is declared. */
    public static List<String[]> dividends(Quote q, DividendEvent next, LocalDate today, boolean ta) {
        List<String[]> r = new ArrayList<>();
        if (q != null) {
            Quote.Dividend last = q.lastDividend();
            if (last != null) add(r, t(ta, "Last dividend", "கடைசி டிவிடெண்ட்"), rupees(last.amount) + t(ta, " (ex " + day(last.exDate, false) + ")", " (" + day(last.exDate, true) + ")"));
            double y = q.yieldPct(today);
            if (last != null && y > 0) add(r, t(ta, "Yield (12 months)", "வருமானம் (12 மாதம்)"), share(y));
        }
        if (next != null) {
            add(r, t(ta, "Next ex-date", "அடுத்த எக்ஸ்-தேதி"), day(next.exDate, ta) + (next.amount > 0 ? "  " + rupees(next.amount) : ""));
        } else if (q != null && q.lastDividend() != null) {
            add(r, t(ta, "Next ex-date", "அடுத்த எக்ஸ்-தேதி"), t(ta, "none declared", "அறிவிக்கப்படவில்லை"));
        }
        return r;
    }

    /** Holding, value, P&amp;L, day change, price alerts and watchlist; empty when the user has none of these. */
    public static List<String[]> position(Portfolio.Holding h, Quote q, List<PriceAlert> alerts, boolean onWatchlist, boolean ta) {
        List<String[]> r = new ArrayList<>();
        if (h != null) {
            add(r, t(ta, "Holding", "வைத்திருப்பது"), (h.quantity == Math.rint(h.quantity) ? Long.toString((long) h.quantity) : two(h.quantity)) + t(ta, " shares", " பங்குகள்"));
            add(r, t(ta, "Average cost", "சராசரி விலை"), rupees(h.cost));
            add(r, t(ta, "Invested", "முதலீடு"), rupees(h.quantity * h.cost));
            if (q != null) {
                double value = h.quantity * q.price;
                double gain = value - h.quantity * h.cost;
                add(r, t(ta, "Value now", "இப்போதைய மதிப்பு"), rupees(value));
                String gp = h.cost > 0 ? " (" + pct((q.price - h.cost) / h.cost * 100) + ")" : "";
                add(r, t(ta, "Profit / loss", "லாபம் / நஷ்டம்"), signedMoney(gain) + gp);
                if (!Double.isNaN(q.prevClose)) add(r, t(ta, "Today", "இன்று"), signedMoney(h.quantity * (q.price - q.prevClose)));
            }
        }
        if (alerts != null) {
            for (PriceAlert a : alerts) add(r, t(ta, "Alert", "அலர்ட்"), a.describe(ta).replaceFirst("^" + java.util.regex.Pattern.quote(a.stock.name) + " ", ""));
        }
        if (onWatchlist) add(r, t(ta, "Watchlist", "கண்காணிப்புப் பட்டியல்"), t(ta, "on your watchlist", "உங்கள் பட்டியலில் உள்ளது"));
        return r;
    }

    public static List<String[]> news(List<String> headlines) {
        List<String[]> r = new ArrayList<>();
        if (headlines == null) return r;
        int n = 0;
        for (String h : headlines) {
            if (h == null || h.trim().isEmpty() || n >= 4) continue;
            n++;
            r.add(new String[] {Integer.toString(n), h.trim()});
        }
        return r;
    }
}
