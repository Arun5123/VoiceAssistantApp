package com.example.voiceassistant.features.fundamentals;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Everything known about one company's fundamentals, as the keyless sources gave it (see {@link FundParsers}).
 * Fields a source could not give stay NaN / null / empty: nothing is guessed. Pure Java.
 */
public final class Fund {
    /** One reported number with the period it belongs to. */
    public static final class Point {
        public final LocalDate date;
        public final double value;
        public final String currency;

        public Point(LocalDate date, double value, String currency) {
            this.date = date;
            this.value = value;
            this.currency = currency == null ? "" : currency;
        }
    }

    /** Reported numbers, oldest first. */
    public static final class Series {
        public final List<Point> points = new ArrayList<>();

        public boolean isEmpty() {
            return points.isEmpty();
        }

        public Point last() {
            return points.isEmpty() ? null : points.get(points.size() - 1);
        }

        /** The point whose period ended within 20 days of {@code date}, or null. */
        public Point near(LocalDate date) {
            for (Point p : points) if (Math.abs(ChronoUnit.DAYS.between(p.date, date)) <= 20) return p;
            return null;
        }

        /** The point just before the last one, or null. */
        public Point previous() {
            return points.size() < 2 ? null : points.get(points.size() - 2);
        }
    }

    /** Who holds the company, as a percentage of all shares (NaN when unknown). */
    public static final class Holders {
        public final LocalDate date;
        public final double promoter, fii, dii, mutualFunds, publicHolding;

        public Holders(LocalDate date, double promoter, double fii, double dii, double mutualFunds, double publicHolding) {
            this.date = date;
            this.promoter = promoter;
            this.fii = fii;
            this.dii = dii;
            this.mutualFunds = mutualFunds;
            this.publicHolding = publicHolding;
        }
    }

    public final String symbol;
    public String name = "";
    public String sector = "";
    public String industry = "";

    /** Trailing P/E, price to book, market cap in rupees, forward P/E; NaN when not given or meaningless (a loss). */
    public double pe = Double.NaN, pb = Double.NaN, marketCap = Double.NaN, forwardPe = Double.NaN;
    public LocalDate ratioDate;

    public final Series qRevenue = new Series(), qProfit = new Series(), qEps = new Series(), qDebt = new Series(),
            qEquity = new Series(), qInterest = new Series(), qOperating = new Series();
    public final Series aRevenue = new Series(), aProfit = new Series(), aEps = new Series(), aDebt = new Series(),
            aEquity = new Series(), aInterest = new Series(), aOperating = new Series();

    /** Promoter, FII, DII shares: the latest quarter and the one before (either may be null). */
    public Holders holders, holdersBefore;
    /** NSE's shareholding table, newest first: promoter and public percentages per quarter (fallback when no XBRL). */
    public final List<double[]> promoterHistory = new ArrayList<>();
    public final List<LocalDate> promoterDates = new ArrayList<>();
    /** Percentage of the promoters' shares that are pledged (NaN when unknown) and the quarter it is for. */
    public double pledgedPct = Double.NaN;
    public LocalDate pledgeDate;

    /** The index its P/E is compared with (NSE index name), its spoken name, and that index's P/E. */
    public String benchmarkIndex = "";
    public double benchmarkPe = Double.NaN;
    public double benchmarkPb = Double.NaN;

    /** True when no request got an answer at all (phone offline), as opposed to a company the sources do not know. */
    public boolean unreachable;

    /** What could not be fetched, for the "I couldn't get ..." line: "ratios", "results", "holdings", "pledge", "sector". */
    public final List<String> missing = new ArrayList<>();

    public Fund(String symbol) {
        this.symbol = symbol;
    }

    /** True for banks, lenders and insurers, whose borrowings are their raw material, so debt ratios say nothing. */
    public boolean isFinancial() {
        String i = industry.toLowerCase(java.util.Locale.ROOT);
        return i.contains("bank") || i.contains("credit services") || i.contains("mortgage") || i.contains("insurance")
                || i.contains("financial") && !i.contains("data");
    }

    public boolean hasResults() {
        return !qProfit.isEmpty() || !aProfit.isEmpty();
    }

    public boolean hasAnything() {
        return !Double.isNaN(pe) || !Double.isNaN(marketCap) || hasResults() || holders != null || !promoterHistory.isEmpty();
    }

    // ------------------------------------------------------------------ derived numbers

    /** Percentage change from {@code from} to {@code to}; NaN when the base isn't a positive number. */
    public static double growth(double from, double to) {
        if (Double.isNaN(from) || Double.isNaN(to) || from <= 0) return Double.NaN;
        return (to - from) / from * 100;
    }

    /** Debt over shareholders' equity from the newest balance sheet that has both; NaN for lenders or when unknown. */
    public double debtToEquity() {
        if (isFinancial()) return Double.NaN;
        Point d = qDebt.last(), e = qEquity.last();
        Point ad = aDebt.last(), ae = aEquity.last();
        if (d != null && e != null && d.date.equals(e.date) && (ad == null || !ad.date.isAfter(d.date)) && e.value > 0) return d.value / e.value;
        if (ad != null && ae != null && ad.date.equals(ae.date) && ae.value > 0) return ad.value / ae.value;
        if (d != null && e != null && e.value > 0) return d.value / e.value;
        return Double.NaN;
    }

    /** The date of the balance sheet {@link #debtToEquity()} used. */
    public LocalDate debtDate() {
        Point d = qDebt.last(), e = qEquity.last(), ad = aDebt.last();
        if (d != null && e != null && (ad == null || !ad.date.isAfter(d.date))) return d.date;
        return ad == null ? (d == null ? null : d.date) : ad.date;
    }

    /** Operating profit over interest cost for the latest quarter (or year); NaN when interest is zero or unknown. */
    public double interestCover() {
        Point o = qOperating.last(), i = qInterest.last();
        if (o != null && i != null && o.date.equals(i.date) && i.value > 0) return o.value / i.value;
        o = aOperating.last();
        i = aInterest.last();
        if (o != null && i != null && o.date.equals(i.date) && i.value > 0) return o.value / i.value;
        return Double.NaN;
    }

    /** Net profit of the latest financial year over its year-end equity, in percent; NaN when unknown. */
    public double roe() {
        Point p = aProfit.last(), e = aEquity.last();
        if (p == null || e == null || !p.date.equals(e.date) || e.value <= 0) return Double.NaN;
        return p.value / e.value * 100;
    }

    /** Profit growth over the last years: +1 each year up, -1 each year down, over the most recent three steps. */
    public int yearlyProfitDirection() {
        List<Point> p = aProfit.points;
        int n = p.size();
        if (n < 2) return 0;
        int ups = 0, downs = 0;
        for (int i = Math.max(1, n - 3); i < n; i++) {
            if (p.get(i).value > p.get(i - 1).value) ups++;
            else if (p.get(i).value < p.get(i - 1).value) downs++;
        }
        if (ups > 0 && downs == 0) return 1;
        if (downs > 0 && ups == 0) return -1;
        return 0;
    }
}
