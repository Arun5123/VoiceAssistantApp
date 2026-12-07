package com.example.voiceassistant.features.perms;

import java.util.List;
import java.util.Set;

/** When the Permissions centre opens by itself: the first run, and then at most once a day while something the owner chose is off. Pure. */
public final class PermsPrompt {
    private PermsPrompt() {}

    public static final long DAY_MS = 24L * 60 * 60 * 1000;

    /** Items the owner chose earlier that are off now and were not marked "don't ask". */
    public static int offChosen(List<PermCatalog.Row> rows, Set<String> chosen, Set<String> dontAsk) {
        int n = 0;
        for (PermCatalog.Row r : rows) {
            if (r.granted) continue;
            if (chosen == null || !chosen.contains(r.item.id)) continue;
            if (dontAsk != null && dontAsk.contains(r.item.id)) continue;
            n++;
        }
        return n;
    }

    /**
     * @param firstRunDone  the centre has been shown at least once
     * @param offChosen     see {@link #offChosen}
     * @param anyOff        anything at all is off (for the first run: nothing to show when all is on)
     * @param lastShownMs   when it last opened by itself (0 = never)
     */
    public static boolean shouldShow(boolean firstRunDone, int offChosen, boolean anyOff, long lastShownMs, long nowMs) {
        if (!firstRunDone) return anyOff;
        if (offChosen <= 0) return false;
        return lastShownMs <= 0 || nowMs - lastShownMs >= DAY_MS;
    }
}
