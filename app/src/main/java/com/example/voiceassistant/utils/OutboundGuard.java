package com.example.voiceassistant.utils;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The one door every network request of this app goes through (web answers, Wikipedia, Wikidata, news, Stack Overflow,
 * Yahoo, NSE, BSE, weather, places, model downloads). Two jobs:
 *
 * <ul>
 *   <li>Keep private things on the phone: a request whose address carries a card or login secret, the owner's own
 *       phone number, email or a vault label, or a run of words copied from an SMS, is refused here, whoever asked.</li>
 *   <li>Keep a counter of where the phone talked to and how often (host names and counts only, never the content), so
 *       "what left my phone" can be answered honestly.</li>
 * </ul>
 * The architecture test (OutboundGuardArchitectureTest) fails when any other class opens a connection itself.
 */
public final class OutboundGuard {
    private OutboundGuard() {}

    /** Why a request was refused (the reason is logged and counted, never the content). */
    public static final class Blocked extends IOException {
        public final String reason;

        Blocked(String reason) {
            super("blocked: " + reason);
            this.reason = reason;
        }
    }

    public static final String SECRET = "secret";
    public static final String PRIVATE = "private";
    public static final String SMS_TEXT = "sms";
    public static final String SCHEME = "scheme";

    private static final String PREFS = "outbound_guard";
    private static final Object LOCK = new Object();
    private static final Map<String, Integer> HOSTS = new LinkedHashMap<>();
    private static final Map<String, Integer> BLOCKED = new LinkedHashMap<>();
    private static long since = System.currentTimeMillis();
    private static SharedPreferences prefs;

    /**
     * 5-word windows of recent SMS bodies (a whole body of 3 or 4 words as one window), as hashes only, so a copied sentence is
     * recognised without keeping the text. Kept in the guard's private preferences too (hashes and their day only), so a
     * process restart does not forget them; entries older than {@link #SMS_KEEP_DAYS} days are dropped.
     */
    private static final Set<Integer> SMS_WINDOWS = Collections.synchronizedSet(new HashSet<>());
    private static final Map<Integer, Long> SMS_DAY = Collections.synchronizedMap(new LinkedHashMap<>());
    private static final int WINDOW = 5;
    private static final int MAX_WINDOWS = 6000;
    static final int SMS_KEEP_DAYS = 14;
    /** Times speech went to the online recogniser because offline recognition failed (the service reports them). */
    private static int onlineSpeech;

    // ------------------------------------------------------------------ the door

    /**
     * Opens a connection to the address, or refuses. Replaces {@code new URL(url).openConnection()} everywhere; the caller
     * sets timeouts and headers as before. Throws {@link Blocked} (an IOException, so every client's error path handles it).
     */
    public static HttpURLConnection open(String url) throws IOException {
        com.example.voiceassistant.features.hud.HudStage.hint(com.example.voiceassistant.features.hud.HudStage.Hint.WEB);
        String why = verdict(url);
        if (why != null) {
            countBlocked(why);
            throw new Blocked(why);
        }
        String host = hostOf(url);
        countHost(host);
        return (HttpURLConnection) new URL(url).openConnection();
    }

    /**
     * The same check for words before any address is made of them (the web answer, the "search Google" offer): null when
     * they may go out, else the reason they must stay on the phone.
     */
    public static String verdictForText(String text) {
        if (text == null || text.trim().isEmpty()) return null;
        if (Secrets.isSecret(text) && !clearedNumber(text)) return SECRET;
        if (Secrets.containsPrivate(text)) return PRIVATE;
        if (copiesSms(text)) return SMS_TEXT;
        return null;
    }

    // ------------------------------------------------------------------ "no, it's an order number"

    /** Digits of a long number the owner said is not a card or Aadhaar number, and when (memory only, never stored). */
    private static volatile String clearedDigits;
    private static volatile long clearedAt;
    static final long CLEARED_MS = 120_000L;

    /**
     * The owner answered "no, it's an order number" to SecretConfirm's question: for two minutes the same long digits in
     * an otherwise harmless sentence are not treated as a card or Aadhaar number by the speech router or the web answer.
     * A URL still passes {@link #verdict}, which refuses a number with a card prefix and a valid check digit regardless.
     */
    public static void clearNumber(String text) {
        clearedDigits = Secrets.longRuns(text);
        clearedAt = System.currentTimeMillis();
    }

