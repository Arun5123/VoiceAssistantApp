package com.example.voiceassistant.features.markets;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.features.honesty.Freshness;
import com.example.voiceassistant.features.trader.NseCalendar;
import com.example.voiceassistant.features.trader.TraderData;
import com.example.voiceassistant.utils.JarvisClock;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** Does the network work of the markets feature and saves it into {@link MarketsStore}. Call on {@link MarketsData#SCAN} only. */
public final class MarketsRunner {
    private MarketsRunner() {}

    private static final String TAG = "MarketsRunner";
    /** A rates reading younger than this is reused (the cache), unless a refresh is forced. */
    static final long RATES_FRESH_MS = 25L * 60_000L;
    private static final AtomicBoolean SCANNING = new AtomicBoolean(false);

    public static boolean scanning() {
        return SCANNING.get();
    }

    /** Shops change the rate once or twice a day: read the city page at most every 2 hours unless asked. */
    static final long CITY_GOLD_FRESH_MS = 2 * 3_600_000L;

    /** The world screen's refresh: reads the city shop rate when it is older than 2 hours (network; background thread). */
    public static void refreshCityGold(Context c) {
        refreshCityGold(c, false, JarvisClock.millis());
    }

    private static void refreshCityGold(Context c, boolean force, long now) {
        try {
            CityGold have = MarketsStore.cityGold(c);
            if (!force && have != null && now - have.asOf < CITY_GOLD_FRESH_MS) return;
            CityGold g = MarketsData.cityGold(CityGold.DEFAULT_CITY, now);
            if (g != null) MarketsStore.putCityGold(c, g);
        } catch (RuntimeException e) {
            warn("city gold", e);
        }
    }

    /** Currencies, then gold and silver. True when the rates were read (or are fresh enough). */
    public static boolean refreshRates(Context c, boolean force) {
        try {
            long now = JarvisClock.millis();
            MarketsSnapshot have = MarketsStore.raw(c);
            if (!force && have.fxAsOf > 0 && have.metalsAsOf > 0 && now - Math.min(have.fxAsOf, have.metalsAsOf) < RATES_FRESH_MS) {
                refreshCityGold(c, false, now);
                return true;
            }
            LocalDate today = JarvisClock.today(NseCalendar.IST);
            List<FxRate> fx = MarketsData.fx(c, today);
            if (!fx.isEmpty()) {
                MarketsStore.putFx(c, fx, now);
                Map<String, Double> day = new LinkedHashMap<>();
                for (FxRate r : fx) if (!r.index()) day.put(r.code, r.rate);
                MarketsStore.noteFxDay(c, today, day);
            } else {
                fx = have.fx;
            }
            List<MetalRow> metals = MarketsData.metals(fx);
            if (!metals.isEmpty()) MarketsStore.putMetals(c, metals, now);
            refreshCityGold(c, force, now);
            return !fx.isEmpty() && (!metals.isEmpty() || have.metalsAsOf > 0);
        } catch (RuntimeException e) {
            warn("rates", e);
            return false;
        }
    }

    /**
     * One breakout scan of a market ("IN" or "US"). True when a usable list was saved (possibly empty: nothing broke out).
     * Only one scan runs at a time; a second request while one runs returns false at once.
     */
    public static boolean scan(Context c, String market) {
        if (!SCANNING.compareAndSet(false, true)) return false;
        try {
            long now = JarvisClock.millis();
            List<String[]> universe = "US".equals(market) ? MarketsData.us() : MarketsData.india(c);
            MarketsScan.Result r = MarketsScan.run(market, universe, MarketsData::candles, now, MarketsRunner::sleep);
            if (!r.usable()) return false;
            MarketsSnapshot s = MarketsStore.raw(c);
            boolean us = "US".equals(market);
            if (MarketsScan.shouldReplace(us ? s.usScanKind : s.indiaScanKind, us ? s.usScanDay : s.indiaScanDay, r.kind, r.sessionDay)) {
                MarketsStore.putBreakouts(c, market, r.top, now, r.kind, r.sessionDay.toString());
            }
            return true;
        } catch (RuntimeException e) {
            warn("scan " + market, e);
            return false;
        } finally {
            SCANNING.set(false);
        }
    }

    /** What an alarm wake-up does: every task that is due, then notes when it ran. */
    public static void runDue(Context c) {
        try {
            if (!MarketsStore.autoOn(c)) return;
            long now = JarvisClock.millis();
            NseCalendar cal = TraderData.calendar(c);
            Freshness.useCalendar(cal);
            Map<MarketsSchedule.Task, Long> last = MarketsSchedule.noRuns();
            for (MarketsSchedule.Task t : MarketsSchedule.Task.values()) last.put(t, MarketsStore.lastRun(c, t));
            for (MarketsSchedule.Task t : MarketsSchedule.due(now, cal, last)) {
                boolean ok;
                switch (t) {
                    case RATES:
                        ok = refreshRates(c, true);
                        break;
                    case INDIA_INTRADAY:
                    case INDIA_CLOSE:
                        ok = scan(c, "IN");
                        break;
                    default:
                        ok = scan(c, "US");
                        break;
                }
                if (ok) MarketsStore.setLastRun(c, t, JarvisClock.millis());
            }
        } catch (RuntimeException e) {
            warn("runDue", e);
        }
    }

    static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void warn(String what, RuntimeException e) {
        try {
            Log.w(TAG, what + " failed", e);
        } catch (RuntimeException ignored) {
            // android.util.Log is a stub on the plain JVM
        }
    }
}
