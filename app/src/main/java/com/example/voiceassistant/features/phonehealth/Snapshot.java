package com.example.voiceassistant.features.phonehealth;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Everything the health check read from the phone in one go (filled by {@link PhoneProbe}, fakes in tests). */
final class Snapshot {
    long now;
    long totalBytes = -1;
    long freeBytes = -1;

    int batteryPct = -1;
    /** BatteryManager.BATTERY_HEALTH_* (1 unknown, 2 good, 3 overheat, 4 dead, 5 over voltage, 6 failure, 7 cold). */
    int batteryHealth = 1;
    /** Degrees Celsius, or NaN. */
    double batteryTempC = Double.NaN;
    boolean charging;
    int cycles = -1;

    /** Usage access granted: app caches, screen time and last-used dates are known. */
    boolean usageAccess;
    final List<AppStat> apps = new ArrayList<>();
    /** Jarvis's own package, the home screen and system UI: never suggested. */
    final Set<String> ignore = new HashSet<>();
    String ownPackage = "";
    long ownCacheBytes;

    /** Media permission granted: shared files (photos at least) are visible. */
    boolean filesVisible;
    /** Videos and audio are visible too (otherwise only photos and Jarvis's own files are listed). */
    boolean allMediaVisible;
    final List<MediaFile> files = new ArrayList<>();
    /** Extra copies found by fingerprint (filled after {@link FileFinder#duplicateCandidates}). */
    final List<MediaFile> duplicates = new ArrayList<>();

    List<AppStat> cacheHogs() {
        return AppPicks.cacheHogs(apps, ownPackage);
    }

    List<AppStat> unused() {
        return AppPicks.unused(apps, ignore, now);
    }

    List<AppStat> topForeground() {
        return AppPicks.topForeground(apps, ignore, 3);
    }

    List<AppStat> backgroundRunners() {
        return AppPicks.backgroundRunners(apps, ignore, 2);
    }

    List<MediaFile> oldDownloads() {
        return FileFinder.oldBigDownloads(files, now);
    }

    boolean storageLow() {
        return totalBytes > 0 && freeBytes >= 0 && (freeBytes < 5 * Sizes.GB || freeBytes * 10 < totalBytes);
    }
}
