package com.example.voiceassistant.features.survival;

import android.Manifest;
import android.app.ActivityManager;
import android.app.AlarmManager;
import android.app.ApplicationExitInfo;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.voiceassistant.R;
import com.example.voiceassistant.activities.MainActivity;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.BatteryHelper;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.CrashLog;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Keeps "Hey Jarvis" honest about being alive. What it does, and what it cannot do:
 * <ul>
 *   <li>The service writes a heartbeat every 60 s ({@link SurvivalStore}), so the time of a stop is known to a minute.</li>
 *   <li>Each start reads {@code ApplicationExitInfo} (Android 11+) into a ring buffer: why the last process ended.</li>
 *   <li>An inexact alarm every 15 minutes ({@link WatchdogReceiver}) restarts the service when it should be
 *       running and is not. Android 14+ refuses to start a microphone service from the background, so there
 *       the alarm posts one notification instead; tapping it opens the app, which can start the service.</li>
 *   <li>After a real Force stop (also Samsung "Stop app") Android removes every alarm and blocks every
 *       restart until the user opens the app. Nothing can run then. The next app open shows the banner.</li>
 * </ul>
 */
public final class Survival {
    private static final String TAG = "Survival";
    static final String CHANNEL = "jarvis_survival";
    static final int NOTIFICATION_ID = 9120;
    static final String ACTION_WATCHDOG = "com.example.voiceassistant.action.WATCHDOG";
    private static final int WATCHDOG_REQUEST = 9121;

    static final String K_DISMISSED = "bannerDismissedAt";
    static final String K_NOTIFIED = "notifiedEpisode";
    static final String K_STARTED = "serviceStartedAt";
    static final String K_WIZARD = "wizardDoneAt";
    static final String K_WIZARD_OFFERED = "wizardOfferedAt";

    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static SurvivalStore store;
    private static boolean beating;

    private Survival() {}

    public static synchronized SurvivalStore store(Context ctx) {
        if (store == null) store = new SurvivalStore(new File(ctx.getApplicationContext().getFilesDir(), "survival"));
        return store;
    }

    public enum Why { BOOT, UPDATED, WATCHDOG, REFUSED }

    // ------------------------------------------------------------------ service hooks

    /** VoiceAssistantService.onCreate, once the service is in the foreground. */
    public static void onServiceStart(Context ctx) {
        Context app = ctx.getApplicationContext();
        SurvivalStore s = store(app);
        long now = System.currentTimeMillis();
        s.putLong(K_STARTED, now);
        s.touchHeartbeat(now);
        NotificationManagerCompat.from(app).cancel(NOTIFICATION_ID);
        scheduleWatchdog(app);
        startHeartbeat(app);
        recordExitsAsync(app);
    }

    /** VoiceAssistantService.onDestroy. The heartbeat stops with it; the file keeps the last time it was alive. */
    public static void onServiceStop(Context ctx) {
        stopHeartbeat();
        store(ctx).putLong(K_STARTED, 0L);
    }

