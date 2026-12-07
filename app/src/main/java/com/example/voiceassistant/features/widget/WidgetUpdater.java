package com.example.voiceassistant.features.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;
import android.widget.RemoteViews;

import com.example.voiceassistant.activities.AssistActivity;
import com.example.voiceassistant.activities.MainActivity;
import com.example.voiceassistant.features.api.Jarvis;

import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Redraws the Jarvis home-screen widget. Call {@link #refresh(Context)} after reminders or the
 * water count change; it is cheap, safe from any thread and does nothing when no widget is placed.
 * The widget also redraws itself a minute after the next reminder rings, after midnight and every 30 minutes.
 */
public final class WidgetUpdater {
    private static final String TAG = "WidgetUpdater";
    /** Alarm request code for the widget's own redraw (unique among features). */
    static final int TICK_REQUEST = 57_900_001;
    static final String EXTRA_TICK = "widget_tick";
    static final String ACTION_PINNED = "com.example.voiceassistant.features.widget.PINNED";

    /** Built-in one-time reminders: id -> {"text","at"} (utils/ReminderScheduler). */
    private static final String REMINDER_PREFS = "Reminders";
    /** Repeating reminders: id -> {"text","ta","rec","next"} (features/routines/RoutineStore). */
    private static final String ROUTINE_PREFS = "RoutineReminders";
    /** Water: "water_day" (LocalDate epoch day) and "water_glasses" (features/health/HealthStore). */
    private static final String HEALTH_PREFS = "feature_health";

    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "jarvis-widget");
        t.setDaemon(true);
        return t;
    });

    /**
     * A redraw is queued and hasn't started reading yet: further calls ride along with it, so a
     * burst (RoutineScheduler.rescheduleAll saves every routine at boot) redraws once, not N times.
     */
    private static final AtomicBoolean QUEUED = new AtomicBoolean();

    private WidgetUpdater() {}

    /** Redraws every Jarvis widget in the background. */
    public static void refresh(Context context) {
        refresh(context, null);
    }

    /** Same, then runs {@code done} (from the background thread) so a receiver can finish its goAsync(). */
    static void refresh(Context context, Runnable done) {
        if (context == null) {
            if (done != null) done.run();
            return;
        }
        Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        if (!claim(done)) return;
        IO.execute(() -> {
            started(done);
            try {
                update(app);
            } catch (RuntimeException e) {
                Log.w(TAG, "Widget refresh failed", e);
            } finally {
                if (done != null) done.run();
            }
        });
    }

    /**
     * Whether this call needs its own redraw: false while a plain one is queued and not started,
     * since that one reads everything when it starts. A receiver's call (with {@code done}) always runs.
     */
    static boolean claim(Runnable done) {
        return done != null || !QUEUED.getAndSet(true);
    }

    /** A redraw is starting to read: later changes need a new one. */
    static void started(Runnable done) {
        if (done == null) QUEUED.set(false);
    }

    static int[] widgetIds(Context context) {
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(context);
            return mgr == null ? new int[0] : mgr.getAppWidgetIds(new ComponentName(context, JarvisWidgetProvider.class));
        } catch (RuntimeException e) {
            return new int[0];
        }
    }

    static boolean canPin(Context context) {
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(context);
            return mgr != null && mgr.isRequestPinAppWidgetSupported();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Asks the launcher to place a widget; it shows its own confirmation, then calls back ACTION_PINNED. */
    static boolean requestPin(Context context) {
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(context);
            if (mgr == null || !mgr.isRequestPinAppWidgetSupported()) return false;
            // Mutable so the launcher can add the new widget id; explicit, so that is allowed on Android 14+.
            PendingIntent done = PendingIntent.getBroadcast(context, 3,
                    new Intent(context, JarvisWidgetProvider.class).setAction(ACTION_PINNED),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
            return mgr.requestPinAppWidget(new ComponentName(context, JarvisWidgetProvider.class), null, done);
        } catch (RuntimeException e) {
            Log.w(TAG, "Pin request failed", e);
            return false;
        }
    }

    private static void update(Context app) {
        int[] ids = widgetIds(app);
        if (ids.length == 0) {
            Jarvis.cancel(app, JarvisWidgetProvider.class, TICK_REQUEST);
            return;
        }
        boolean tamil = false;
        try {
            tamil = Jarvis.tamil(app);
        } catch (RuntimeException ignored) {
            // settings unreadable: English
        }
        long now = System.currentTimeMillis();
        TimeZone tz = TimeZone.getDefault();
        SharedPreferences health = app.getSharedPreferences(HEALTH_PREFS, Context.MODE_PRIVATE);
        long waterDay = -1;
        int glasses = 0;
        try {
            waterDay = health.getLong("water_day", -1);
            glasses = health.getInt("water_glasses", 0);
        } catch (ClassCastException ignored) {
            // a different format: show 0
        }
        // HealthStore stamps the count with LocalDate.now().toEpochDay(); an older stamp means none today.
        int water = WidgetModel.waterToday(waterDay, glasses, LocalDate.now().toEpochDay());
        WidgetModel m = WidgetModel.build(reminders(app, tamil), water, now, tz, tamil);

        RemoteViews views = views(app, m, tamil);
        if (views == null) return;
        AppWidgetManager.getInstance(app).updateAppWidget(ids, views);
        Jarvis.scheduleAt(app, JarvisWidgetProvider.class, TICK_REQUEST, m.refreshAt, new Intent().putExtra(EXTRA_TICK, true));
    }

    /** One-time and repeating reminders still to come. */
    private static List<WidgetModel.Reminder> reminders(Context app, boolean tamil) {
        List<WidgetModel.Reminder> out = new ArrayList<>();
        for (Map.Entry<String, ?> e : app.getSharedPreferences(REMINDER_PREFS, Context.MODE_PRIVATE).getAll().entrySet()) {
            try {
                JSONObject o = new JSONObject(String.valueOf(e.getValue()));
                out.add(new WidgetModel.Reminder(o.optString("text"), o.getLong("at")));
            } catch (JSONException ignored) {
                // ReminderScheduler drops corrupt entries itself
            }
        }
        for (Map.Entry<String, ?> e : app.getSharedPreferences(ROUTINE_PREFS, Context.MODE_PRIVATE).getAll().entrySet()) {
            try {
                JSONObject o = new JSONObject(String.valueOf(e.getValue()));
                String ta = o.optString("ta");
                out.add(new WidgetModel.Reminder(tamil && !ta.isEmpty() ? ta : o.optString("text"), o.getLong("next")));
            } catch (JSONException ignored) {
                // RoutineStore drops corrupt entries itself
            }
        }
        return out;
    }

    private static RemoteViews views(Context app, WidgetModel m, boolean tamil) {
        int layout = res(app, "widget_jarvis", "layout");
        if (layout == 0) {
            Log.w(TAG, "widget_jarvis layout missing");
            return null;
        }
        RemoteViews v = new RemoteViews(app.getPackageName(), layout);
        text(app, v, "widget_date", m.date);
        text(app, v, "widget_reminder_when", m.reminderWhen);
        text(app, v, "widget_reminder_text", m.reminderText);
        text(app, v, "widget_water", m.water);
        text(app, v, "widget_talk_label", WidgetText.talk(tamil));
        text(app, v, "widget_listen_state", com.example.voiceassistant.features.listenviz.ListenLabels.glyph(com.example.voiceassistant.features.listenviz.ListenState.state())
                + " " + com.example.voiceassistant.features.listenviz.ListenLabels.shortText(com.example.voiceassistant.features.listenviz.ListenState.state(), tamil));

        PendingIntent talk = PendingIntent.getActivity(app, 1,
                new Intent(app, AssistActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent open = PendingIntent.getActivity(app, 2,
                new Intent(app, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        click(app, v, "widget_talk", talk);
        click(app, v, "widget_info", open);
        return v;
    }

    private static void text(Context app, RemoteViews v, String id, String value) {
        int res = res(app, id, "id");
        if (res != 0) v.setTextViewText(res, value);
    }

    private static void click(Context app, RemoteViews v, String id, PendingIntent pi) {
        int res = res(app, id, "id");
        if (res != 0) v.setOnClickPendingIntent(res, pi);
    }

    /**
     * Resources by name: this package is compiled on its own, before the app's R class has the
     * widget_ resources. The integrator may swap these for R.layout.widget_jarvis / R.id.* later.
     */
    private static int res(Context app, String name, String type) {
        return app.getResources().getIdentifier(name, type, app.getPackageName());
    }
}
