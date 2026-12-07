package com.example.voiceassistant.features.phonehealth;

/** One installed app as the health check sees it (sizes are -1 when unknown). */
final class AppStat {
    final String pkg;
    final String label;
    final boolean system;
    final long installedAt;
    /** Last time it was in front, 0 when never seen in the usage history. */
    final long lastUsed;
    final long foregroundTodayMs;
    /** Foreground-service time today (music, location, sync running in the background). */
    final long serviceTodayMs;
    final long cacheBytes;
    final long totalBytes;

    AppStat(String pkg, String label, boolean system, long installedAt, long lastUsed,
            long foregroundTodayMs, long serviceTodayMs, long cacheBytes, long totalBytes) {
        this.pkg = pkg;
        this.label = label == null || label.isEmpty() ? pkg : label;
        this.system = system;
        this.installedAt = installedAt;
        this.lastUsed = lastUsed;
        this.foregroundTodayMs = foregroundTodayMs;
        this.serviceTodayMs = serviceTodayMs;
        this.cacheBytes = cacheBytes;
        this.totalBytes = totalBytes;
    }
}