    /** Whether the text's only secret is a long number the owner just cleared. */
    public static boolean clearedNumber(String text) {
        String d = clearedDigits;
        return d != null && !d.isEmpty() && System.currentTimeMillis() - clearedAt < CLEARED_MS
                && Secrets.isAmbiguousNumber(text) && d.equals(Secrets.longRuns(text));
    }

    /** Test hook. */
    static void forgetClearedForTest() {
        clearedDigits = null;
        clearedAt = 0;
    }

    /** What Jarvis says when words were kept on the phone instead of being searched. */
    public static String keptLine(boolean tamil) {
        return tamil ? "அதில் உங்கள் தனிப்பட்ட விவரம் இருந்ததால் அதை போனிலேயே வைத்துவிட்டேன், இணையத்தில் தேடவில்லை."
                : "That had something private in it, so I kept it on the phone and didn't search the web for it.";
    }

    /** Null when the address may be opened, else the reason it may not. Pure apart from the registered private values. */
    public static String verdict(String url) {
        if (url == null) return SCHEME;
        String u = url.trim();
        String lower = u.toLowerCase(Locale.ROOT);
        // Review S7: https only. Plain http is open to anyone on the network path; radio streams do not come through here.
        if (!lower.startsWith("https://")) return SCHEME;
        // Each value and each path piece on its own: "srlimit=3" next to "what is a cvv" must not read as "cvv 3".
        for (String piece : pieces(u.substring(u.indexOf("://") + 3))) {
            if (Secrets.isSecretInQuery(piece)) return SECRET;
            if (Secrets.containsPrivate(piece)) return PRIVATE;
            if (copiesSms(piece)) return SMS_TEXT;
        }
        return null;
    }

    /** The decoded text parts of an address a person's words can sit in: every query value and every path piece (not the host). */
    static List<String> pieces(String rest) {
        List<String> out = new ArrayList<>();
        int hostEnd = rest.length();
        for (int k = 0; k < rest.length(); k++) {
            char ch = rest.charAt(k);
            if (ch == '/' || ch == '?' || ch == '#') {
                hostEnd = k;
                break;
            }
        }
        String tail = rest.substring(hostEnd);
        int q = tail.indexOf('?');
        String path = q >= 0 ? tail.substring(0, q) : tail;
        String query = q >= 0 ? tail.substring(q + 1) : "";
        int hash = query.indexOf('#');
        if (hash >= 0) query = query.substring(0, hash);
        for (String seg : path.split("/")) if (!seg.isEmpty()) out.add(decode(seg));
        for (String kv : query.split("&")) {
            if (kv.isEmpty()) continue;
            int eq = kv.indexOf('=');
            out.add(decode(eq >= 0 ? kv.substring(eq + 1) : kv));
        }
        return out;
    }

    /** The text a person would have typed or said into this address: percent-decoding, plus as a space. */
    static String decode(String part) {
        try {
            return URLDecoder.decode(part.replace("+", " "), "UTF-8");
        } catch (Exception e) {
            return part; // keep the raw text: scanning it is still right
        }
    }

    static String hostOf(String url) {
        String rest = url.trim();
        int i = rest.indexOf("://");
        if (i >= 0) rest = rest.substring(i + 3);
        int end = rest.length();
        for (int k = 0; k < rest.length(); k++) {
            char ch = rest.charAt(k);
            if (ch == '/' || ch == '?' || ch == '#') {
                end = k;
                break;
            }
        }
        String host = rest.substring(0, end).toLowerCase(Locale.ROOT);
        int at = host.lastIndexOf('@');
        if (at >= 0) host = host.substring(at + 1);
        int colon = host.indexOf(':');
        return colon >= 0 ? host.substring(0, colon) : host;
    }

    // ------------------------------------------------------------------ SMS text

    /** Remembers (as hashes) the wording of an SMS that arrived, so none of it can be sent out in a request. */
    public static void noteSms(String body) {
        if (addSms(body)) saveSms();
    }

    /** Many SMS at once (an inbox read): the same hashes as {@link #noteSms}, saved once at the end. */
    public static void noteSmsBodies(List<String> bodies) {
        noteInboxBodies(bodies);
    }

