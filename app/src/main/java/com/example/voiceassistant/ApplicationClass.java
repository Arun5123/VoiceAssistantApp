package com.example.voiceassistant;

import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;

import com.example.voiceassistant.features.FeatureHooks;
import com.example.voiceassistant.utils.CrashLog;

public class ApplicationClass extends Application {
    public static final String CHANNEL_SERVICE = "assistant_service";
    public static final String CHANNEL_REMINDERS = "assistant_reminders";
    public static final String CHANNEL_ALERTS = "assistant_alerts";

    private static Context appContext;

    @Override
    public void onCreate() {
        super.onCreate();
        long startedAt = android.os.SystemClock.uptimeMillis();
        // Batch 12 (decision 9): the flight recorder first, so the crash handler can add its last 20 events.
        com.example.voiceassistant.features.flight.Flight.init(this);
        CrashLog.install(this);
        appContext = getApplicationContext();
        // 2026-12-02: the HUD look for every screen that has no hand-made one (features/hudkit/HudSkin).
        com.example.voiceassistant.features.hudkit.HudSkin.install(this);
        createNotificationChannels();
        // Batch 15: the daily greetings and every feature hook, incl. the data-review warm-up, are in FeatureHooks.appStartHooks;
        // alarm re-booking runs only when the schedule epoch says the alarms may be gone, the rest off the main thread.
        FeatureHooks.onAppStart(this);
        com.example.voiceassistant.features.listenviz.ListenState.setWidgetHook(s -> com.example.voiceassistant.features.widget.WidgetUpdater.refresh(this));
        FeatureHooks.onAppStartMainDone(android.os.SystemClock.uptimeMillis() - startedAt);
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        com.example.voiceassistant.features.perf.MemoryGuard.onTrimMemory(level);
    }

    public static Context getAppContext() {
        return appContext;
    }

    private void createNotificationChannels() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager == null) return;

        NotificationChannel service = new NotificationChannel(CHANNEL_SERVICE,
                getString(R.string.notification_channel_name), NotificationManager.IMPORTANCE_LOW);
        service.setDescription(getString(R.string.notification_channel_description));
        service.setShowBadge(false);

        NotificationChannel reminders = new NotificationChannel(CHANNEL_REMINDERS,
                getString(R.string.reminder_channel_name), NotificationManager.IMPORTANCE_HIGH);
        reminders.setDescription(getString(R.string.reminder_channel_description));

        NotificationChannel alerts = new NotificationChannel(CHANNEL_ALERTS,
                getString(R.string.alerts_channel_name), NotificationManager.IMPORTANCE_DEFAULT);

        manager.createNotificationChannel(service);
        manager.createNotificationChannel(reminders);
        manager.createNotificationChannel(alerts);
    }
}
