package com.example.voiceassistant.features.trader;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;

import java.time.LocalDate;
import java.util.List;

/** What the trader features remember on the phone (JsonStore "trader", part of the app's backup). */
public final class TraderStore {
    private TraderStore() {}

    static final String STORE = "trader";
    private static final String KEY_ALERTS = "alerts", KEY_NEXT_ID = "next_id", KEY_TRADES = "trades",
            KEY_OPEN_ON = "brief_open_on", KEY_CLOSE_ON = "brief_close_on", KEY_LAST_OPEN = "brief_open_day",
            KEY_LAST_CLOSE = "brief_close_day", KEY_HOLIDAYS = "holidays", KEY_HOLIDAYS_AT = "holidays_at",
            KEY_NIFTY = "nifty50", KEY_NIFTY_AT = "nifty50_at";

    private static JsonStore store(Context c) {
        return JsonStore.of(c, STORE);
    }

    // ------------------------------------------------------------------ price alerts

    public static synchronized List<PriceAlert> alerts(Context c) {
        return PriceAlert.decode(store(c).string(KEY_ALERTS, ""));
    }

    public static synchronized void setAlerts(Context c, List<PriceAlert> alerts) {
        store(c).put(KEY_ALERTS, PriceAlert.encode(alerts));
    }

    public static synchronized long nextId(Context c) {
        long id = store(c).number(KEY_NEXT_ID, 1);
        store(c).put(KEY_NEXT_ID, id + 1);
        return id;
    }

    // ------------------------------------------------------------------ journal

    public static synchronized List<Journal.Trade> trades(Context c) {
        return Journal.decode(store(c).string(KEY_TRADES, ""));
    }

    public static synchronized void setTrades(Context c, List<Journal.Trade> trades) {
        store(c).put(KEY_TRADES, Journal.encode(trades));
    }

    // ------------------------------------------------------------------ briefs

    public static boolean openBriefOn(Context c) {
        return store(c).flag(KEY_OPEN_ON, false);
    }

    public static boolean closeBriefOn(Context c) {
        return store(c).flag(KEY_CLOSE_ON, false);
    }

    public static void setBriefs(Context c, Boolean open, Boolean close) {
        if (open != null) store(c).put(KEY_OPEN_ON, open.booleanValue());
        if (close != null) store(c).put(KEY_CLOSE_ON, close.booleanValue());
    }

    /** The day the opening (or closing) note last went out; null when never. */
    public static LocalDate lastBrief(Context c, boolean closing) {
        try {
            String s = store(c).string(closing ? KEY_LAST_CLOSE : KEY_LAST_OPEN, "");
            return s.isEmpty() ? null : LocalDate.parse(s);
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static void setLastBrief(Context c, boolean closing, LocalDate day) {
        store(c).put(closing ? KEY_LAST_CLOSE : KEY_LAST_OPEN, day.toString());
    }

    // ------------------------------------------------------------------ fetched lists

    /** NSE's holiday list as last fetched ({@link NseCalendar#encode} text) and when (epoch millis). */
    public static String holidays(Context c) {
        return store(c).string(KEY_HOLIDAYS, "");
    }

    public static long holidaysAt(Context c) {
        return store(c).number(KEY_HOLIDAYS_AT, 0);
    }

    public static void setHolidays(Context c, String encoded, long at) {
        store(c).put(KEY_HOLIDAYS, encoded);
        store(c).put(KEY_HOLIDAYS_AT, at);
    }

    /** The Nifty 50 as last fetched ({@link Movers#encodeList} text). */
    public static String nifty50(Context c) {
        return store(c).string(KEY_NIFTY, "");
    }

    public static long nifty50At(Context c) {
        return store(c).number(KEY_NIFTY_AT, 0);
    }

    public static void setNifty50(Context c, String encoded, long at) {
        store(c).put(KEY_NIFTY, encoded);
        store(c).put(KEY_NIFTY_AT, at);
    }

    /**
     * Applies what a background check found to the alerts as they are now (the user may have added or
     * deleted some while it ran): fired ones go, a CROSS alert that learned its side keeps it.
     */
    public static synchronized void applyCheck(Context c, PriceAlert.Result r) {
        java.util.List<PriceAlert> now = alerts(c);
        java.util.List<PriceAlert> out = new java.util.ArrayList<>();
        for (PriceAlert a : now) {
            boolean fired = false;
            for (PriceAlert f : r.fired) fired |= f.id == a.id;
            if (fired) continue;
            PriceAlert keep = a;
            for (PriceAlert w : r.waiting) if (w.id == a.id) keep = w;
            out.add(keep);
        }
        setAlerts(c, out);
    }
}
