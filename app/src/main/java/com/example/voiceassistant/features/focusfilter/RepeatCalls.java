package com.example.voiceassistant.features.focusfilter;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Spots a caller trying again: the same number (or name) missed twice within ten minutes means it's
 * probably urgent, so focus mode says it at once instead of holding it.
 */
final class RepeatCalls {
    static final long WINDOW_MS = 10 * 60_000L;

    private final Map<String, List<Long>> missed = new LinkedHashMap<>();

    /** Records a missed call; true when the same caller already missed within the last ten minutes. */
    synchronized boolean missed(String number, String name, long at) {
        prune(at);
        String key = key(number, name);
        if (key.isEmpty()) return false;
        List<Long> times = missed.get(key);
        if (times == null) {
            times = new ArrayList<>();
            missed.put(key, times);
        }
        boolean repeat = false;
        for (long t : times) if (at - t <= WINDOW_MS && at >= t) repeat = true;
        times.add(at);
        return repeat;
    }

    /** How many times this caller missed in the last ten minutes (including the one just recorded). */
    synchronized int count(String number, String name, long now) {
        List<Long> times = missed.get(key(number, name));
        if (times == null) return 0;
        int n = 0;
        for (long t : times) if (now - t <= WINDOW_MS) n++;
        return n;
    }

    private void prune(long now) {
        Iterator<Map.Entry<String, List<Long>>> it = missed.entrySet().iterator();
        while (it.hasNext()) {
            List<Long> times = it.next().getValue();
            times.removeIf(t -> now - t > WINDOW_MS);
            if (times.isEmpty()) it.remove();
        }
    }

    /** The last ten digits, so "+91 98765 43210" and "098765 43210" are one caller; else the name. */
    static String key(String number, String name) {
        String d = number == null ? "" : number.replaceAll("[^0-9]", "");
        if (d.length() >= 5) return d.length() > 10 ? d.substring(d.length() - 10) : d;
        return name == null || name.trim().isEmpty() ? "" : "name:" + name.trim().toLowerCase(Locale.ROOT);
    }
}
