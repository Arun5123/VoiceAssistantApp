package com.example.voiceassistant.features.geo;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.os.Build;

import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.voiceassistant.features.api.Jarvis;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Wakes up when the phone enters or leaves a watched place (or a snoozed reminder is due) and asks
 * "You've reached home. Reminder: buy milk. Done, or remind me again?". When Jarvis can't talk
 * right now (busy, in a call, not running) it posts a notification instead.
 */
public class GeoReceiver extends BroadcastReceiver {
    private static final int NOTIFY_BASE = 0x6E020000;

    @Override
    public void onReceive(Context context, Intent intent) {
        Context app = context.getApplicationContext();
        long now = System.currentTimeMillis();
        List<PlaceReminder> all = GeoStore.reminders(app);

        String snoozeId = intent.getStringExtra(AndroidGeoBackend.EXTRA_SNOOZE_ID);
        if (snoozeId != null) {
            // Reminders snoozed together come up together; the others' alarms then find nothing to do.
            Map<String, Long> snoozes = GeoStore.snoozes(app);
            List<String> group = TriggerRules.snoozeGroup(snoozes, snoozeId);
            List<PlaceReminder> due = new ArrayList<>();
            for (String id : group) {
                AndroidGeoBackend.cancelSnooze(app, id);
                for (PlaceReminder r : all) if (r.id.equals(id)) due.add(r);
            }
            if (!due.isEmpty()) deliver(app, due, true, now);
            return;
        }
        String key = intent.getStringExtra(Fences.EXTRA_PLACE);
        if (key == null || !intent.hasExtra(LocationManager.KEY_PROXIMITY_ENTERING)) return;
        boolean entering = intent.getBooleanExtra(LocationManager.KEY_PROXIMITY_ENTERING, false);
        Boolean wasInside = GeoStore.inside(app, key);
        GeoStore.setInside(app, key, entering);
        List<PlaceReminder> due = TriggerRules.due(all, key, entering, now, GeoStore.registeredAt(app, key), wasInside);
        if (!due.isEmpty()) deliver(app, due, false, now);
    }

    private static void deliver(Context app, List<PlaceReminder> due, boolean snoozed, long now) {
        AndroidGeoBackend b = new AndroidGeoBackend(app);
        for (PlaceReminder r : due) b.markFired(r.id, now);
        List<PlaceReminder> copy = new ArrayList<>(due);
        if (Jarvis.converse(c -> GeoFlows.trigger(c, b, copy, snoozed))) return;

        // Can't talk now: the notification is the reminder, like a timed reminder that fires while Jarvis is busy.
        // Without notifications it would be lost, so it stays for the next visit instead.
        if (!canNotify(app)) return;
        PlaceReminder first = copy.get(0);
        boolean tamil = Jarvis.tamil(app);
        String title = snoozed ? (tamil ? "நினைவூட்டல்" : "Reminder")
                : tamil ? GeoText.eventTamil(first.placeKey, first.placeLabel, first.arrive)
                : GeoText.event(first.placeKey, first.placeLabel, first.arrive);
        String text = tamil ? GeoText.tasksTamil(copy) : GeoText.tasks(copy);
        Jarvis.notify(app, NOTIFY_BASE | (first.id.hashCode() & 0xFFFF), title, text);
        for (PlaceReminder r : copy) b.removeReminder(r.id);
    }

    private static boolean canNotify(Context app) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        return NotificationManagerCompat.from(app).areNotificationsEnabled();
    }
}
