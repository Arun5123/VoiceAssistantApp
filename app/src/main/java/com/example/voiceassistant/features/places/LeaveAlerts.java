package com.example.voiceassistant.features.places;

import android.Manifest;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.provider.CalendarContract;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.voiceassistant.ApplicationClass;
import com.example.voiceassistant.R;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.services.VoiceAssistantService;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * "Leave in 10 minutes for the doctor appointment at 3 PM, about 25 minutes by road." Every 15
 * minutes, calendar events with a place in the next three hours are checked; the drive time
 * comes from OpenStreetMap routing (free), or 30 minutes when it can't be worked out.
 */
public final class LeaveAlerts {
    private LeaveAlerts() {}

    private static final String TAG = "LeaveAlerts";
    private static final String PREFS = "feature_leave";
    private static final long CHECK_EVERY_MS = 15 * 60_000L;
    private static final long LOOK_AHEAD_MS = 3 * 3600_000L;
    private static final long BUFFER_MS = 10 * 60_000L;
    private static final long DEFAULT_TRAVEL_MS = 30 * 60_000L;
    private static final int REQUEST = 0x1EAE;

    /** An upcoming event with a place to go to. */
    public static final class Trip {
        public final long eventId;
        public final String title;
        public final String place;
        public final long begin;
        /** Road time in ms, or -1 when unknown. */
        public long travelMs = -1;

        Trip(long eventId, String title, String place, long begin) {
            this.eventId = eventId;
            this.title = title;
            this.place = place;
            this.begin = begin;
        }

        public long leaveAt() {
            return begin - (travelMs > 0 ? travelMs : DEFAULT_TRAVEL_MS) - BUFFER_MS;
        }
    }

    /** Books the next check (from app start, boot, and after each check). */
    public static void schedule(Context context) {
        AlarmManager am = context.getSystemService(AlarmManager.class);
        if (am == null) return;
        PendingIntent pi = PendingIntent.getBroadcast(context, REQUEST, new Intent(context, Receiver.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + CHECK_EVERY_MS, pi);
    }

    public static class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            PendingResult result = goAsync();
            Context app = context.getApplicationContext();
            new Thread(() -> {
                try {
                    check(app);
                } catch (RuntimeException e) {
                    Log.e(TAG, "Check failed", e);
                } finally {
                    schedule(app);
                    result.finish();
                }
            }, "leave-alerts").start();
        }
    }

    /** Alerts for every trip whose time to leave is within the next check. Network: call off the main thread. */
    static void check(Context context) {
        long now = System.currentTimeMillis();
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        for (Trip t : upcoming(context, now)) {
            String key = t.eventId + "@" + t.begin;
            if (prefs.getBoolean(key, false)) continue;
            t.travelMs = travelTime(context, t.place);
            if (now < t.leaveAt() - CHECK_EVERY_MS) continue; // the next check is soon enough
            prefs.edit().putBoolean(key, true).apply();
            alert(context, t, now);
        }
    }

    /** Events with a location starting in the next three hours (not all-day ones). */
    static List<Trip> upcoming(Context context, long now) {
        List<Trip> out = new ArrayList<>();
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            return out;
        }
        Uri.Builder b = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(b, now);
        ContentUris.appendId(b, now + LOOK_AHEAD_MS);
        String[] cols = {CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE,
                CalendarContract.Instances.EVENT_LOCATION, CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY};
        try (Cursor c = context.getContentResolver().query(b.build(), cols, null, null, CalendarContract.Instances.BEGIN)) {
            while (c != null && c.moveToNext()) {
                String place = c.getString(2);
                if (place == null || place.trim().isEmpty() || c.getInt(4) == 1 || c.getLong(3) < now) continue;
                out.add(new Trip(c.getLong(0), c.getString(1) == null ? "Event" : c.getString(1), place.trim(), c.getLong(3)));
            }
        } catch (SecurityException | IllegalArgumentException e) {
            Log.w(TAG, "Calendar unavailable: " + e.getMessage());
        }
        return out;
    }

    /** Road time from the last known position to the place, or -1. */
    static long travelTime(Context context, String place) {
        Location here = lastKnown(context);
        if (here == null) return -1;
        PlacesClient client = new PlacesClient(context);
        Place to = client.geocode(place, new double[]{here.getLatitude(), here.getLongitude()});
        if (to == null) return -1;
        double[] route = client.route(here.getLatitude(), here.getLongitude(), to.lat, to.lon);
        return route == null ? -1 : (long) (route[1] * 1000);
    }

    private static Location lastKnown(Context context) {
        if (!LocationFinder.hasCoarse(context)) return null;
        LocationManager lm = context.getSystemService(LocationManager.class);
        if (lm == null) return null;
        Location best = null;
        try {
            for (String p : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
        } catch (SecurityException e) {
            return null; // no background location access
        }
        return best;
    }

    /** "Leave in 10 minutes for Doctor appointment at 3:00 PM (about 25 minutes by road)." */
    public static String text(Trip t, long now, boolean tamil) {
        long mins = Math.max(0, Math.round((t.leaveAt() - now) / 60_000.0));
        String at = new SimpleDateFormat("h:mm a", Locale.ENGLISH).format(new Date(t.begin));
        String travel = t.travelMs > 0 ? Math.max(1, Math.round(t.travelMs / 60_000.0)) + "" : null;
        if (tamil) {
            return (mins == 0 ? "இப்போதே கிளம்புங்கள்" : mins + " நிமிடத்தில் கிளம்புங்கள்") + ": " + t.title + ", " + at + ", " + t.place
                    + (travel != null ? ". பயணம் சுமார் " + travel + " நிமிடம்." : ".");
        }
        return (mins == 0 ? "Time to leave" : "Leave in " + mins + " minute" + (mins == 1 ? "" : "s")) + " for " + t.title
                + " at " + at + ", " + t.place + (travel != null ? ". It's about " + travel + " minutes by road." : ".");
    }

    private static void alert(Context context, Trip t, long now) {
        String text = text(t, now, false);
        Log.i(TAG, text);
        MainThread.get().post(() -> VoiceAssistantService.announce(text));
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        Intent nav = new Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(t.place)))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent navigate = PendingIntent.getActivity(context, (int) t.eventId, nav, PendingIntent.FLAG_IMMUTABLE);
        try {
            NotificationManagerCompat.from(context).notify(0x1EA0 + (int) (t.eventId % 1000), new NotificationCompat.Builder(context,
                    ApplicationClass.CHANNEL_REMINDERS)
                    .setSmallIcon(R.drawable.ic_mic)
                    .setContentTitle("Time to leave: " + t.title)
                    .setContentText(text)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                    .setContentIntent(navigate)
                    .addAction(0, "Navigate", navigate)
                    .setAutoCancel(true)
                    .build());
        } catch (SecurityException ignored) {
            // permission revoked meanwhile
        }
    }
}
