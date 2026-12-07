package com.example.voiceassistant.features.phonehealth;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/** Picks the apps worth talking about: cache hogs, today's heavy users and apps unused for a month. */
final class AppPicks {
    private AppPicks() {}

    static final long DAY = 24L * 60 * 60 * 1000;
    static final int UNUSED_DAYS = 30;
    /** Caches smaller than this aren't worth a trip to Settings. */
    static final long MIN_CACHE = 50 * Sizes.MB;
    static final int MAX_CACHE_APPS = 5;

    /** Apps with the biggest caches (at least {@link #MIN_CACHE}), biggest first, never {@code own}. */
    static List<AppStat> cacheHogs(List<AppStat> apps, String own) {
        List<AppStat> out = new ArrayList<>();
        for (AppStat a : apps) {
            if (a.pkg.equals(own) || a.cacheBytes < MIN_CACHE) continue;
            out.add(a);
        }
        out.sort(Comparator.comparingLong((AppStat a) -> a.cacheBytes).reversed());
        return out.size() > MAX_CACHE_APPS ? new ArrayList<>(out.subList(0, MAX_CACHE_APPS)) : out;
    }

    static long totalCache(List<AppStat> apps) {
        long t = 0;
        for (AppStat a : apps) if (a.cacheBytes > 0) t += a.cacheBytes;
        return t;
    }

    /** Today's top foreground apps (at least 5 minutes), most used first, at most {@code max}. */
    static List<AppStat> topForeground(List<AppStat> apps, Set<String> ignore, int max) {
        List<AppStat> out = new ArrayList<>();
        for (AppStat a : apps) {
            if (ignore.contains(a.pkg) || a.foregroundTodayMs < 5 * 60_000L) continue;
            out.add(a);
        }
        out.sort(Comparator.comparingLong((AppStat a) -> a.foregroundTodayMs).reversed());
        return out.size() > max ? new ArrayList<>(out.subList(0, max)) : out;
    }

    /**
     * Apps that ran a long time in the background today (a foreground service for 30+ minutes while
     * opened for less than a third of that): music, location and sync that keep running.
     */
    static List<AppStat> backgroundRunners(List<AppStat> apps, Set<String> ignore, int max) {
        List<AppStat> out = new ArrayList<>();
        for (AppStat a : apps) {
            if (ignore.contains(a.pkg) || a.serviceTodayMs < 30 * 60_000L) continue;
            if (a.foregroundTodayMs * 3 > a.serviceTodayMs) continue;
            out.add(a);
        }
        out.sort(Comparator.comparingLong((AppStat a) -> a.serviceTodayMs).reversed());
        return out.size() > max ? new ArrayList<>(out.subList(0, max)) : out;
    }

    /**
     * User-installed apps not opened for {@link #UNUSED_DAYS} days (and installed longer ago than
     * that), longest unused first; biggest first among the never-used. Never system apps or {@code ignore}.
     */
    static List<AppStat> unused(List<AppStat> apps, Set<String> ignore, long now) {
        long cutoff = now - UNUSED_DAYS * DAY;
        List<AppStat> out = new ArrayList<>();
        for (AppStat a : apps) {
            if (a.system || ignore.contains(a.pkg)) continue;
            if (a.installedAt > cutoff) continue;
            if (a.lastUsed > cutoff) continue;
            out.add(a);
        }
        out.sort((x, y) -> {
            if (x.lastUsed != y.lastUsed) return Long.compare(x.lastUsed, y.lastUsed);
            return Long.compare(y.totalBytes, x.totalBytes);
        });
        return out;
    }

    /** Whole days since {@code lastUsed}, or -1 when it was never seen in the usage history. */
    static int daysUnused(AppStat a, long now) {
        if (a.lastUsed <= 0) return -1;
        return (int) ((now - a.lastUsed) / DAY);
    }
}
