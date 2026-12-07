package com.example.voiceassistant.features.geo;

import java.util.List;
import java.util.function.Consumer;

/**
 * What the place-reminder conversations need from the phone. {@link AndroidGeoBackend} is the real
 * one; tests use a fake, so {@link GeoFlows} runs on a plain JVM. Callbacks arrive on the main thread.
 */
interface GeoBackend {
    boolean hasFineLocation();

    /** "Allow all the time" (always true below Android 10). */
    boolean hasBackgroundLocation();

    /** The saved place, or null. */
    SavedPlace place(String key);

    /** Saves (or moves) a place; its alert is registered again when reminders use it. */
    void savePlace(SavedPlace place);

    List<PlaceReminder> reminders();

    /** Stores the reminder and starts watching its place. */
    void addReminder(PlaceReminder reminder);

    /** Deletes it, and stops watching the place when nothing else uses it. */
    void removeReminder(String id);

    void markFired(String id, long when);

    /** Brings the reminder up again in {@code minutes}, wherever the user is. */
    void snooze(PlaceReminder reminder, int minutes);

    /** {lat, lon, accuracyMetres}, or null when no position could be found. */
    void currentLocation(Consumer<double[]> callback);

    /** Looks a spoken place up (network); the result has key "" and a short label, or null. */
    void geocode(String query, Consumer<SavedPlace> callback);

    /** Opens Jarvis's page in Android settings (Permissions → Location → Allow all the time). */
    boolean openLocationSettings();

    long now();

    String newId();
}
