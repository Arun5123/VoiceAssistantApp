package com.example.voiceassistant.features.world;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.answers.Http;
import com.example.voiceassistant.features.honesty.Feed;
import com.example.voiceassistant.features.honesty.Sources;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the four Google News feeds (World, India, Tamil Nadu, Business: the same free RSS the news answers use, through the
 * same Feed / OutboundGuard door), analyses on the phone, keeps the 30-day record and the last markets look, then lets the
 * notifier and the widget know. Background thread only. Never throws.
 */
public final class WorldRefresh {
    private WorldRefresh() {}

    private static final String TAG = "WorldRefresh";
    private static final String LOCALE = "hl=en-IN&gl=IN&ceid=IN:en";
    static final int PER_FEED = 40;
    /** A refresh within this time of the last one is skipped (the screen opens often). */
    public static final long MIN_GAP_MS = 5 * 60_000L;
    private static final Object RUN = new Object();

    static String[][] feeds() {
        return new String[][]{
                {WorldItem.WORLD, "https://news.google.com/rss/topics/CAAqKggKIiRDQkFTRlFvSUwyMHZNRGx1YlY4U0JXVnVMVWxPR2dKSlRpZ0FQAQ?" + LOCALE},
                {WorldItem.INDIA, "https://news.google.com/rss/topics/CAAqJQgKIh9DQkFTRVFvSUwyMHZNRE55YXpBU0JXVnVMVWxPS0FBUAE?" + LOCALE},
                {WorldItem.TN, "https://news.google.com/rss/search?q=" + Http.enc("Tamil Nadu when:1d") + "&" + LOCALE},
                {WorldItem.BUSINESS, "https://news.google.com/rss/topics/CAAqKggKIiRDQkFTRlFvSUwyMHZNRGx6TVdZU0JXVnVMVWxPR2dKSlRpZ0FQAQ?" + LOCALE}};
    }

    /**
     * One refresh. {@code force} ignores the five-minute gap; {@code notify} lets breaking stories post notifications.
     * Returns how many new headlines were added (0 when nothing was read).
     */
    public static int run(Context ctx, boolean force, boolean notify) {
        synchronized (RUN) {
            try {
                Context app = ctx.getApplicationContext();
                long now = System.currentTimeMillis();
                if (!force && now - WorldStore.lastRefresh(app) < MIN_GAP_MS) return 0;
                List<WorldItem> fresh = new ArrayList<>();
                for (String[] f : feeds()) {
                    String xml = Feed.get(Sources.NEWS, f[1]);
                    fresh.addAll(WorldRss.parse(xml, f[0], now, PER_FEED));
                }
                List<WorldItem> old = WorldStore.load(app);
                int before = old.size();
                int added = 0;
                if (!fresh.isEmpty()) {
                    List<WorldItem> merged = WorldLog.merge(old, fresh, now);
                    added = Math.max(0, merged.size() - before);
                    WorldStore.save(app, merged);
                    WorldStore.markRefreshed(app, now);
                    old = merged;
                }
                try {
                    com.example.voiceassistant.features.markets.MarketsRunner.refreshCityGold(app);
                } catch (RuntimeException e) {
                    Log.w(TAG, "city gold read failed", e);
                }
                try {
                    WorldMarkets.Data md = WorldMarkets.load(app);
                    if (!md.isEmpty()) WorldStore.saveMarkets(app, md);
                } catch (RuntimeException e) {
                    Log.w(TAG, "markets look failed", e);
                }
                if (notify && !fresh.isEmpty()) WorldNotifier.breaking(app, old, now);
                WorldWidgetProvider.refreshAll(app);
                return added;
            } catch (RuntimeException e) {
                Log.w(TAG, "refresh failed", e);
                return 0;
            }
        }
    }
}