    /**
     * SMS read back from the inbox ("read my messages", the money book's catch-up) were often never seen by the live
     * receivers (they came before install, or while the receivers were off). This notes the recent inbox too: the newest
     * {@link #INBOX_MAX} messages of the last {@link #SMS_KEEP_DAYS} days, as hashes only, on a background thread, at most
     * once every {@link #INBOX_SWEEP_MS}. Needs READ_SMS (never asked for here); without it nothing happens. True when a
     * sweep was started.
     */
    public static boolean sweepInbox(Context context) {
        if (context == null) return false;
        long now = System.currentTimeMillis();
        synchronized (LOCK) {
            if (inboxSweptAt != 0 && now - inboxSweptAt < INBOX_SWEEP_MS) return false;
            inboxSweptAt = now;
        }
        final Context app;
        try {
            Context a = context.getApplicationContext();
            app = a == null ? context : a;
        } catch (RuntimeException e) {
            return false;
        }
        Thread t = new Thread(() -> {
            try {
                noteInboxBodies(readInbox(app, now));
            } catch (RuntimeException | LinkageError e) {
                // no permission, no provider (a test context): the live receivers still note what arrives
            }
        }, "jarvis-sms-guard");
        t.setDaemon(true);
        t.start();
        return true;
    }

    static final long INBOX_SWEEP_MS = 15L * 60_000L;
    static final int INBOX_MAX = 200;
    private static long inboxSweptAt;

    /** Notes several SMS bodies and saves once. */
    static void noteInboxBodies(List<String> bodies) {
        boolean any = false;
        if (bodies != null) for (String b : bodies) any |= addSms(b);
        if (any) saveSms();
    }

