package com.example.voiceassistant.features.invest;

import com.example.voiceassistant.utils.OutboundGuard;
import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.answers.Http;
import com.example.voiceassistant.features.honesty.Feed;
import com.example.voiceassistant.features.honesty.Freshness;
import com.example.voiceassistant.features.honesty.Served;
import com.example.voiceassistant.features.honesty.SourceHealth;
import com.example.voiceassistant.features.honesty.Sources;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The free, keyless market data the share features use. Every method here blocks on the network:
 * call them on {@link #WORK}, never on the main thread.
 * <ul>
 *   <li>Prices, 52-week range, a year of closes and past dividends: Yahoo Finance chart
 *       ({@code query1.finance.yahoo.com/v8/finance/chart/TCS.NS?range=1y&interval=1d&events=div}), kept 5 minutes.</li>
 *   <li>Company name to symbol, for names not in {@link Symbols}: Yahoo Finance search.</li>
 *   <li>Declared dividends with ex-dates: the BSE corporate-actions list, kept 3 hours. BSE answers
 *       only with its own site as the Referer, so that one request doesn't go through {@link Http}.</li>
 * </ul>
 */
public final class MarketData {
    private MarketData() {}

    private static final String TAG = "MarketData";
    static final long QUOTE_TTL_MS = 5 * 60_000L;
    static final long DIVIDEND_TTL_MS = 3 * 3_600_000L;
    /** How far ahead the dividend calendar is read. */
    public static final int DIVIDEND_DAYS = 60;
    private static final String CHART = "https://%s.finance.yahoo.com/v8/finance/chart/%s?range=1y&interval=1d&events=div";
    private static final String SEARCH = "https://%s.finance.yahoo.com/v1/finance/search?q=%s&quotesCount=8&newsCount=0";
    private static final String BSE = "https://api.bseindia.com/BseIndiaAPI/api/DefaultData/w?Fdate=%s&Purposecode=P9&TDate=%s"
            + "&ddlcategorys=E&ddlindustrys=&scripcode=&segment=0&strSearch=S";
    private static final DateTimeFormatter BSE_DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    public static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "invest");
        t.setDaemon(true);
        return t;
    });

    private static final class Timed<T> {
        final T value;
        final long at;

        Timed(T value) {
            this.value = value;
            this.at = System.currentTimeMillis();
        }
    }

    private static final Map<String, Timed<Quote>> QUOTES = new ConcurrentHashMap<>();
    private static volatile Timed<List<DividendEvent>> dividends;
    private static volatile LocalDate dividendsDay;

    /** A name looked up: the share, or why not. */
    public static final class Lookup {
        public final Stock stock;
        /** True when the search couldn't be reached (as opposed to: no such company). */
        public final boolean offline;

        Lookup(Stock stock, boolean offline) {
            this.stock = stock;
            this.offline = offline;
        }
    }

    /**
     * The share's quote, at most five minutes old; when Yahoo cannot be reached the last good copy (its own trade time says how
     * old it is). Null when there is none, and null while the market is open and the price is older than
     * {@link Freshness#STALE_MS}: a delayed price is never handed out (the answer then says the data is delayed).
     * Every quote given is noted for the "as of" sentence ({@link Served}).
     */
    public static Quote quote(String symbol) {
        Timed<Quote> hit = QUOTES.get(symbol);
        if (hit != null && System.currentTimeMillis() - hit.at < QUOTE_TTL_MS) return serve(hit, false);
        SourceHealth health = SourceHealth.of(Sources.YAHOO);
        Quote q = null;
        if (health.mayTry(SourceHealth.now())) {
            String body = Feed.get(Sources.YAHOO, String.format(CHART, "query1", Http.enc(symbol)));
            if (body != null) q = Quote.parse(body);
        }
        if (q != null) {
            Timed<Quote> fresh = new Timed<>(q);
            QUOTES.put(symbol, fresh);
            return serve(fresh, false);
        }
        return hit == null ? null : serve(hit, true);
    }

    /** Notes the quote for the answer's "as of" sentence; null when it is too old for market hours. */
    private static Quote serve(Timed<Quote> t, boolean refreshFailed) {
        long tradedMs = t.value.time > 0 ? t.value.time * 1000L : t.at;
        Served.note(Sources.YAHOO, tradedMs, refreshFailed);
        return Freshness.stale(tradedMs, SourceHealth.now()) ? null : t.value;
    }

    /**
     * Quotes for several shares, one request after another (Yahoo refuses bursts). Shares that fail
     * are left out; after two failures in a row the rest are skipped, since the phone is offline.
     */
    public static Map<String, Quote> quotes(List<Stock> stocks) {
        Map<String, Quote> out = new LinkedHashMap<>();
        int failures = 0;
        for (Stock s : stocks) {
            if (out.containsKey(s.symbol)) continue;
            Timed<Quote> hit = QUOTES.get(s.symbol);
            boolean cached = hit != null && System.currentTimeMillis() - hit.at < QUOTE_TTL_MS;
            Quote q = cached ? serve(hit, false) : failures >= 2 ? null : quote(s.symbol);
            if (q != null) {
                out.put(s.symbol, q);
                failures = 0;
            } else {
                failures++;
            }
            if (!cached && q != null) pause(150);
        }
        return out;
    }

    /** The share a spoken name means: the bundled table, then names found before, then Yahoo's search. */
    public static Lookup resolve(Context context, String spoken) {
        Stock s = Symbols.find(spoken);
        if (s != null) return new Lookup(s, false);
        String key = Symbols.key(spoken);
        if (key.isEmpty()) return new Lookup(null, false);
        s = InvestStore.lookedUp(context, key);
        if (s != null) return new Lookup(s, false);
        String json = Feed.get(Sources.YAHOO, String.format(SEARCH, "query2", Http.enc(key)));
        if (json == null) return new Lookup(null, true);
        s = SymbolSearch.pick(json);
        if (s != null) {
            InvestStore.rememberLookup(context, key, s);
            return new Lookup(s, false);
        }
        return new Lookup(null, false);
    }

    /** Every declared dividend with an ex-date in the next {@link #DIVIDEND_DAYS} days; null when BSE can't be reached. */
    public static List<DividendEvent> dividends(LocalDate today) {
        Timed<List<DividendEvent>> hit = dividends;
        if (hit != null && today.equals(dividendsDay) && System.currentTimeMillis() - hit.at < DIVIDEND_TTL_MS) return hit.value;
        String json = bseGet(String.format(BSE, today.format(BSE_DAY), today.plusDays(DIVIDEND_DAYS).format(BSE_DAY)));
        if (json == null || !json.trim().startsWith("[")) {
            // Last good copy (at most three days old) when BSE cannot be reached; the declared dates do not move that fast.
            return hit != null && System.currentTimeMillis() - hit.at < 3 * 24 * 3_600_000L ? hit.value : null;
        }
        List<DividendEvent> events = DividendEvent.parse(json);
        dividends = new Timed<>(events);
        dividendsDay = today;
        return events;
    }

    /** True when BSE's corporate-actions list answers with a list (the daily self-test). */
    public static boolean bseReachable(LocalDate today) {
        String json = bseGet(String.format(BSE, today.format(BSE_DAY), today.plusDays(7).format(BSE_DAY)));
        return json != null && json.trim().startsWith("[");
    }

    private static String bseGet(String url) {
        SourceHealth health = SourceHealth.of(Sources.BSE);
        long now = SourceHealth.now();
        if (!health.mayTry(now)) return null;
        String body = bseRead(url);
        if (body == null) health.fail(now, "no answer");
        else health.ok(now);
        return body;
    }

    private static String bseRead(String url) {
        HttpURLConnection conn = null;
        try {
            conn = OutboundGuard.open(url);
            conn.setRequestProperty("User-Agent", "VoiceAssistantApp (Android personal voice assistant)");
            conn.setRequestProperty("Referer", "https://www.bseindia.com/");
            conn.setRequestProperty("Accept", "application/json");
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(12000);
            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) {
                Log.w(TAG, "BSE HTTP " + conn.getResponseCode());
                return null;
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                char[] buf = new char[8192];
                int n;
                while ((n = reader.read(buf)) > 0 && sb.length() < 2_000_000) sb.append(buf, 0, n);
                return sb.toString();
            }
        } catch (IOException | RuntimeException e) {
            Log.w(TAG, "BSE request failed: " + e.getMessage());
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static void pause(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
