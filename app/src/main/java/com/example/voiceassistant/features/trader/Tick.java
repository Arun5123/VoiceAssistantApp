package com.example.voiceassistant.features.trader;

import com.example.voiceassistant.features.invest.MiniJson;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One instrument's latest price with the previous close and the 52-week and day ranges, as the
 * Yahoo Finance "spark" endpoint gives it for up to twenty symbols in one request
 * ({@code /v7/finance/spark?symbols=A,B&range=1d&interval=1d}). Pure Java; missing numbers are NaN.
 */
public final class Tick {
    public final String symbol;
    public final String name;
    public final double price, prevClose, high52, low52, dayHigh, dayLow;
    /** When the price was traded, epoch seconds; 0 when unknown. */
    public final long time;

    public Tick(String symbol, String name, double price, double prevClose, double high52, double low52,
                double dayHigh, double dayLow, long time) {
        this.symbol = symbol;
        this.name = name == null ? "" : name;
        this.price = price;
        this.prevClose = prevClose;
        this.high52 = high52;
        this.low52 = low52;
        this.dayHigh = dayHigh;
        this.dayLow = dayLow;
        this.time = time;
    }

    /** A tick with only a price and a previous close (tests, simple maths). */
    public static Tick of(String symbol, double price, double prevClose) {
        return new Tick(symbol, "", price, prevClose, Double.NaN, Double.NaN, Double.NaN, Double.NaN, 0);
    }

    /** Today's change in percent; NaN without a previous close. */
    public double dayPct() {
        return Double.isNaN(prevClose) || prevClose <= 0 ? Double.NaN : (price - prevClose) / prevClose * 100;
    }

    public double dayChange() {
        return price - prevClose;
    }

    /** The India-time day the price belongs to; null when unknown. */
    public LocalDate day() {
        return time <= 0 ? null : Instant.ofEpochSecond(time).atZone(NseCalendar.IST).toLocalDate();
    }

    /** True when the price was traded within {@code seconds} of {@code nowEpochSeconds}. */
    public boolean fresh(long nowEpochSeconds, long seconds) {
        return time > 0 && nowEpochSeconds - time <= seconds;
    }

    /** Today's high reached the 52-week high (which then is today's high). */
    public boolean atHigh52() {
        return !Double.isNaN(high52) && high52 > 0 && Math.max(price, Double.isNaN(dayHigh) ? price : dayHigh) >= high52 * 0.9995;
    }

    public boolean atLow52() {
        return !Double.isNaN(low52) && low52 > 0 && Math.min(price, Double.isNaN(dayLow) ? price : dayLow) <= low52 * 1.0005;
    }

    /** Every symbol of a spark reply that has a price; empty for an error page or a cut-off reply. */
    public static Map<String, Tick> parse(String json) {
        Map<String, Tick> out = new LinkedHashMap<>();
        for (Object r : MiniJson.arr(MiniJson.obj(MiniJson.parse(json), "spark"), "result")) {
            for (Object resp : MiniJson.arr(r, "response")) {
                Map<String, Object> meta = MiniJson.obj(resp, "meta");
                if (meta == null) continue;
                double price = MiniJson.num(meta, "regularMarketPrice");
                String symbol = MiniJson.str(meta, "symbol");
                if (symbol.isEmpty() || Double.isNaN(price) || price <= 0) continue;
                double prev = MiniJson.num(meta, "chartPreviousClose");
                if (Double.isNaN(prev) || prev <= 0) prev = MiniJson.num(meta, "previousClose");
                String name = MiniJson.str(meta, "longName");
                if (name.isEmpty()) name = MiniJson.str(meta, "shortName");
                double time = MiniJson.num(meta, "regularMarketTime");
                out.put(symbol, new Tick(symbol, name, price, prev, MiniJson.num(meta, "fiftyTwoWeekHigh"),
                        MiniJson.num(meta, "fiftyTwoWeekLow"), MiniJson.num(meta, "regularMarketDayHigh"),
                        MiniJson.num(meta, "regularMarketDayLow"), Double.isNaN(time) ? 0 : (long) time));
                break;
            }
        }
        return out;
    }
}
