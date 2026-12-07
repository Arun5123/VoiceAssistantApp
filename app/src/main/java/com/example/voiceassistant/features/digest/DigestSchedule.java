package com.example.voiceassistant.features.digest;

import android.content.Context;
import android.content.Intent;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.api.JsonStore;

/**
 * When the daily digest is spoken: off until the user picks a time ("give me a daily digest at
 * 8 am"). At that time {@link DigestReceiver} speaks it when Jarvis is idle; when busy it tries
 * again every 15 minutes (three times), then posts it as a notification instead.
 */
public final class DigestSchedule {
    private DigestSchedule() {}

    static final String STORE = "digest";
    private static final String KEY_ON = "on";
    private static final String KEY_HOUR = "hour";
    private static final String KEY_MINUTE = "minute";
    private static final String KEY_LAST = "last_ms";
    static final int REQUEST = 0xD16E;
    static final int REQUEST_RETRY = 0xD16F;
    static final int NOTIFY_ID = 0xD16E;
    static final String EXTRA_ATTEMPT = "digest_attempt";
    static final int MAX_ATTEMPTS = 3;
    static final long RETRY_MS = 15 * 60_000L;

    /** Books the next digest (app start, boot, after each digest); nothing while it's off. */
    public static void schedule(Context context) {
        Context app = context.getApplicationContext();
        if (!isOn(app)) return;
        Jarvis.scheduleDaily(app, DigestReceiver.class, REQUEST, hour(app), minute(app));
    }

    static boolean isOn(Context context) {
        return JsonStore.of(context, STORE).flag(KEY_ON, false);
    }

    static int hour(Context context) {
        return (int) JsonStore.of(context, STORE).number(KEY_HOUR, 8);
    }

    static int minute(Context context) {
        return (int) JsonStore.of(context, STORE).number(KEY_MINUTE, 0);
    }

    static void set(Context context, int hour, int minute) {
        JsonStore s = JsonStore.of(context, STORE);
        s.put(KEY_HOUR, (long) hour);
        s.put(KEY_MINUTE, (long) minute);
        s.put(KEY_ON, true);
        Jarvis.cancel(context, DigestReceiver.class, REQUEST_RETRY);
        schedule(context);
    }

    static void off(Context context) {
        JsonStore.of(context, STORE).put(KEY_ON, false);
        Jarvis.cancel(context, DigestReceiver.class, REQUEST);
        Jarvis.cancel(context, DigestReceiver.class, REQUEST_RETRY);
    }

    /** Missed calls are counted since the last digest (at most a day back). */
    static long lastDigest(Context context) {
        return JsonStore.of(context, STORE).number(KEY_LAST, 0);
    }

    static void markSpoken(Context context) {
        JsonStore.of(context, STORE).put(KEY_LAST, System.currentTimeMillis());
    }

    /** The scheduled digest. Main thread. */
    static void deliver(Context app, int attempt) {
        boolean tamil = Jarvis.tamil(app);
        DigestRunner.prepare(app, tamil, lastDigest(app), (text, data) -> {
            boolean talking = Jarvis.converse(c -> c.reply(text));
            if (talking) {
                markSpoken(app);
                return;
            }
            if (attempt < MAX_ATTEMPTS) {
                Intent retry = new Intent().putExtra(EXTRA_ATTEMPT, attempt + 1);
                Jarvis.scheduleAt(app, DigestReceiver.class, REQUEST_RETRY, System.currentTimeMillis() + RETRY_MS, retry);
                return;
            }
            String body = DigestText.notification(data, tamil);
            Jarvis.notify(app, NOTIFY_ID, tamil ? "இன்றைய சுருக்கம்" : "Your daily digest", body.isEmpty() ? text : body);
            markSpoken(app);
        });
    }

    static void deliverLater(Context app, int attempt) {
        MainThread.get().post(() -> deliver(app, attempt));
    }
}
