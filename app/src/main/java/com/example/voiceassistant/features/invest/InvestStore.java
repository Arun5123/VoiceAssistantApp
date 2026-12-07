package com.example.voiceassistant.features.invest;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * What the share features remember on the phone (JsonStore "invest", part of the app's backup): the
 * watchlist, the holdings, which dividend notices were already announced, and names looked up online.
 */
public final class InvestStore {
    private InvestStore() {}

    static final String STORE = "invest";
    private static final String KEY_WATCH = "watchlist";
    private static final String KEY_HOLDINGS = "holdings";
    private static final String KEY_ALERTS_ON = "dividend_alerts_on";
    private static final String KEY_ANNOUNCED = "dividend_announced";
    private static final String KEY_SOON = "dividend_soon";
    private static final String KEY_EVENTS = "dividend_events";
    private static final String KEY_LOOKED_UP = "looked_up";
    private static final String KEY_DISCLAIMER_DAY = "disclaimer_day";

    private static JsonStore store(Context c) {
        return JsonStore.of(c, STORE);
    }

    public static synchronized List<Stock> watchlist(Context c) {
        return Portfolio.decodeStocks(store(c).string(KEY_WATCH, ""));
    }

    static synchronized void setWatchlist(Context c, List<Stock> stocks) {
        store(c).put(KEY_WATCH, Portfolio.encodeStocks(stocks));
    }

    public static synchronized List<Portfolio.Holding> holdings(Context c) {
        return Portfolio.decode(store(c).string(KEY_HOLDINGS, ""));
    }

    static synchronized void setHoldings(Context c, List<Portfolio.Holding> holdings) {
        store(c).put(KEY_HOLDINGS, Portfolio.encode(holdings));
    }

    /** The watchlist and the holdings together, each share once. */
    public static List<Stock> followed(Context c) {
        Set<Stock> all = new LinkedHashSet<>();
        for (Portfolio.Holding h : holdings(c)) all.add(h.stock);
        all.addAll(watchlist(c));
        return new ArrayList<>(all);
    }

    static boolean alertsOn(Context c) {
        return store(c).flag(KEY_ALERTS_ON, true);
    }

    static void setAlertsOn(Context c, boolean on) {
        store(c).put(KEY_ALERTS_ON, on);
    }

    static Set<String> announced(Context c) {
        return lines(store(c).string(KEY_ANNOUNCED, ""));
    }

    static Set<String> soon(Context c) {
        return lines(store(c).string(KEY_SOON, ""));
    }

    static void setAlerted(Context c, Set<String> announced, Set<String> soon) {
        store(c).put(KEY_ANNOUNCED, String.join("\n", announced));
        store(c).put(KEY_SOON, String.join("\n", soon));
    }

    /** The upcoming dividends of the user's shares as last fetched (for the morning briefing, which must not wait on the network). */
    static void setEvents(Context c, String encoded) {
        store(c).put(KEY_EVENTS, encoded);
    }

    static String events(Context c) {
        return store(c).string(KEY_EVENTS, "");
    }

    /** A company name found online earlier ("zydus wellness" -> ZYDUSWELL.NS), or null. */
    static synchronized Stock lookedUp(Context c, String key) {
        for (String line : store(c).string(KEY_LOOKED_UP, "").split("\n")) {
            String[] p = line.split("\t");
            if (p.length == 3 && p[0].equals(key)) return new Stock(p[1], p[2]);
        }
        return null;
    }

    static synchronized void rememberLookup(Context c, String key, Stock stock) {
        if (key.isEmpty() || lookedUp(c, key) != null) return;
        List<String> lines = new ArrayList<>(lines(store(c).string(KEY_LOOKED_UP, "")));
        lines.add(key + "\t" + stock.symbol + "\t" + stock.name.replace('\t', ' ').replace('\n', ' '));
        while (lines.size() > 200) lines.remove(0);
        store(c).put(KEY_LOOKED_UP, String.join("\n", lines));
    }

    /** True once a day: the caller then says "this is information, not investment advice". */
    public static synchronized boolean disclaimerDue(Context c) {
        String today = LocalDate.now().toString();
        if (today.equals(store(c).string(KEY_DISCLAIMER_DAY, ""))) return false;
        store(c).put(KEY_DISCLAIMER_DAY, today);
        return true;
    }

    private static Set<String> lines(String text) {
        Set<String> out = new LinkedHashSet<>();
        for (String l : text.split("\n")) if (!l.trim().isEmpty()) out.add(l);
        return out;
    }
}