    private static List<String> readInbox(Context c, long now) {
        List<String> out = new ArrayList<>();
        if (c.checkSelfPermission(android.Manifest.permission.READ_SMS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return out;
        String since = String.valueOf(now - SMS_KEEP_DAYS * 86_400_000L);
        try (android.database.Cursor cur = c.getContentResolver().query(android.net.Uri.parse("content://sms/inbox"),
                new String[]{"body"}, "date > ?", new String[]{since}, "date DESC")) {
            while (cur != null && cur.moveToNext() && out.size() < INBOX_MAX) {
                String body = cur.getString(0);
                if (body != null) out.add(body);
            }
        }
        return out;
    }

    /** Adds the hashes of one SMS body; true when there were any. */
    private static boolean addSms(String body) {
        List<String> w = words(body);
        List<Integer> hashes = new ArrayList<>();
        // The same List.hashCode copiesSms checks (a 3 or 4 word SMS is one window).
        if (w.size() < WINDOW) {
            if (w.size() >= 3) hashes.add(w.hashCode());
        } else {
            for (int i = 0; i + WINDOW <= w.size(); i++) hashes.add(w.subList(i, i + WINDOW).hashCode());
        }
        if (hashes.isEmpty()) return false;
        long day = System.currentTimeMillis() / 86_400_000L;
        synchronized (SMS_WINDOWS) {
            if (SMS_WINDOWS.size() + hashes.size() > MAX_WINDOWS) dropOldestSms(SMS_WINDOWS.size() + hashes.size() - MAX_WINDOWS);
            for (Integer h : hashes) {
                SMS_WINDOWS.add(h);
                SMS_DAY.put(h, day);
            }
        }
        return true;
    }

    private static void dropOldestSms(int n) {
        synchronized (SMS_DAY) {
            java.util.Iterator<Integer> it = SMS_DAY.keySet().iterator();
            while (n-- > 0 && it.hasNext()) {
                SMS_WINDOWS.remove(it.next());
                it.remove();
            }
        }
        if (SMS_WINDOWS.size() > MAX_WINDOWS) SMS_WINDOWS.clear();
    }

    /** Hashes and their day only, never the text: "h:day,h:day". */
    private static void saveSms() {
        SharedPreferences p;
        synchronized (LOCK) {
            p = prefs;
        }
        if (p == null) return;
        StringBuilder sb = new StringBuilder();
        synchronized (SMS_DAY) {
            for (Map.Entry<Integer, Long> e : SMS_DAY.entrySet()) sb.append(e.getKey()).append(':').append(e.getValue()).append(',');
        }
        try {
            p.edit().putString("sms", sb.toString()).apply();
        } catch (RuntimeException ignored) {
            // memory still has them
        }
    }

    private static void loadSms(SharedPreferences p) {
        long today = System.currentTimeMillis() / 86_400_000L;
        String saved = p.getString("sms", "");
        if (saved == null || saved.isEmpty()) return;
        boolean dropped = false;
        synchronized (SMS_WINDOWS) {
            for (String part : saved.split(",")) {
                int colon = part.indexOf(':');
                if (colon <= 0) continue;
                try {
                    int h = Integer.parseInt(part.substring(0, colon));
                    long day = Long.parseLong(part.substring(colon + 1));
                    if (today - day > SMS_KEEP_DAYS) {
                        dropped = true;
                        continue;
                    }
                    SMS_WINDOWS.add(h);
                    SMS_DAY.put(h, day);
                } catch (NumberFormatException ignored) {
                    // a damaged entry is dropped
                }
            }
        }
        if (dropped) saveSms();
    }

    private static boolean copiesSms(String decoded) {
        if (SMS_WINDOWS.isEmpty()) return false;
        List<String> w = words(decoded);
        if (w.size() >= 3 && SMS_WINDOWS.contains(w.hashCode())) return true;
        for (int i = 0; i + WINDOW <= w.size(); i++) {
            if (SMS_WINDOWS.contains(w.subList(i, i + WINDOW).hashCode())) return true;
        }
        return false;
    }

    private static List<String> words(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        for (String t : text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{M}\\p{N}]+")) if (!t.isEmpty()) out.add(t);
        return out;
    }

    // ------------------------------------------------------------------ the counter

    /** Loads and keeps the counter in the app's own preferences. Call once with any context (idempotent). */
    public static void attach(Context context) {
        if (context == null) return;
        synchronized (LOCK) {
            if (prefs != null) return;
            try {
                prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                since = prefs.getLong("since", since);
                for (String part : prefs.getString("hosts", "").split(";")) addPart(HOSTS, part);
                for (String part : prefs.getString("blocked", "").split(";")) addPart(BLOCKED, part);
                onlineSpeech = prefs.getInt("online_speech", 0);
                if (!prefs.contains("since")) prefs.edit().putLong("since", since).apply();
            } catch (RuntimeException e) {
                prefs = null;
            }
        }
        SharedPreferences p;
        synchronized (LOCK) {
            p = prefs;
        }
        if (p == null) return;
        try {
            loadSms(p);
            // SMS that arrived before this guard was attached (a receiver ran first) are kept too.
            if (!SMS_DAY.isEmpty()) saveSms();
        } catch (RuntimeException ignored) {
            // the SMS memory is a second line of defence
        }
    }

    /**
     * Speech went to Google's online recogniser because offline recognition failed. The voice service calls this, so "what
     * left my phone" can say so honestly (the words themselves are never counted or kept here).
     */
    public static void noteOnlineSpeech() {
        synchronized (LOCK) {
            onlineSpeech++;
            if (prefs != null) {
                try {
                    prefs.edit().putInt("online_speech", onlineSpeech).apply();
                } catch (RuntimeException ignored) {
                    // the counter is a convenience
                }
            }
        }
    }

    private static void addPart(Map<String, Integer> into, String part) {
        int eq = part.lastIndexOf('=');
        if (eq <= 0) return;
        try {
            into.merge(part.substring(0, eq), Integer.parseInt(part.substring(eq + 1)), Integer::sum);
        } catch (NumberFormatException ignored) {
            // a damaged entry is dropped
        }
    }

    private static void countHost(String host) {
        synchronized (LOCK) {
            HOSTS.merge(host, 1, Integer::sum);
            save();
        }
    }

    private static void countBlocked(String reason) {
        synchronized (LOCK) {
            BLOCKED.merge(reason, 1, Integer::sum);
            save();
        }
    }

    private static void save() {
        if (prefs == null) return;
        try {
            prefs.edit().putString("hosts", join(HOSTS)).putString("blocked", join(BLOCKED)).apply();
        } catch (RuntimeException ignored) {
            // the counter is a convenience
        }
    }

    private static String join(Map<String, Integer> m) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : m.entrySet()) sb.append(e.getKey()).append('=').append(e.getValue()).append(';');
        return sb.toString();
    }

    public static Map<String, Integer> hostCounts() {
        synchronized (LOCK) {
            return new LinkedHashMap<>(HOSTS);
        }
    }

    public static int blockedCount() {
        synchronized (LOCK) {
            int n = 0;
            for (int v : BLOCKED.values()) n += v;
            return n;
        }
    }

    public static int totalCount() {
        synchronized (LOCK) {
            int n = 0;
            for (int v : HOSTS.values()) n += v;
            return n;
        }
    }

    /** Forgets the counter ("clear the outbound report"). */
    public static void resetCounts() {
        synchronized (LOCK) {
            HOSTS.clear();
            BLOCKED.clear();
            onlineSpeech = 0;
            since = System.currentTimeMillis();
            if (prefs != null) {
                try {
                    // The SMS hashes are protection, not part of the report: they stay.
                    prefs.edit().remove("hosts").remove("blocked").remove("online_speech").putLong("since", since).apply();
                } catch (RuntimeException ignored) {
                    // convenience only
                }
            }
        }
    }