    private static synchronized void startHeartbeat(Context app) {
        if (beating) return;
        beating = true;
        SurvivalStore s = store(app);
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                if (!beating) return;
                s.touchHeartbeat(System.currentTimeMillis());
                MAIN.postDelayed(this, SurvivalLogic.HEARTBEAT_MS);
            }
        });
    }

    private static synchronized void stopHeartbeat() {
        beating = false;
        MAIN.removeCallbacksAndMessages(null);
    }

    // ------------------------------------------------------------------ exit info

    /** Reads Android's record of why this app's process last ended (API 30+) into the ring buffer. */
    public static void recordExitsAsync(Context ctx) {
        recordExitsAsync(ctx, null);
    }

    /** Same, then runs {@code done} on the background thread (post to the UI thread from there). */
    public static void recordExitsAsync(Context ctx, Runnable done) {
        Context app = ctx.getApplicationContext();
        IO.execute(() -> {
            recordExits(app);
            if (done != null) done.run();
        });
    }

    static void recordExits(Context app) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return;
        try {
            ActivityManager am = app.getSystemService(ActivityManager.class);
            if (am == null) return;
            List<ApplicationExitInfo> infos = am.getHistoricalProcessExitReasons(app.getPackageName(), 0, 20);
            List<ExitRecord> found = new ArrayList<>();
            for (ApplicationExitInfo i : infos) {
                if (!app.getPackageName().equals(i.getProcessName())) continue; // the main process only
                found.add(new ExitRecord(i.getTimestamp(), i.getReason(), i.getImportance(), i.getDescription()));
            }
            store(app).addExits(found);
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't read the exit info: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ watchdog

    /** (Re)books the 15-minute alarm. Inexact and allowed in Doze, so it needs no special permission. */
    public static void scheduleWatchdog(Context ctx) {
        try {
            AlarmManager am = ctx.getSystemService(AlarmManager.class);
            if (am == null) return;
            am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime() + SurvivalLogic.WATCHDOG_MS, watchdogIntent(ctx));
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't book the watchdog: " + e.getMessage());
        }
    }

    private static PendingIntent watchdogIntent(Context ctx) {
        Intent i = new Intent(ctx, WatchdogReceiver.class).setAction(ACTION_WATCHDOG);
        return PendingIntent.getBroadcast(ctx, WATCHDOG_REQUEST, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** The alarm fired (or the phone booted / the app updated): restart Jarvis if it should be running, else say so once. */
    public static void watchdog(Context ctx) {
        Context app = ctx.getApplicationContext();
        boolean enabled = ConfigManager.isAssistantEnabled(app);
        if (!enabled) return; // the user switched Jarvis off: no alarm, no restart, no notification
        scheduleWatchdog(app);
        recordExits(app);
        SurvivalStore s = store(app);
        boolean running = VoiceAssistantService.isRunning();
        if (running) {
            s.touchHeartbeat(System.currentTimeMillis());
            return;
        }
        SurvivalLogic.Action a = SurvivalLogic.watchdogAction(true, false, micGranted(app));
        if (a == SurvivalLogic.Action.TRY_RESTART) {
            // Often refused on Android 14+; the service itself posts the notification when it is.
            if (VoiceAssistantService.start(app, null)) return;
        }
        notifyStopped(app, Why.WATCHDOG, SurvivalLogic.episodeKey(s.lastHeartbeat()));
    }

    /**
     * BootReceiver: should Jarvis come back after this reboot or update? Same rule as the restart itself
     * ({@link SurvivalLogic#restartAfterBoot}): with "start on boot" off (the default) a reboot books no watchdog,
     * so it neither starts the microphone service nor posts a "stopped listening" alert 15 minutes later.
     */
    public static boolean restartAfterBoot(Context ctx, boolean replaced) {
        Context app = ctx.getApplicationContext();
        return SurvivalLogic.restartAfterBoot(ConfigManager.isAssistantEnabled(app), replaced, ConfigManager.isStartOnBoot(app));
    }

    /**
     * BootReceiver: read the exits always; book the alarm only when Jarvis is wanted back ({@code wanted}).
     * Otherwise the alarm starts again from {@link #onServiceStart} the next time the user opens the app.
     */
    public static void onBoot(Context ctx, boolean replaced, boolean wanted) {
        Context app = ctx.getApplicationContext();
        if (wanted) scheduleWatchdog(app);
        recordExitsAsync(app);
    }

    // ------------------------------------------------------------------ the notification

    /**
     * One high-priority "Jarvis stopped listening, tap to restart" notification per stop. {@code episode} is
     * the stop's identity (see {@link SurvivalLogic#episodeKey}); the same episode never notifies twice.
     */
    public static void notifyStopped(Context ctx, Why why, long episode) {
        Context app = ctx.getApplicationContext();
        SurvivalStore s = store(app);
        if (!SurvivalLogic.shouldNotify(episode, s.getLong(K_NOTIFIED, 0L))) return;
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return;
        ensureChannel(app);
        long last = s.lastHeartbeat();
        String when = last > 0 ? SurvivalLogic.hhmm(last, ZoneId.systemDefault()) : null;
        String why1;
        String whyTa;
        switch (why) {
            case BOOT:
                why1 = "The phone restarted.";
                whyTa = "போன் மறுதொடக்கம் ஆனது.";
                break;
            case UPDATED:
                why1 = "Jarvis was updated.";
                whyTa = "Jarvis புதுப்பிக்கப்பட்டது.";
                break;
            default:
                why1 = when != null ? "Last heard alive at " + when + "." : "It is not running.";
                whyTa = when != null ? "கடைசியாக " + when + " வரை இயங்கியது." : "இயங்கவில்லை.";
        }
        PendingIntent open = PendingIntent.getActivity(app, 0,
                new Intent(app, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        try {
            NotificationManagerCompat.from(app).notify(NOTIFICATION_ID, new NotificationCompat.Builder(app, CHANNEL)
                    .setSmallIcon(R.drawable.ic_mic)
                    .setContentTitle("Jarvis stopped listening, tap to restart")
                    .setContentText(why1)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(why1 + "\n" + whyTa
                            + "\nஜார்விஸ் கேட்பதை நிறுத்திவிட்டது. தட்டினால் மீண்டும் தொடங்கும்."))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_STATUS)
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build());
            s.putLong(K_NOTIFIED, episode);
        } catch (SecurityException e) {
            Log.w(TAG, "Notification refused: " + e.getMessage());
        }
    }

    private static void ensureChannel(Context app) {
        NotificationManager nm = app.getSystemService(NotificationManager.class);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Jarvis stopped listening", NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("One alert when Jarvis was stopped and could not restart itself");
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
    }

    // ------------------------------------------------------------------ banner and tile (UI)

    /** The home screen banner text, or null. */
    public static String bannerText(Context ctx, boolean tamil) {
        SurvivalStore s = store(ctx);
        return SurvivalLogic.banner(s.readRing(), s.getLong(K_DISMISSED, 0L), System.currentTimeMillis(), ZoneId.systemDefault(), tamil);
    }

    /** The banner was tapped: hide it until a newer stop. */
    public static void dismissBanner(Context ctx) {
        SurvivalStore s = store(ctx);
        ExitRecord last = SurvivalLogic.lastListeningStop(s.readRing());
        if (last != null) s.putLong(K_DISMISSED, last.timestamp);
    }

    /**
     * Listening, Paused, On tap only or Stopped, for the home and big-button screens and "are you listening".
     * Read from the service's own paused/suspended flag and the active-listening setting, never from its
     * current state: a paused Jarvis answering a tap is BUSY, not PAUSED.
     */
    public static SurvivalLogic.Listen tile(Context ctx) {
        return SurvivalLogic.tile(VoiceAssistantService.isRunning(), !VoiceAssistantService.isWakeWordArmed(),
                ConfigManager.isActiveListening(ctx));
    }

    // ------------------------------------------------------------------ the one-time wizard

    /** MainActivity: open the "Keep Jarvis listening" checklist by itself now? Marks it shown, so it is once only. */
    public static boolean takeWizardOffer(Context ctx) {
        SurvivalStore s = store(ctx);
        if (!SurvivalLogic.offerWizard(micGranted(ctx), s.getLong(K_WIZARD, 0L), s.getLong(K_WIZARD_OFFERED, 0L))) return false;
        s.putLong(K_WIZARD_OFFERED, System.currentTimeMillis());
        return true;
    }

    /** The app's notifications and the "stopped listening" channel are both on (else the alert can't be seen). */
    public static boolean alertsVisible(Context ctx) {
        if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) return false;
        // Channels exist on every supported Android (min SDK 26), so no version check is needed here.
        NotificationManager nm = ctx.getSystemService(NotificationManager.class);
        NotificationChannel ch = nm == null ? null : nm.getNotificationChannel(CHANNEL);
        if (ch != null && ch.getImportance() == NotificationManager.IMPORTANCE_NONE) return false;
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    // ------------------------------------------------------------------ health

    static boolean micGranted(Context c) {
        return ContextCompat.checkSelfPermission(c, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    public static SurvivalLogic.Facts facts(Context ctx, long now, ZoneId zone) {
        SurvivalStore s = store(ctx);
        SurvivalLogic.Facts f = new SurvivalLogic.Facts();
        f.now = now;
        f.running = VoiceAssistantService.isRunning();
        f.paused = f.running && !VoiceAssistantService.isWakeWordArmed();
        f.activeListening = ConfigManager.isActiveListening(ctx);
        long started = s.getLong(K_STARTED, 0L);
        f.uptimeMs = f.running && started > 0 ? now - started : -1;
        long beat = s.lastHeartbeat();
        f.heartbeatAgeMs = beat > 0 ? now - beat : -1;
        f.mic = micGranted(ctx);
        f.accessibility = AssistantAccessibilityService.isEnabled(ctx);
        f.overlay = Settings.canDrawOverlays(ctx);
        f.batteryUnrestricted = BatteryHelper.isUnrestricted(ctx);
        f.notifications = alertsVisible(ctx);
        List<ExitRecord> ring = s.readRing();
        f.stopsToday = SurvivalLogic.stopsToday(ring, now, zone);
        f.lastStop = SurvivalLogic.lastListeningStop(ring);
        SurvivalLogic.LastError e = lastError(ctx, zone);
        f.lastError = e == null ? null : e.name;
        f.lastErrorAt = e == null ? 0L : e.at;
        return f;
    }

    /** The class name of the last error in the crash log and when it happened (never its message); null when none. */
    static SurvivalLogic.LastError lastError(Context ctx, ZoneId zone) {
        File f = CrashLog.file(ctx);
        if (!f.isFile() || f.length() == 0) return null;
        try (RandomAccessFile raf = new RandomAccessFile(f, "r")) {
            int n = (int) Math.min(raf.length(), 8192);
            byte[] buf = new byte[n];
            raf.seek(raf.length() - n);
            raf.readFully(buf);
            return SurvivalLogic.lastError(new String(buf, StandardCharsets.UTF_8), f.lastModified(), zone);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
