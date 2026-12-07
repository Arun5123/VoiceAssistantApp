package com.example.voiceassistant.features.phonehealth;

import java.util.ArrayList;
import java.util.List;

/**
 * The "fix it" steps that apply to a snapshot, in the order they're offered. Each is asked about
 * separately and needs its own yes; steps that open a system screen come last.
 */
final class FixPlan {
    enum Step {
        /** Jarvis's own cache: cleared directly. */
        OWN_CACHE,
        /** Other apps' caches: App info > Storage > Clear cache, tapped through accessibility. */
        APP_CACHES,
        /** Old large downloads: listed, then moved to the bin (recoverable) after a yes. */
        OLD_DOWNLOADS,
        /** Duplicate WhatsApp media: listed, then moved to the bin after a yes. */
        DUPLICATES,
        /** Apps unused for 30+ days: Android's uninstall dialog, one app at a time. */
        UNUSED_APPS,
        /** Battery usage / optimisation settings. */
        BATTERY_SETTINGS,
        /** Usage access, without which caches and app use can't be read. */
        USAGE_ACCESS
    }

    static final long MIN_OWN_CACHE = 2 * Sizes.MB;

    private FixPlan() {}

    static List<Step> steps(Snapshot s, PhoneHealthCommand.Kind kind) {
        boolean all = kind == PhoneHealthCommand.Kind.REPORT || kind == PhoneHealthCommand.Kind.CLEAN;
        List<Step> out = new ArrayList<>();
        boolean caches = all || kind == PhoneHealthCommand.Kind.CACHES;
        boolean files = all || kind == PhoneHealthCommand.Kind.FILES;
        if (caches && s.ownCacheBytes >= MIN_OWN_CACHE) out.add(Step.OWN_CACHE);
        if (caches && s.usageAccess && !s.cacheHogs().isEmpty()) out.add(Step.APP_CACHES);
        if (files && !s.oldDownloads().isEmpty()) out.add(Step.OLD_DOWNLOADS);
        if (files && !s.duplicates.isEmpty()) out.add(Step.DUPLICATES);
        if ((all || kind == PhoneHealthCommand.Kind.UNUSED) && s.usageAccess && !s.unused().isEmpty()) out.add(Step.UNUSED_APPS);
        if (kind == PhoneHealthCommand.Kind.BATTERY || (kind == PhoneHealthCommand.Kind.REPORT && batteryWorth(s))) {
            out.add(Step.BATTERY_SETTINGS);
        }
        boolean needsUsage = kind != PhoneHealthCommand.Kind.FILES && kind != PhoneHealthCommand.Kind.EMPTY_BIN
                && kind != PhoneHealthCommand.Kind.RESTORE;
        if (needsUsage && !s.usageAccess) out.add(Step.USAGE_ACCESS);
        return out;
    }

    /** Battery settings are offered from the full report only when something looks off. */
    static boolean batteryWorth(Snapshot s) {
        return (s.batteryHealth != 2 && s.batteryHealth != 1) || (!Double.isNaN(s.batteryTempC) && s.batteryTempC >= 40)
                || !s.backgroundRunners().isEmpty();
    }
}
