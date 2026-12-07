package com.example.voiceassistant.features.geo;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * In-memory copy of the saved place names and reminder tasks, so {@code matches()} (which has no
 * Context) can tell "cancel the milk reminder" is a place reminder. Filled by {@link GeoStore}. Pure Java.
 */
final class TaskCache {
    private TaskCache() {}

    private static volatile List<String[]> reminders = Collections.emptyList();
    private static volatile Set<String> places = Collections.emptySet();

    /** {task, placeKey} per reminder. */
    static Collection<String[]> reminders() {
        return reminders;
    }

    static Collection<String> places() {
        return places;
    }

    static void setReminders(List<String[]> list) {
        reminders = Collections.unmodifiableList(list);
    }

    static void setPlaces(Set<String> keys) {
        places = Collections.unmodifiableSet(keys);
    }
}
