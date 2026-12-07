package com.example.voiceassistant.features.honesty;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.util.Log;

import com.example.voiceassistant.answers.QueryParsers;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.invest.MarketData;
import com.example.voiceassistant.features.invest.Quote;
import com.example.voiceassistant.features.trader.NseCalendar;
import com.example.voiceassistant.utils.JarvisClock;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The daily data self-test (batch 12, decision 15): once a day, on Wi-Fi while charging, one known query per source; a source
 * whose reply no longer looks right (the unofficial endpoints change silently) is listed in "Jarvis health check".
 * The checks of a reply are pure functions ({@code yahooOk}, ...) so they run against canned text on the JVM.
 */
public final class SelfTest {
    private SelfTest() {}

    private static final String TAG = "SelfTest";
    private static final String STORE = "honesty", KEY_RESULTS = "selftest", KEY_AT = "selftest_at", KEY_DAY = "selftest_day";
    private static final int REQUEST = 0x7AE0;
    private static final ExecutorService RUN = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "selftest");
        t.setDaemon(true);
        return t;
    });

    /** One source's check. */
    public static final class Result {
        public final String source;
        public final boolean ok;

        public Result(String source, boolean ok) {
            this.source = source;
            this.ok = ok;
        }
    }

    // ------------------------------------------------------------------ what a good reply looks like (pure)

    public static boolean yahooOk(String body) {
        return body != null && Quote.parse(body) != null;
    }

    public static boolean nseOk(String body) {
        return body != null && NseCalendar.parse(body).size() >= 5;
    }

    public static boolean meteoOk(String body) {
        return body != null && body.contains("\"current\"") && body.contains("temperature_2m");
    }

    public static boolean erapiOk(String body) {
        return body != null && body.contains("\"rates\"") && body.contains("\"INR\"");
    }

    public static boolean newsOk(String body) {
        return body != null && !QueryParsers.rssHeadlines(body, 1).isEmpty();
    }

    public static boolean wikiOk(String body) {
        return body != null && body.contains("\"search\"") && body.contains("\"title\"");
    }

    /** The check of one source's reply by source name (false for a source that has no known query). */
    public static boolean replyOk(String source, String body) {
        switch (source) {
            case Sources.YAHOO: return yahooOk(body);
            case Sources.NSE: return nseOk(body);
            case Sources.METEO: return meteoOk(body);
            case Sources.ERAPI: return erapiOk(body);
            case Sources.NEWS: return newsOk(body);
            case Sources.WIKI: return wikiOk(body);
            default: return false;
        }
    }

    // ------------------------------------------------------------------ the known queries

    static final String[][] QUERIES = {
            {Sources.YAHOO, "https://query1.finance.yahoo.com/v8/finance/chart/%5ENSEI?range=1d&interval=1d"},
            {Sources.NSE, "https://www.nseindia.com/api/holiday-master?type=trading"},
            {Sources.METEO, "https://api.open-meteo.com/v1/forecast?latitude=13.08&longitude=80.27&current=temperature_2m"},
            {Sources.ERAPI, "https://open.er-api.com/v6/latest/USD"},
            {Sources.NEWS, "https://news.google.com/rss?hl=en-IN&gl=IN&ceid=IN:en"},
            {Sources.WIKI, "https://en.wikipedia.org/w/api.php?action=query&list=search&srlimit=1&format=json&srsearch=India"},
    };

    /** Runs every check now (blocking: not on the main thread). */
    public static List<Result> runAll() {
        List<Result> out = new ArrayList<>();
        for (String[] q : QUERIES) out.add(new Result(q[0], replyOk(q[0], Feed.get(q[0], q[1]))));
        boolean bse;
        try {
            bse = MarketData.bseReachable(JarvisClock.today());
        } catch (RuntimeException e) {
            bse = false;
        }
        out.add(new Result(Sources.BSE, bse));
        return out;
    }

    // ------------------------------------------------------------------ when

    /** Wi-Fi and charging: the only time the self-test runs by itself (it makes a few dozen KB of requests). */
    static boolean conditionsMet(Context c) {
        try {
            BatteryManager bm = (BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
            if (bm == null || !bm.isCharging()) return false;
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network n = cm == null ? null : cm.getActiveNetwork();
            NetworkCapabilities caps = n == null ? null : cm.getNetworkCapabilities(n);
            return caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** App start / power connected / the 3:30 AM alarm: runs the test off the main thread when it is due and the phone is on Wi-Fi and charging. */
    public static void maybeRunAsync(Context context) {
        Context app = context.getApplicationContext();
        try {
            Jarvis.scheduleDaily(app, Receiver.class, REQUEST, 3, 30);
        } catch (RuntimeException e) {
            Log.w(TAG, "alarm not booked: " + e.getMessage());
        }
        RUN.execute(() -> runIfDue(app));
    }

    /** Blocking version for tests and the receiver. True when it ran. */
    static boolean runIfDue(Context app) {
        try {
            JsonStore s = JsonStore.of(app, STORE);
            String today = JarvisClock.today().toString();
            if (today.equals(s.string(KEY_DAY, ""))) return false;
            if (!conditionsMet(app)) return false;
            List<Result> r = runAll();
            s.put(KEY_RESULTS, encode(r));
            s.put(KEY_AT, JarvisClock.millis());
            s.put(KEY_DAY, today);
            return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "self-test failed to run: " + e.getMessage());
            return false;
        }
    }

    public static String encode(List<Result> r) {
        StringBuilder sb = new StringBuilder();
        for (Result x : r) sb.append(sb.length() == 0 ? "" : ";").append(x.source).append('=').append(x.ok ? '1' : '0');
        return sb.toString();
    }

    public static List<Result> decode(String text) {
        List<Result> out = new ArrayList<>();
        if (text == null || text.isEmpty()) return out;
        for (String part : text.split(";")) {
            int eq = part.lastIndexOf('=');
            if (eq > 0) out.add(new Result(part.substring(0, eq), part.endsWith("=1")));
        }
        return out;
    }

    // ------------------------------------------------------------------ what "health check" says

    /** The data part of "Jarvis health check": the last self-test, and any source that is failing right now. "" never; always a sentence. */
    public static String healthLine(Context c, boolean ta) {
        JsonStore s = JsonStore.of(c, STORE);
        return describe(decode(s.string(KEY_RESULTS, "")), s.number(KEY_AT, 0), JarvisClock.millis(), liveFailures(), ta);
    }

    /** Sources whose latest request failed (name + how long since the last good answer; 0 = never). */
    public static List<long[]> liveFailureTimes() {
        List<long[]> out = new ArrayList<>();
        for (int i = 0; i < Sources.ALL.length; i++) {
            SourceHealth h = SourceHealth.of(Sources.ALL[i]);
            if (h.failing()) out.add(new long[] {i, h.lastGoodAt(), h.failures()});
        }
        return out;
    }

    private static List<String> liveFailures() {
        List<String> out = new ArrayList<>();
        for (long[] f : liveFailureTimes()) out.add(Sources.ALL[(int) f[0]] + "|" + f[1]);
        return out;
    }

    /** Pure: {@code live} entries are "Source|lastGoodAtMs". */
    public static String describe(List<Result> last, long ranAt, long nowMs, List<String> live, boolean ta) {
        StringBuilder sb = new StringBuilder();
        List<String> bad = new ArrayList<>();
        for (Result r : last) if (!r.ok) bad.add(r.source);
        if (last.isEmpty()) {
            sb.append(ta ? "தகவல் சோதனை இன்னும் நடக்கவில்லை; வைஃபையில் சார்ஜ் ஆகும்போது தினமும் ஒருமுறை நடக்கும்."
                    : "The data self-test has not run yet; it runs once a day on Wi-Fi while charging.");
        } else if (bad.isEmpty()) {
            sb.append(ta ? "தகவல் சோதனை " + Freshness.age(nowMs - ranAt, true) + " முன்பு: எல்லா மூலங்களும் சரி."
                    : "Data self-test " + Freshness.age(nowMs - ranAt, false) + " ago: all " + last.size() + " sources answered correctly.");
        } else {
            String names = String.join(", ", bad);
            sb.append(ta ? "தகவல் சோதனை " + Freshness.age(nowMs - ranAt, true) + " முன்பு: " + names + " சரியாக வேலை செய்யவில்லை; அந்த விலைகளை நம்ப வேண்டாம்."
                    : "Data self-test " + Freshness.age(nowMs - ranAt, false) + " ago: " + names + (bad.size() == 1 ? " is" : " are")
                    + " not answering correctly, so don't rely on that data.");
        }
        for (String l : live) {
            int bar = l.lastIndexOf('|');
            String name = l.substring(0, bar);
            long good = Long.parseLong(l.substring(bar + 1));
            sb.append(' ').append(ta ? name + " இப்போது கிடைக்கவில்லை" + (good > 0 ? " (கடைசியாக " + Freshness.age(nowMs - good, true) + " முன்பு)." : ".")
                    : name + " is failing right now" + (good > 0 ? " (last good answer " + Freshness.age(nowMs - good, false) + " ago)." : "."));
        }
        return sb.toString();
    }

    /** Power connected, or the 3:30 AM alarm: the same "run if due". (Manifest entry: NEEDS-honesty.md.) */
    public static class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Context app = context.getApplicationContext();
            PendingResult pending = goAsync();
            RUN.execute(() -> {
                try {
                    Jarvis.scheduleDaily(app, Receiver.class, REQUEST, 3, 30);
                    runIfDue(app);
                } catch (RuntimeException e) {
                    Log.w(TAG, "receiver failed: " + e.getMessage());
                } finally {
                    pending.finish();
                }
            });
        }
    }
}
