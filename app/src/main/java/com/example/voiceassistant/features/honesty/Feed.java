package com.example.voiceassistant.features.honesty;

import com.example.voiceassistant.answers.Http;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The one thin adapter in front of every free data source: {@link Http} (and so OutboundGuard) underneath, a last-good copy
 * of each reply with the time it was read, {@link SourceHealth} for failures and back-off. No second provider is ever asked.
 */
public final class Feed {
    private Feed() {}

    /** A reply and when it was read. {@code stale}: a refresh was needed and failed, so this is the last good copy. */
    public static final class Reply {
        public final String body;
        public final long at;
        public final boolean stale;

        Reply(String body, long at, boolean stale) {
            this.body = body;
            this.at = at;
            this.stale = stale;
        }
    }

    /** What actually reads a URL (tests replace it; the phone uses {@link Http#get}). */
    public interface Fetcher {
        String get(String url);
    }

    private static volatile Fetcher fetcher = Http::get;

    public static void setFetcherForTests(Fetcher f) {
        fetcher = f == null ? Http::get : f;
    }

    private static final int KEEP = 48;
    private static final Map<String, Reply> LAST_GOOD = new LinkedHashMap<String, Reply>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Reply> e) {
            return size() > KEEP;
        }
    };

    public static synchronized void clearForTests() {
        LAST_GOOD.clear();
    }

    /** One request with health tracking, no cache: the body, or null when it failed or the source is resting. */
    public static String get(String source, String url) {
        SourceHealth h = SourceHealth.of(source);
        long now = SourceHealth.now();
        if (!h.mayTry(now)) return null;
        String body = fetcher.get(url);
        if (body == null || body.isEmpty()) {
            // Kept on the phone by OutboundGuard on purpose: that is not the source failing.
            if (com.example.voiceassistant.utils.OutboundGuard.verdict(url) != null) return null;
            h.fail(now, "no answer");
            return null;
        }
        h.ok(now);
        return body;
    }

    /**
     * A reply at most {@code maxAgeMs} old from the last-good copy, else a fresh read; when the read fails (or the source rests)
     * and {@code lastGoodOk}, the last good copy of any age marked stale. Null when there is nothing at all.
     */
    public static Reply fetch(String source, String url, long maxAgeMs, boolean lastGoodOk) {
        long now = SourceHealth.now();
        Reply kept;
        synchronized (Feed.class) {
            kept = LAST_GOOD.get(url);
        }
        if (kept != null && maxAgeMs > 0 && now - kept.at <= maxAgeMs) return new Reply(kept.body, kept.at, false);
        String body = get(source, url);
        if (body != null) {
            Reply fresh = new Reply(body, now, false);
            synchronized (Feed.class) {
                LAST_GOOD.put(url, fresh);
            }
            return fresh;
        }
        return lastGoodOk && kept != null ? new Reply(kept.body, kept.at, true) : null;
    }
}
