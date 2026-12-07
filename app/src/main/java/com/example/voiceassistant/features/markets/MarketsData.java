package com.example.voiceassistant.features.markets;

import android.content.Context;

import com.example.voiceassistant.answers.Http;
import com.example.voiceassistant.features.honesty.Feed;
import com.example.voiceassistant.features.honesty.Sources;
import com.example.voiceassistant.features.invest.Stock;
import com.example.voiceassistant.features.trader.Movers;
import com.example.voiceassistant.features.trader.Tick;
import com.example.voiceassistant.features.trader.TraderData;
import com.example.voiceassistant.utils.JarvisClock;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The keyless sources of the markets feature, all through {@link Feed} (and so OutboundGuard): Yahoo chart and spark, NSE's
 * Nifty 200 list, open.er-api. Every method blocks on the network: call them on {@link #SCAN}, never on the main thread.
 * Checked live on 1 December 2026.
 */
public final class MarketsData {
    private MarketsData() {}

    /** Its own thread: a scan of two hundred shares takes a minute or two and must not hold up the other market answers. */
    public static final ExecutorService SCAN = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "markets-scan");
        t.setDaemon(true);
        return t;
    });

    static final String CHART = "https://query1.finance.yahoo.com/v8/finance/chart/%s?range=1y&interval=1d";
    static final String NIFTY200 = "https://nsearchives.nseindia.com/content/indices/ind_nifty200list.csv";
    static final String ERAPI = "https://open.er-api.com/v6/latest/INR";
    static final long NIFTY_TTL_MS = 30L * 24 * 3_600_000L;

    /** A year of daily candles; null when Yahoo can't be read or knows no such symbol. */
    public static Candles candles(String symbol) {
        String json = Feed.get(Sources.YAHOO, String.format(CHART, Http.enc(symbol)));
        return json == null ? null : Candles.parse(json);
    }

    // ------------------------------------------------------------------ universes

    /** NSE's Nifty 200 file ("Company Name,Industry,Symbol,Series,ISIN Code"): rows {symbol.NS, name}; empty unless it lists 150 to 250 shares. */
    public static List<String[]> parseNifty200(String csv) {
        List<String[]> out = new ArrayList<>();
        if (csv == null || !csv.startsWith("Company Name")) return out;
        for (String line : csv.split("\r?\n")) {
            String[] p = line.split(",");
            if (p.length < 5 || p[0].equals("Company Name") || !p[2].trim().matches("[A-Z0-9&-]{1,20}")) continue;
            out.add(new String[]{p[2].trim() + ".NS", Stock.spokenName(p[0].trim().replaceAll("\\.$", ""))});
        }
        return out.size() >= 150 && out.size() <= 250 ? out : new ArrayList<>();
    }

    static String encodeUniverse(List<String[]> rows) {
        StringBuilder sb = new StringBuilder();
        for (String[] r : rows) sb.append(r[0]).append('\t').append(r[1].replace('\t', ' ')).append('\n');
        return sb.toString();
    }

    static List<String[]> decodeUniverse(String text) {
        List<String[]> out = new ArrayList<>();
        if (text == null) return out;
        for (String line : text.split("\n")) {
            String[] p = line.split("\t");
            if (p.length == 2 && !p[0].isEmpty()) out.add(p);
        }
        return out;
    }

    /** The Nifty 200 (refreshed monthly); when it can't be had, the Nifty 50 the trader feature carries (the scan says so by its size). */
    public static List<String[]> india(Context c) {
        try {
            if (JarvisClock.millis() - MarketsStore.nifty200At(c) > NIFTY_TTL_MS) {
                List<String[]> got = parseNifty200(Feed.get(Sources.NSE, NIFTY200));
                if (!got.isEmpty()) MarketsStore.setNifty200(c, encodeUniverse(got), JarvisClock.millis());
            }
            List<String[]> stored = decodeUniverse(MarketsStore.nifty200(c));
            if (stored.size() >= 150) return stored;
        } catch (RuntimeException ignored) {
            // fall back below
        }
        List<String[]> out = new ArrayList<>();
        for (Stock s : Movers.nifty50()) out.add(new String[]{s.symbol, s.name});
        return out;
    }

    public static List<String[]> us() {
        List<String[]> out = new ArrayList<>();
        for (String s : UsUniverse.symbols()) out.add(new String[]{s, s});
        return out;
    }

    // ------------------------------------------------------------------ currencies and metals

    /** Rupee rates: Yahoo (price and yesterday's close in one request); open.er-api with the stored yesterday when Yahoo fails. Empty when both fail. */
    public static List<FxRate> fx(Context c, LocalDate today) {
        List<String> symbols = new ArrayList<>();
        for (String code : FxMath.CODES) symbols.add(FxMath.yahooSymbol(code));
        symbols.add(FxMath.DXY_SYMBOL);
        List<FxRate> out = new ArrayList<>();
        try {
            out = FxMath.fromTicks(TraderData.ticks(symbols, true));
        } catch (RuntimeException ignored) {
            // try the second source
        }
        Map<String, Double> perUnit = FxMath.parseErApi(Feed.get(Sources.ERAPI, ERAPI));
        if (!perUnit.isEmpty()) {
            MarketsStore.noteFxDay(c, today, perUnit);
            if (out.size() < FxMath.CODES.length) { // Yahoo gave less than all: fill the gaps from er-api
                List<FxRate> fromEr = FxMath.fromErApi(perUnit, MarketsStore.fxBefore(c, today));
                List<FxRate> merged = new ArrayList<>(out);
                for (FxRate e : fromEr) {
                    boolean have = false;
                    for (FxRate y : out) if (y.code.equals(e.code)) have = true;
                    if (!have) merged.add(e);
                }
                out = merged;
            }
        }
        return out;
    }

    /** The city's gold selling price from Groww's public page; null when it can't be read. */
    public static CityGold cityGold(String city, long now) {
        return CityGold.parse(Feed.get(Sources.GROWW, CityGold.url(city)), city, now);
    }

    /** Gold and silver rows from Yahoo's futures and the dollar and dirham rates; empty when the metals can't be read. */
    public static List<MetalRow> metals(List<FxRate> fx) {
        List<String> symbols = new ArrayList<>();
        symbols.add("GC=F");
        symbols.add("SI=F");
        Map<String, Tick> t = new LinkedHashMap<>();
        try {
            t = TraderData.ticks(symbols, true);
        } catch (RuntimeException ignored) {
            // empty below
        }
        Tick g = t.get("GC=F"), s = t.get("SI=F");
        double inr = Double.NaN, aedPerUsd = Double.NaN;
        for (FxRate r : fx) {
            if (r.code.equals("USD")) inr = r.rate;
        }
        for (FxRate r : fx) {
            if (r.code.equals("AED") && !Double.isNaN(inr) && r.rate > 0) aedPerUsd = inr / r.rate;
        }
        return MetalMath.rows(g == null ? Double.NaN : g.price, g == null ? Double.NaN : g.prevClose,
                s == null ? Double.NaN : s.price, s == null ? Double.NaN : s.prevClose, inr, aedPerUsd);
    }
}
