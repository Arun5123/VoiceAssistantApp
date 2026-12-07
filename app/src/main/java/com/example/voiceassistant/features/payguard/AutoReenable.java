package com.example.voiceassistant.features.payguard;

import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Log;

import com.example.voiceassistant.features.perms.SecureGrant;
import com.example.voiceassistant.features.sheets.UsageReader;
import com.example.voiceassistant.services.AssistantAccessibilityService;

/**
 * The watcher behind "screen reading comes back by itself". It starts when step-aside turns Jarvis's accessibility service off,
 * reads the foreground app from Usage access (every 3 s in the first minute, then backing off to 10 s and 30 s:
 * {@link ReenableDecision#nextDelayMs}), and once no payment app has been in front for {@link ReenableDecision#CALM_MS} writes
 * Jarvis's own accessibility service back into Settings.Secure (never anyone else's).
 * Without WRITE_SECURE_SETTINGS or Usage access it never starts, and the tap notification is the only way back, as before.
 * It stops after 30 minutes, when screen reading is on again, and when the assistant service stops.
 */
public final class AutoReenable {
    private static final String TAG = "AutoReenable";

    private static HandlerThread thread;
    private static Handler handler;
    private static Context app;
    private static long startedMs;
    private static long lastPayMs;
    /** The first calm reading (no payment app) since one was last seen; -1 while a payment app was last in front. */
    private static long calmSinceMs = -1;

    private AutoReenable() {}

    /** True when the watcher can run at all on this phone and setting. */
    public static boolean available(Context c) {
        try {
            return ReenableDecision.canWatch(PayGuardPrefs.isAutoReenable(c), SecureGrant.hasWriteSecure(c), UsageReader.hasAccess(c));
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Starts (or restarts) the watch. Returns false when it cannot run. Never throws. */
    public static synchronized boolean start(Context c) {
        try {
            if (c == null || !available(c)) return false;
            stop();
            app = c.getApplicationContext();
            thread = new HandlerThread("PayGuardWatch");
            thread.start();
            handler = new Handler(thread.getLooper());
            startedMs = System.currentTimeMillis();
            lastPayMs = startedMs;
            calmSinceMs = -1;
            handler.postDelayed(AutoReenable::tick, ReenableDecision.TICK_MS);
            return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "start: " + e.getClass().getSimpleName());
            return false;
        }
    }

    public static synchronized void stop() {
        try {
            if (handler != null) handler.removeCallbacksAndMessages(null);
            if (thread != null) thread.quitSafely();
        } catch (RuntimeException e) {
            Log.w(TAG, "stop: " + e.getClass().getSimpleName());
        }
        handler = null;
        thread = null;
    }

    private static void tick() {
        Context c;
        long started;
        long lastPay;
        long calmSince;
        synchronized (AutoReenable.class) {
            if (handler == null || app == null) return;
            c = app;
            started = startedMs;
            lastPay = lastPayMs;
            calmSince = calmSinceMs;
        }
        try {
            long now = System.currentTimeMillis();
            String front = foreground(c, now);
            boolean known = front != null;
            boolean pay = known && !front.isEmpty() && PayApps.isPaymentApp(front, PayGuardPrefs.userPackages(c));
            if (pay) {
                lastPay = now;
                calmSince = -1;
            } else if (known && calmSince < 0) {
                calmSince = now;
            }
            synchronized (AutoReenable.class) {
                lastPayMs = lastPay;
                calmSinceMs = calmSince;
            }
            ReenableDecision.Verdict v = ReenableDecision.decide(PayGuardPrefs.isAutoReenable(c), SecureGrant.hasWriteSecure(c),
                    UsageReader.hasAccess(c), AssistantAccessibilityService.isEnabled(c), pay, known, now, started, lastPay,
                    calmSince);
            if (v == ReenableDecision.Verdict.WAIT) {
                reschedule();
                return;
            }
            if (v == ReenableDecision.Verdict.ENABLE) {
                boolean ok = SecureGrant.enableAccessibility(c);
                Log.i(TAG, "screen reading re-enabled: " + ok);
                if (ok) new Handler(Looper.getMainLooper()).post(() -> PayGuard.afterAutoReenable(c));
                else if (System.currentTimeMillis() - started < ReenableDecision.MAX_WATCH_MS) {
                    reschedule();
                    return;
                }
            }
            stop();
        } catch (RuntimeException e) {
            Log.w(TAG, "tick: " + e.getClass().getSimpleName());
            reschedule();
        }
    }

    private static synchronized void reschedule() {
        if (handler != null) {
            handler.postDelayed(AutoReenable::tick,
                    ReenableDecision.nextDelayMs(System.currentTimeMillis(), startedMs, calmSinceMs));
        }
    }

    /**
     * The package of the last app brought to the front in the last ten minutes: "" when it was since paused or stopped (screen off,
     * home), null when nothing could be read.
     */
    static String foreground(Context c, long now) {
        try {
            UsageStatsManager usm = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
            if (usm == null) return null;
            UsageEvents events = usm.queryEvents(now - 10 * 60_000L, now);
            if (events == null) return null;
            UsageEvents.Event e = new UsageEvents.Event();
            String front = null;
            while (events.hasNextEvent()) {
                events.getNextEvent(e);
                int type = e.getEventType();
                if (type == UsageEvents.Event.ACTIVITY_RESUMED) front = e.getPackageName();
                else if ((type == UsageEvents.Event.ACTIVITY_PAUSED || type == UsageEvents.Event.ACTIVITY_STOPPED)
                        && front != null && front.equals(e.getPackageName())) front = "";
            }
            return front;
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
