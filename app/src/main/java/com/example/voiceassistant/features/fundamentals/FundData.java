package com.example.voiceassistant.features.fundamentals;

import com.example.voiceassistant.utils.OutboundGuard;
import android.util.Log;

import com.example.voiceassistant.answers.Http;
import com.example.voiceassistant.features.honesty.Feed;
import com.example.voiceassistant.features.honesty.SourceHealth;
import com.example.voiceassistant.features.honesty.Sources;
import com.example.voiceassistant.features.invest.Stock;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fetches the keyless sources for {@link FundParsers#build}. Every method blocks: call them on the share
 * features' single worker thread ({@code MarketData.WORK}), which also keeps requests one at a time, since Yahoo and
 * NSE refuse bursts. Replies are kept in memory: ratios and results three hours, holdings, pledge and sector one day.
 */
public final class FundData {
    private FundData() {}

    private static final String TAG = "FundData";
    static final long RATIO_TTL_MS = 3 * 3_600_000L;
    static final long FILING_TTL_MS = 24 * 3_600_000L;
    static final long INDEX_TTL_MS = 30 * 60_000L;

    /** What to fetch (combine with |). */
    public static final int SERIES = 1, SECTOR = 2, HOLDERS = 4, XBRL = 8, PLEDGE = 16;
    public static final int ALL = SERIES | SECTOR | HOLDERS | XBRL | PLEDGE;

    private static final String YAHOO_SERIES = "https://query1.finance.yahoo.com/ws/fundamentals-timeseries/v1/finance/timeseries/%s?type=%s"
            + "&period1=1546300800&period2=%d&merge=false";
    private static final String YAHOO_SEARCH = "https://query1.finance.yahoo.com/v1/finance/search?q=%s&quotesCount=3&newsCount=0";
    private static final String NSE = "https://www.nseindia.com/api/";

    private static final class Timed {
        final String value;
        final long at = System.currentTimeMillis();

        Timed(String value) {
            this.value = value;
        }
    }

    private static final Map<String, Timed> CACHE = new ConcurrentHashMap<>();
    private static long lastRequest;

    private static String cachedGet(String key, long ttl, String url, boolean big) {
        Timed hit = CACHE.get(key);
        if (hit != null && System.currentTimeMillis() - hit.at < ttl) return hit.value;
        pace();
        String got = big ? bigHealthy(url) : Feed.get(Sources.of(url), url);
        if (got != null) CACHE.put(key, new Timed(got));
        else if (hit != null && System.currentTimeMillis() - hit.at < 4 * ttl) return hit.value; // stale beats nothing
        return got;
    }

    /** {@link #bigGet} with the source's health and back-off (batch 12, decision 15). */
    private static String bigHealthy(String url) {
        SourceHealth h = SourceHealth.of(Sources.of(url));
        long now = SourceHealth.now();
        if (!h.mayTry(now)) return null;
        String body = bigGet(url);
        if (body == null) h.fail(now, "no answer");
        else h.ok(now);
        return body;
    }

    private static void pace() {
        long wait = 180 - (System.currentTimeMillis() - lastRequest);
        if (wait > 0) {
            try {
                Thread.sleep(wait);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        lastRequest = System.currentTimeMillis();
    }

    /** NSE's index table with P/E (shared with the sector comparison), kept half an hour. */
    static String indices() {
        return cachedGet("indices", INDEX_TTL_MS, NSE + "allIndices", false);
    }

    /** The company's fundamentals; {@link Fund#unreachable} is set when nothing could be fetched. */
    public static Fund fetch(Stock stock, int need) {
        String code = stock.base();
        boolean nse = stock.symbol.endsWith(".NS");
        String yahooSymbol = stock.symbol;
        String series = null, search = null, holdings = null, xNow = null, xBefore = null, pledge = null, indices = null;
        int asked = 0, answered = 0;
        if ((need & SERIES) != 0) {
            asked++;
            series = cachedGet("ts:" + yahooSymbol, RATIO_TTL_MS, String.format(YAHOO_SERIES, Http.enc(yahooSymbol), FundParsers.SERIES_TYPES,
                    System.currentTimeMillis() / 1000 + 10 * 86400), false);
            if (series != null) answered++;
        }
        if ((need & SECTOR) != 0) {
            asked += 2;
            search = cachedGet("se:" + yahooSymbol, FILING_TTL_MS, String.format(YAHOO_SEARCH, Http.enc(yahooSymbol)), false);
            indices = indices();
            if (search != null) answered++;
            if (indices != null) answered++;
        }
        if ((need & (HOLDERS | XBRL)) != 0 && nse) {
            asked++;
            holdings = cachedGet("sh:" + code, FILING_TTL_MS, NSE + "corporate-share-holdings-master?index=equities&symbol=" + Http.enc(code), false);
            if (holdings != null) answered++;
            if (holdings != null && (need & XBRL) != 0) {
                List<FundParsers.Quarter> q = FundParsers.parseQuarters(holdings);
                if (!q.isEmpty() && !q.get(0).xbrl.isEmpty()) xNow = institutions(q.get(0).xbrl);
                if (xNow != null && q.size() > 1 && !q.get(1).xbrl.isEmpty()) xBefore = institutions(q.get(1).xbrl);
            }
        }
        if ((need & PLEDGE) != 0 && nse) {
            asked++;
            pledge = cachedGet("pl:" + code, FILING_TTL_MS, NSE + "corporate-pledgedata?index=equities&symbol=" + Http.enc(code), false);
            if (pledge != null) answered++;
        }
        Fund f = FundParsers.build(code, series, search, holdings, xNow, xBefore, pledge, indices);
        if ((need & SERIES) == 0) f.missing.remove("ratios");
        if ((need & SECTOR) == 0) f.missing.remove("sector");
        if ((need & (HOLDERS | XBRL)) == 0) f.missing.remove("holdings");
        if ((need & PLEDGE) == 0) f.missing.remove("pledge");
        if (asked > 0 && answered == 0) f.unreachable = true;
        return f;
    }

    /** The shareholding XBRL of one quarter, read only as far as the institution facts (cached as that excerpt). */
    private static String institutions(String url) {
        return cachedGet("xb:" + url, FILING_TTL_MS, url, true);
    }

    /**
     * Reads a large XML file (compressed on the wire, 1 to 1.6 MB of text) until the institution facts have been
     * seen. {@link Http} stops at 400 KB, and those facts sit after that in the big filings.
     */
    private static String bigGet(String url) {
        HttpURLConnection conn = null;
        try {
            conn = OutboundGuard.open(url);
            conn.setRequestProperty("User-Agent", "VoiceAssistantApp (Android personal voice assistant)");
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(15000);
            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) {
                Log.w(TAG, "HTTP " + conn.getResponseCode() + " for " + com.example.voiceassistant.utils.Redactor.url(url));
                return null;
            }
            try (BufferedReader r = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                char[] buf = new char[16384];
                int n, sinceCheck = 0;
                while ((n = r.read(buf)) > 0 && sb.length() < 2_500_000) {
                    sb.append(buf, 0, n);
                    sinceCheck += n;
                    if (sinceCheck >= 65536 && sb.indexOf("contextRef=\"InstitutionsDomestic_ContextI\"") >= 0) {
                        sinceCheck = 0;
                        if (FundParsers.hasInstitutionFacts(sb.toString())) break;
                    }
                }
                String all = sb.toString();
                return FundParsers.parseXbrl(all, null, Double.NaN, Double.NaN) == null ? null : excerpt(all);
            }
        } catch (IOException | RuntimeException e) {
            Log.w(TAG, "Request failed: " + e.getMessage());
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** Only the category percentage facts, so the cache holds a few KB, not 1 MB. */
    static String excerpt(String xml) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(
                "<in-bse-shp:ShareholdingAsAPercentageOfTotalNumberOfShares contextRef=\"[A-Za-z]+_ContextI\"[^>]*>[^<]*<").matcher(xml);
        StringBuilder sb = new StringBuilder();
        while (m.find()) sb.append(m.group()).append('\n');
        return sb.toString();
    }
}
