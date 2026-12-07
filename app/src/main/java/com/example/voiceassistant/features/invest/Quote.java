package com.example.voiceassistant.features.invest;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * One share's (or index's) price with a year of history, read from the Yahoo Finance chart reply
 * ({@code /v8/finance/chart/SYMBOL?range=1y&interval=1d&events=div}). Pure Java. Missing numbers are NaN.
 */
public final class Quote {
    /** A dividend that has gone ex already. */
    public static final class Dividend {
        public final LocalDate exDate;
        public final double amount;

        public Dividend(LocalDate exDate, double amount) {
            this.exDate = exDate;
            this.amount = amount;
        }
    }

    public final String symbol;
    /** The exchange's long name ("Reliance Industries Limited"), or "". */
    public final String longName;
    public final boolean index;
    public final double price;
    /** The close of the trading day before the price's day. */
    public final double prevClose;
    public final double high52;
    public final double low52;
    /** The close about a month / a year before. */
    public final double monthAgo;
    public final double yearAgo;
    /** The trading day the price belongs to (exchange time). */
    public final LocalDate day;
    /** Past dividends, oldest first. */
    public final List<Dividend> dividends;
    /** The trading day's high and low so far (NaN when the reply doesn't carry them); set by {@link #parse}. */
    public double dayHigh = Double.NaN;
    public double dayLow = Double.NaN;
    /** When the price was traded, epoch seconds (the reply's regularMarketTime); 0 when unknown. Set by {@link #parse}. */
    public long time;

    public Quote(String symbol, String longName, boolean index, double price, double prevClose, double high52,
                 double low52, double monthAgo, double yearAgo, LocalDate day, List<Dividend> dividends) {
        this.symbol = symbol;
        this.longName = longName == null ? "" : longName;
        this.index = index;
        this.price = price;
        this.prevClose = prevClose;
        this.high52 = high52;
        this.low52 = low52;
        this.monthAgo = monthAgo;
        this.yearAgo = yearAgo;
        this.day = day;
        this.dividends = dividends == null ? new ArrayList<>() : dividends;
    }

    /** Null when the reply has no usable price (unknown symbol, error page, cut-off reply). */
    public static Quote parse(String json) {
        Object root = MiniJson.parse(json);
        List<Object> results = MiniJson.arr(MiniJson.obj(root, "chart"), "result");
        if (results.isEmpty()) return null;
        Object r = results.get(0);
        Map<String, Object> meta = MiniJson.obj(r, "meta");
        if (meta == null) return null;
        double price = MiniJson.num(meta, "regularMarketPrice");
        double time = MiniJson.num(meta, "regularMarketTime");
        if (Double.isNaN(price) || price <= 0 || Double.isNaN(time)) return null;
        long offset = Double.isNaN(MiniJson.num(meta, "gmtoffset")) ? 19800 : (long) MiniJson.num(meta, "gmtoffset");
        LocalDate day = dayOf((long) time, offset);

        List<Object> stamps = MiniJson.arr(r, "timestamp");
        List<Object> quotes = MiniJson.arr(MiniJson.obj(r, "indicators"), "quote");
        List<Object> closes = quotes.isEmpty() ? new ArrayList<>() : MiniJson.arr(quotes.get(0), "close");
        double prev = Double.NaN, month = Double.NaN, year = Double.NaN, hi = Double.NaN, lo = Double.NaN;
        LocalDate monthDay = day.minusDays(30);
        int n = Math.min(stamps.size(), closes.size());
        for (int i = 0; i < n; i++) {
            double c = MiniJson.num(closes.get(i));
            double t = MiniJson.num(stamps.get(i));
            if (Double.isNaN(c) || c <= 0 || Double.isNaN(t)) continue;
            LocalDate d = dayOf((long) t, offset);
            if (Double.isNaN(year) && !d.isAfter(day.minusDays(300))) year = c;
            if (!d.isAfter(monthDay)) month = c;
            if (d.isBefore(day)) prev = c;
            hi = Double.isNaN(hi) ? c : Math.max(hi, c);
            lo = Double.isNaN(lo) ? c : Math.min(lo, c);
        }
        double high52 = MiniJson.num(meta, "fiftyTwoWeekHigh");
        double low52 = MiniJson.num(meta, "fiftyTwoWeekLow");
        if (Double.isNaN(high52) || high52 <= 0) high52 = Double.isNaN(hi) ? Double.NaN : Math.max(hi, price);
        if (Double.isNaN(low52) || low52 <= 0) low52 = Double.isNaN(lo) ? Double.NaN : Math.min(lo, price);

        List<Dividend> dividends = new ArrayList<>();
        Map<String, Object> divs = MiniJson.obj(MiniJson.obj(r, "events"), "dividends");
        if (divs != null) {
            for (Object v : divs.values()) {
                double amount = MiniJson.num(v, "amount");
                double at = MiniJson.num(v, "date");
                if (!Double.isNaN(amount) && amount > 0 && !Double.isNaN(at)) dividends.add(new Dividend(dayOf((long) at, offset), amount));
            }
            dividends.sort((a, b) -> a.exDate.compareTo(b.exDate));
        }
        String name = MiniJson.str(meta, "longName");
        if (name.isEmpty()) name = MiniJson.str(meta, "shortName");
        Quote parsed = new Quote(MiniJson.str(meta, "symbol"), name, "INDEX".equals(MiniJson.str(meta, "instrumentType")),
                price, prev, high52, low52, month, year, day, dividends);
        parsed.time = (long) time;
        double dh = MiniJson.num(meta, "regularMarketDayHigh"), dl = MiniJson.num(meta, "regularMarketDayLow");
        if (!Double.isNaN(dh) && dh > 0 && !Double.isNaN(dl) && dl > 0) {
            parsed.dayHigh = dh;
            parsed.dayLow = dl;
        }
        return parsed;
    }

    private static LocalDate dayOf(long epochSeconds, long offsetSeconds) {
        return Instant.ofEpochSecond(epochSeconds + offsetSeconds).atOffset(ZoneOffset.UTC).toLocalDate();
    }

    public double dayChange() {
        return price - prevClose;
    }

    public double dayPct() {
        return pct(price, prevClose);
    }

    public double monthPct() {
        return pct(price, monthAgo);
    }

    public double yearPct() {
        return pct(price, yearAgo);
    }

    /** Where the price sits in the 52-week range: 0 at the low, 1 at the high; NaN when unknown. */
    public double position() {
        if (Double.isNaN(high52) || Double.isNaN(low52) || high52 <= low52) return Double.NaN;
        return Math.max(0, Math.min(1, (price - low52) / (high52 - low52)));
    }

    /** Dividends per share that went ex in the 365 days up to {@code today}. */
    public double trailingDividend(LocalDate today) {
        double sum = 0;
        for (Dividend d : dividends) {
            if (d.exDate.isAfter(today.minusDays(365)) && !d.exDate.isAfter(today)) sum += d.amount;
        }
        return sum;
    }

    /** Trailing twelve-month dividend as a percentage of the price (0 when nothing was paid). */
    public double yieldPct(LocalDate today) {
        return price > 0 ? trailingDividend(today) / price * 100 : 0;
    }

    public Dividend lastDividend() {
        return dividends.isEmpty() ? null : dividends.get(dividends.size() - 1);
    }

    static double pct(double now, double then) {
        return Double.isNaN(then) || then <= 0 ? Double.NaN : (now - then) / then * 100;
    }
}
