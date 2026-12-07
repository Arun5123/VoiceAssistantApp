package com.example.voiceassistant.features.geo;

/** "Buy milk when I reach home": one task tied to arriving at or leaving a saved place. Pure Java. */
final class PlaceReminder {
    final String id;
    final String task;
    final String placeKey;
    final String placeLabel;
    /** True for "when I reach", false for "when I leave". */
    final boolean arrive;
    final long created;
    /** When it was last spoken or shown (0 = never); stops GPS jitter at the edge repeating it. */
    final long lastFired;

    PlaceReminder(String id, String task, String placeKey, String placeLabel, boolean arrive, long created, long lastFired) {
        this.id = id;
        this.task = task;
        this.placeKey = placeKey;
        this.placeLabel = placeLabel;
        this.arrive = arrive;
        this.created = created;
        this.lastFired = lastFired;
    }

    PlaceReminder fired(long when) {
        return new PlaceReminder(id, task, placeKey, placeLabel, arrive, created, when);
    }
}