    /** Test hook: forget everything including the attached store. */
    static void resetForTest() {
        forgetClearedForTest();
        synchronized (LOCK) {
            inboxSweptAt = 0;
            HOSTS.clear();
            BLOCKED.clear();
            prefs = null;
            onlineSpeech = 0;
            since = System.currentTimeMillis();
        }
        SMS_WINDOWS.clear();
        SMS_DAY.clear();
    }

    /** Test hook: forget the memory only (a process restart), keeping nothing but what the preferences hold. */
    static void restartForTest() {
        synchronized (LOCK) {
            HOSTS.clear();
            BLOCKED.clear();
            prefs = null;
        }
        SMS_WINDOWS.clear();
        SMS_DAY.clear();
    }

    // ------------------------------------------------------------------ "what left my phone"

    /** Host names and counts only, never what was asked. {@code days} is how long the counter has been running. */
    public static String report(boolean tamil) {
        Map<String, Integer> hosts = hostCounts();
        int total = totalCount();
        int blocked = blockedCount();
        int online;
        synchronized (LOCK) {
            online = onlineSpeech;
        }
        long days = Math.max(1, (System.currentTimeMillis() - since) / 86_400_000L);
        // Only Jarvis's own web requests pass this door: speech recognition is Google's, and is said separately.
        String speechEn = online > 0
                ? " Separately, when offline speech recognition failed, your voice went to Google's online recogniser " + (online == 1 ? "once" : online + " times") + "."
                : " Speech recognition is Google's: it runs on the phone, but can use Google's online service when offline recognition fails.";
        String speechTa = online > 0
                ? " தனியாக, ஆஃப்லைன் குரல் அறிதல் தோல்வியடைந்தபோது உங்கள் குரல் கூகிளின் ஆன்லைன் சேவைக்கு " + online + " முறை சென்றது."
                : " குரல் அறிதல் கூகிளுடையது: போனிலேயே நடக்கும், ஆனால் ஆஃப்லைன் தோல்வியடைந்தால் கூகிளின் ஆன்லைன் சேவையைப் பயன்படுத்தலாம்.";
        if (total == 0 && blocked == 0) {
            return tamil ? "இதுவரை ஜார்விஸின் சொந்த இணைய கோரிக்கைகள் எதுவும் போகவில்லை." + speechTa
                    : "Jarvis's own web requests: none so far." + speechEn;
        }
        List<Map.Entry<String, Integer>> top = new ArrayList<>(hosts.entrySet());
        Collections.sort(top, (a, b) -> b.getValue() - a.getValue());
        StringBuilder en = new StringBuilder();
        StringBuilder ta = new StringBuilder();
        en.append("Jarvis's own web requests: ").append(total).append(total == 1 ? " request" : " requests").append(" went out in the last ").append(days == 1 ? "day" : days + " days").append(". ");
        ta.append("ஜார்விஸின் சொந்த இணைய கோரிக்கைகள்: கடந்த ").append(days == 1 ? "ஒரு நாளில்" : days + " நாட்களில்").append(' ').append(total).append(" சென்றன. ");
        int n = Math.min(4, top.size());
        for (int i = 0; i < n; i++) {
            String h = top.get(i).getKey();
            int c = top.get(i).getValue();
            en.append(h).append(' ').append(c).append(i < n - 1 ? ", " : ". ");
            ta.append(h).append(' ').append(c).append(i < n - 1 ? ", " : ". ");
        }
        if (top.size() > n) {
            en.append("And ").append(top.size() - n).append(" other sites. ");
            ta.append("மேலும் ").append(top.size() - n).append(" தளங்கள். ");
        }
        if (blocked > 0) {
            en.append(blocked).append(blocked == 1 ? " request was" : " requests were").append(" stopped on the phone because it held something private. ");
            ta.append(blocked).append(" கோரிக்கைகள் ரகசியமான ஒன்று இருந்ததால் போனிலேயே நிறுத்தப்பட்டன. ");
        }
        en.append("I keep only the site names and the counts, never what was asked.").append(speechEn);
        ta.append("தளப் பெயர்களையும் எண்ணிக்கையையும் மட்டுமே வைத்திருக்கிறேன், கேட்டதை அல்ல.").append(speechTa);
        return tamil ? ta.toString().trim() : en.toString().trim();
    }
}
