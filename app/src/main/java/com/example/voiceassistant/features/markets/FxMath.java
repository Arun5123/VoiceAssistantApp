package com.example.voiceassistant.features.markets;

import com.example.voiceassistant.features.invest.MiniJson;
import com.example.voiceassistant.features.trader.Tick;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Currency maths and parsers (no network, no Android). */
public final class FxMath {
    private FxMath() {}

    public static final String[] CODES = {"USD", "EUR", "GBP", "AED", "SGD", "JPY"};
    public static final String YAHOO = "Yahoo Finance", ERAPI = "open.er-api";
    /** Below this a move is called flat. */
    public static final double FLAT_PCT = 0.05;

    /** Yahoo symbol of a currency's rupee price ("USD" is INR=X). */
    public static String yahooSymbol(String code) {
        return "USD".equals(code) ? "INR=X" : code + "INR=X";
    }

    public static final String DXY_SYMBOL = "DX-Y.NYB";

    public static double changePct(double rate, double prev) {
        if (Double.isNaN(rate) || Double.isNaN(prev) || prev <= 0) return Double.NaN;
        return (rate - prev) / prev * 100;
    }

    /** Rates from Yahoo ticks (price and previous close); a currency without a price is left out. */
    public static List<FxRate> fromTicks(Map<String, Tick> ticks) {
        List<FxRate> out = new ArrayList<>();
        for (String code : CODES) {
            Tick t = ticks.get(yahooSymbol(code));
            if (t != null && t.price > 0) out.add(new FxRate(code, t.price, t.prevClose, YAHOO));
        }
        Tick dx = ticks.get(DXY_SYMBOL);
        if (dx != null && dx.price > 0) out.add(new FxRate("DXY", dx.price, dx.prevClose, YAHOO));
        return out;
    }

    /** Rupees per unit from open.er-api's base-INR reply ({@code rates.USD} is dollars per rupee); empty for an error reply. */
    public static Map<String, Double> parseErApi(String json) {
        Map<String, Double> out = new LinkedHashMap<>();
        Object root = MiniJson.parse(json);
        if (!"success".equals(MiniJson.str(root, "result"))) return out;
        Map<String, Object> rates = MiniJson.obj(root, "rates");
        if (rates == null) return out;
        for (String code : CODES) {
            double perInr = MiniJson.num(rates, code);
            if (!Double.isNaN(perInr) && perInr > 0) out.put(code, 1.0 / perInr);
        }
        return out;
    }

    /** er-api rates as FxRates, with yesterday taken from the stored daily snapshots when there is one. */
    public static List<FxRate> fromErApi(Map<String, Double> today, Map<String, Double> yesterday) {
        List<FxRate> out = new ArrayList<>();
        for (String code : CODES) {
            Double r = today.get(code);
            if (r == null) continue;
            Double p = yesterday == null ? null : yesterday.get(code);
            out.add(new FxRate(code, r, p == null ? Double.NaN : p, ERAPI));
        }
        return out;
    }

    /** The rupee's side: weaker when the foreign currency costs more rupees. */
    public static String direction(double changePct) {
        if (Double.isNaN(changePct)) return "unknown";
        if (Math.abs(changePct) < FLAT_PCT) return "flat";
        return changePct > 0 ? "weaker" : "stronger";
    }

    /** "1 dollar", "100 yen": the rate of JPY is always shown for 100. */
    public static double shown(FxRate r) {
        return "JPY".equals(r.code) ? r.rate * 100 : r.rate;
    }

    // ------------------------------------------------------------------ stored daily snapshots ("2026-12-01\tUSD=92.5;EUR=101")

    public static String encodeDay(Map<String, Double> rates) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Double> e : rates.entrySet()) sb.append(sb.length() == 0 ? "" : ";").append(e.getKey()).append('=').append(e.getValue());
        return sb.toString();
    }

    public static Map<String, Double> decodeDay(String s) {
        Map<String, Double> out = new LinkedHashMap<>();
        if (s == null) return out;
        for (String part : s.split(";")) {
            int eq = part.indexOf('=');
            if (eq <= 0) continue;
            try {
                out.put(part.substring(0, eq), Double.parseDouble(part.substring(eq + 1)));
            } catch (NumberFormatException ignored) {
                // skip a damaged entry
            }
        }
        return out;
    }
}
