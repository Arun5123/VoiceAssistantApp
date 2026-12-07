package com.example.voiceassistant.features.geo;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** The real {@link GeoBackend}: the feature's store, LocationManager alerts, Nominatim, and Jarvis alarms. */
final class AndroidGeoBackend implements GeoBackend {
    static final String EXTRA_SNOOZE_ID = "geo_snooze_id";
    private static final int SNOOZE_CODE_BASE = 0x6E010000;

    private final Context context;

    AndroidGeoBackend(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override
    public boolean hasFineLocation() {
        return Fences.hasFine(context);
    }

    @Override
    public boolean hasBackgroundLocation() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return hasFineLocation();
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public SavedPlace place(String key) {
        return GeoStore.place(context, key);
    }

    @Override
    public void savePlace(SavedPlace place) {
        GeoStore.savePlace(context, place);
        if (inUse(place.key, null)) Fences.register(context, place); // the place moved: watch the new spot
    }

    @Override
    public List<PlaceReminder> reminders() {
        return GeoStore.reminders(context);
    }

    @Override
    public void addReminder(PlaceReminder reminder) {
        boolean watched = inUse(reminder.placeKey, null) && Fences.isRegistered(context, reminder.placeKey);
        List<PlaceReminder> all = new ArrayList<>(GeoStore.reminders(context));
        all.add(reminder);
        GeoStore.saveReminders(context, all);
        if (!watched) {
            SavedPlace p = GeoStore.place(context, reminder.placeKey);
            if (p != null) Fences.register(context, p);
        }
    }

    @Override
    public void removeReminder(String id) {
        List<PlaceReminder> all = new ArrayList<>(GeoStore.reminders(context));
        String key = null;
        for (int i = all.size() - 1; i >= 0; i--) {
            if (all.get(i).id.equals(id)) key = all.remove(i).placeKey;
        }
        GeoStore.saveReminders(context, all);
        cancelSnooze(context, id);
        if (key != null && !inUse(key, null)) Fences.unregister(context, key);
    }

    @Override
    public void markFired(String id, long when) {
        List<PlaceReminder> all = new ArrayList<>(GeoStore.reminders(context));
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id.equals(id)) all.set(i, all.get(i).fired(when));
        }
        GeoStore.saveReminders(context, all);
    }

    @Override
    public void snooze(PlaceReminder reminder, int minutes) {
        long at = now() + minutes * 60_000L;
        GeoStore.setSnooze(context, reminder.id, at); // kept, so a reboot doesn't lose it
        scheduleSnooze(context, reminder.id, at);
    }

    private static void scheduleSnooze(Context context, String id, long at) {
        Intent extras = new Intent().putExtra(EXTRA_SNOOZE_ID, id);
        Jarvis.scheduleAt(context, GeoReceiver.class, snoozeCode(id), at, extras);
    }

    static void cancelSnooze(Context context, String id) {
        GeoStore.setSnooze(context, id, 0);
        Jarvis.cancel(context, GeoReceiver.class, snoozeCode(id));
    }

    /** After a reboot every alarm is gone: book the snoozes again (overdue ones in a minute). */
    static void rescheduleSnoozes(Context context) {
        Context app = context.getApplicationContext();
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (PlaceReminder r : GeoStore.reminders(app)) ids.add(r.id);
        long soon = System.currentTimeMillis() + 60_000L;
        for (java.util.Map.Entry<String, Long> e : GeoStore.snoozes(app).entrySet()) {
            if (!ids.contains(e.getKey())) {
                GeoStore.setSnooze(app, e.getKey(), 0);
            } else {
                scheduleSnooze(app, e.getKey(), Math.max(e.getValue(), soon));
            }
        }
    }

    @Override
    public void currentLocation(Consumer<double[]> callback) {
        CurrentLocation.find(context, callback);
    }

    @Override
    public void geocode(String query, Consumer<SavedPlace> callback) {
        new Thread(() -> {
            Location near = CurrentLocation.lastKnown(context);
            SavedPlace found = Nominatim.search(query, near == null ? null : new double[]{near.getLatitude(), near.getLongitude()});
            MainThread.get().post(() -> callback.accept(found));
        }, "geo-lookup").start();
    }

    @Override
    public boolean openLocationSettings() {
        try {
            context.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.getPackageName(), null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    public long now() {
        return System.currentTimeMillis();
    }

    @Override
    public String newId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private boolean inUse(String key, String exceptId) {
        for (PlaceReminder r : GeoStore.reminders(context)) {
            if (r.placeKey.equals(key) && !r.id.equals(exceptId)) return true;
        }
        return false;
    }

    static int snoozeCode(String id) {
        return SNOOZE_CODE_BASE | (id.hashCode() & 0xFFFF);
    }
}
