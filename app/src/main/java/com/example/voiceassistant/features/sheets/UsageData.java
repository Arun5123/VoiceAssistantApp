package com.example.voiceassistant.features.sheets;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/** Per-day, per-app foreground time plus app names. Plain data. Pure Java. */
public final class UsageData {
    public final Map<LocalDate, Map<String, Long>> days = new TreeMap<>();
    public final Map<String, String> labels = new HashMap<>();

    public String label(String pkg) {
        String l = labels.get(pkg);
        return l == null || l.isEmpty() ? pkg : l;
    }

    /** The first day with any data, or null. */
    public LocalDate earliest() {
        for (LocalDate d : days.keySet()) return d;
        return null;
    }

    public boolean isEmpty() {
        return days.isEmpty();
    }
}
