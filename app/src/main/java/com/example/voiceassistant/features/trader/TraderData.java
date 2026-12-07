package com.example.voiceassistant.features.trader;

import android.content.Context;

import com.example.voiceassistant.answers.Http;
import com.example.voiceassistant.answers.QueryParsers;
import com.example.voiceassistant.features.honesty.Feed;
import com.example.voiceassistant.features.honesty.Freshness;
import com.example.voiceassistant.features.honesty.Served;
import com.example.voiceassistant.features.honesty.SourceHealth;
import com.example.voiceassistant.features.honesty.Sources;
import com.example.voiceassistant.features.invest.MarketData;
import com.example.voiceassistant.features.invest.Stock;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The keyless sources of the trader features (all checked live on 13 November 2026). Every method
 * blocks on the network: call them on {@link MarketData#WORK}, never on the main thread.
 * <ul>
 *   <li>Prices: Yahoo Finance spark, up to 20 symbols per request, kept 90 seconds.</li>
 *   <li>Holidays, the Nifty 50 list, sector indices, results dates, IPOs: nseindia.com (redirects to nseindia.in).</li>
 *   <li>Stock news: Google News RSS.</li>
 * </ul>
 */
public final class TraderData {
    private TraderData() {}

    private static final String SPARK = "https://%s.finance.yahoo.com/v7/finance/spark?symbols=%s&range=1d&interval=1d";
    private static final String NSE = "https://www.nseindia.com/api/";
    private static final String NIFTY_LIST = "https://nsearchives.nseindia.com/content/indices/ind_nifty50list.csv";
    private static final DateTimeFormatter NSE_DAY = DateTimeFormatter.ofPattern("dd-MM-yyyy");
    static final long TICK_TTL_MS = 90_000L, INDEX_TTL_MS = 120_000L, MEETING_TTL_MS = 30 * 60_000L;
    static final long HOLIDAY_TTL_MS = 3L * 24 * 3_600_000L, NIFTY_TTL_MS = 30L * 24 * 3_600_000L;

    private static final class Timed<T> {
        final T value;
        final long at = System.currentTimeMillis();

        Timed(T value) {
            this.value = value;
        }

        boolean fresh(long ttl) {
            return System.currentTimeMillis() - at < ttl;
        }
    }

    private static final Map<String, Timed<Tick>> TICKS = new ConcurrentHashMap<>();
    private static final Map<String, Timed<List<Events.Meeting>>> MEETINGS = new ConcurrentHashMap<>();
    private static volatile Timed<Map<String, Movers.Index>> indices;

    // ------------------------------------------------------------------ prices

    /**
     * Latest ticks for the symbols. {@code fresh} skips the 90-second cache (the background check). Symbols that could not be
     * fetched are left out; after a failed request the rest are skipped. A plain (spoken) request falls back to the last good
     * tick of a symbol when Yahoo cannot be reached; a background check never does. In market hours a tick older than
     * {@link Freshness#STALE_MS} is left out (a delayed price is never handed out); every tick given is noted for the
     * "as of" sentence ({@link Served}).
     */
    public static Map<String, Tick> ticks(List<String> symbols, boolean fresh) {
        Map<String, Tick> got = new LinkedHashMap<>();
        Map<String, Long> readAt = new LinkedHashMap<>();
        java.util.Set<String> lastGood = new java.util.HashSet<>();
        List<String> need = new ArrayList<>();
        for (String s : symbols) {
            if (got.containsKey(s) || need.contains(s)) continue;
            Timed<Tick> hit = fresh ? null : TICKS.get(s);
            if (hit != null && hit.fresh(TICK_TTL_MS)) {
                got.put(s, hit.value);
                readAt.put(s, hit.at);
            } else {
                need.add(s);
            }
        }
        boolean failedChunk = false;
        SourceHealth health = SourceHealth.of(Sources.YAHOO);
        for (int from = 0; from < need.size(); from += 20) {
            List<String> chunk = need.subList(from, Math.min(need.size(), from + 20));
            StringBuilder sb = new StringBuilder();
            for (String s : chunk) sb.append(sb.length() == 0 ? "" : ",").append(Http.enc(s));
            Map<String, Tick> parsed = null;
            if (health.mayTry(SourceHealth.now())) {
                String json = Feed.get(Sources.YAHOO, String.format(SPARK, "query1", sb));
                if (json != null) parsed = Tick.parse(json);
            }
            if (parsed == null || parsed.isEmpty()) {
                failedChunk = true;
                break;
            }
            for (Map.Entry<String, Tick> e : parsed.entrySet()) {
                Timed<Tick> t = new Timed<>(e.getValue());
                TICKS.put(e.getKey(), t);
                got.put(e.getKey(), e.getValue());
                readAt.put(e.getKey(), t.at);
            }
            if (from + 20 < need.size()) pause(150);
        }
        if (failedChunk && !fresh) {
            for (String s : need) {
                Timed<Tick> old = TICKS.get(s);
                if (!got.containsKey(s) && old != null) {
                    got.put(s, old.value);
                    readAt.put(s, old.at);
                    lastGood.add(s);
                }
            }
        }
        Map<String, Tick> out = new LinkedHashMap<>();
        for (Map.Entry<String, Tick> e : got.entrySet()) {
            Tick t = e.getValue();
            long tradedMs = t.time > 0 ? t.time * 1000L : readAt.get(e.getKey());
            Served.note(Sources.YAHOO, tradedMs, lastGood.contains(e.getKey()));
            if (!Freshness.stale(tradedMs, SourceHealth.now())) out.put(e.getKey(), t);
        }
        return out;
    }

    // ------------------------------------------------------------------ NSE

    /** The calendar from what is stored (instant, no network). */
    public static NseCalendar calendar(Context c) {
        try {
            String stored = TraderStore.holidays(c);
            NseCalendar cal = stored.isEmpty() ? NseCalendar.bundled() : NseCalendar.merged(stored);
            Freshness.useCalendar(cal); // the market-hours check of the stale rule follows the stored holidays
            return cal;
        } catch (RuntimeException e) {
            return NseCalendar.bundled();
        }
    }

    /** The calendar, after refreshing NSE's list when the stored one is more than three days old. */
    public static NseCalendar refreshedCalendar(Context c) {
        try {
            if (System.currentTimeMillis() - TraderStore.holidaysAt(c) > HOLIDAY_TTL_MS) {
                Map<LocalDate, String> got = NseCalendar.parse(Feed.get(Sources.NSE, NSE + "holiday-master?type=trading"));
                if (got.size() >= 5) TraderStore.setHolidays(c, NseCalendar.encode(got), System.currentTimeMillis());
            }
        } catch (RuntimeException ignored) {
            // keep what is stored
        }
        return calendar(c);
    }

    /** The Nifty 50: NSE's list when it could be read this month, else the stored or bundled one. */
    public static List<Stock> nifty50(Context c) {
        try {
            if (System.currentTimeMillis() - TraderStore.nifty50At(c) > NIFTY_TTL_MS) {
                List<Stock> got = Movers.parseList(Feed.get(Sources.NSE, NIFTY_LIST));
                if (!got.isEmpty()) TraderStore.setNifty50(c, Movers.encodeList(got), System.currentTimeMillis());
            }
            List<Stock> stored = new ArrayList<>();
            for (String line : TraderStore.nifty50(c).split("\n")) {
                String[] p = line.split("\t");
                if (p.length == 2 && !p[0].isEmpty()) stored.add(new Stock(p[0], p[1]));
            }
            if (stored.size() >= 40) return stored;
        } catch (RuntimeException ignored) {
            // fall back to the bundled list
        }
        return Movers.nifty50();
    }

    /** NSE's index table (sectors, breadth, VIX), at most two minutes old; null when it can't be read. */
    public static Map<String, Movers.Index> indices() {
        Timed<Map<String, Movers.Index>> hit = indices;
        if (hit != null && hit.fresh(INDEX_TTL_MS)) {
            Served.note(Sources.NSE, hit.at, false);
            return hit.value;
        }
        Map<String, Movers.Index> got = Movers.parseIndices(Feed.get(Sources.NSE, NSE + "allIndices"));
        if (got.isEmpty()) return null;
        indices = new Timed<>(got);
        Served.note(Sources.NSE, indices.at, false);
        return got;
    }

    /** Board meetings of one company (NSE code such as "TCS"); null when NSE can't be reached. */
    public static List<Events.Meeting> meetingsOf(String nseCode) {
        return meetings("symbol=" + Http.enc(nseCode));
    }

    /** Board meetings of every company from {@code from} to {@code to}; null when NSE can't be reached. */
    public static List<Events.Meeting> meetingsBetween(LocalDate from, LocalDate to) {
        return meetings("from_date=" + from.format(NSE_DAY) + "&to_date=" + to.format(NSE_DAY));
    }

    private static List<Events.Meeting> meetings(String query) {
        Timed<List<Events.Meeting>> hit = MEETINGS.get(query);
        if (hit != null && hit.fresh(MEETING_TTL_MS)) return hit.value;
        String json = Feed.get(Sources.NSE, NSE + "event-calendar?index=equities&" + query);
        if (json == null || !json.trim().startsWith("[")) return null;
        List<Events.Meeting> got = Events.parseMeetings(json);
        MEETINGS.put(query, new Timed<>(got));
        return got;
    }

    /** IPOs open for bidding; null when NSE can't be reached. */
    public static List<Events.Ipo> ipos() {
        String json = Feed.get(Sources.NSE, NSE + "ipo-current-issue");
        if (json == null || !json.trim().startsWith("[")) return null;
        return Events.parseIpos(json);
    }

    // ------------------------------------------------------------------ news

    /** Up to four headlines about the share; null when the feed can't be reached. */
    public static List<String> news(String company) {
        String rss = Feed.get(Sources.NEWS, "https://news.google.com/rss/search?q=" + Http.enc(company + " share") + "&hl=en-IN&gl=IN&ceid=IN:en");
        if (rss == null) return null;
        return QueryParsers.rssHeadlines(rss, 4);
    }

    private static void pause(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
