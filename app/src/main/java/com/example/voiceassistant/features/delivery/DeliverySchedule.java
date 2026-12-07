package com.example.voiceassistant.features.delivery;

import android.content.Context;
import android.content.Intent;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.lockscreen.LockGate;

import java.util.List;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The morning heads-up ("2 deliveries expected today: ..."), off until the user asks. Spoken when Jarvis is resting; when it's busy
 * it tries again every 20 minutes (three times), then posts the line as a notification. Says nothing on a day with no delivery due.
 */
public final class DeliverySchedule {
    private DeliverySchedule() {}

    static final int REQUEST = 0x0DE1;
    static final int REQUEST_RETRY = 0x0DE2;
    static final int NOTIFY_ID = 0x0DE1;
    static final String EXTRA_ATTEMPT = "delivery_attempt";
    private static final int MAX_ATTEMPTS = 3;
    private static final long RETRY_MS = 20 * 60_000L;
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();

    /** App start, boot and after each heads-up; nothing while it's off. */
    public static void schedule(Context context) {
        Context app = context.getApplicationContext();
        if (!DeliveryStore.isOn(app)) return;
        Jarvis.scheduleDaily(app, DeliveryReceiver.class, REQUEST, DeliveryStore.hour(app), DeliveryStore.minute(app));
    }

    /** Turns the heads-up on at a time, or off. Main thread. */
    public static void set(Context context, boolean on, int hour, int minute) {
        Context app = context.getApplicationContext();
        DeliveryStore.set(app, on, hour, minute);
        Jarvis.cancel(app, DeliveryReceiver.class, REQUEST_RETRY);
        Jarvis.cancel(app, DeliveryReceiver.class, REQUEST);
        if (on) schedule(app);
    }

    /** Main thread: reads the orders in the background, then speaks them. */
    static void deliver(Context app, int attempt) {
        int today = DeliveryDates.ymd(System.currentTimeMillis(), TimeZone.getDefault());
        if (DeliveryStore.lastDay(app) == today) return;
        IO.execute(() -> {
            String line;
            boolean tamil;
            try {
                long now = System.currentTimeMillis();
                TimeZone tz = TimeZone.getDefault();
                DeliveryRules.Summary s = DeliveryRules.summarize(DeliverySource.orders(DeliverySource.gather(app, now), now, tz), now, tz);
                List<DeliveryItem> arriving = s.get(DeliveryRules.Bucket.ARRIVING_TODAY);
                tamil = Jarvis.tamil(app);
                line = DeliveryText.headsUp(arriving, tamil, LockGate.isLocked(app));
            } catch (RuntimeException e) {
                return; // nothing to say this morning
            }
            MainThread.get().post(() -> speak(app, attempt, line, tamil));
        });
    }

    /** Main thread. */
    private static void speak(Context app, int attempt, String line, boolean tamil) {
        int today = DeliveryDates.ymd(System.currentTimeMillis(), TimeZone.getDefault());
        if (line.isEmpty()) {
            DeliveryStore.setLastDay(app, today); // nothing due today: quiet
            return;
        }
        boolean talking = Jarvis.converse(c -> c.say(line, false, null));
        if (talking) {
            DeliveryStore.setLastDay(app, today);
            return;
        }
        if (attempt < MAX_ATTEMPTS) {
            Intent retry = new Intent().putExtra(EXTRA_ATTEMPT, attempt + 1);
            Jarvis.scheduleAt(app, DeliveryReceiver.class, REQUEST_RETRY, System.currentTimeMillis() + RETRY_MS, retry);
            return;
        }
        Jarvis.notify(app, NOTIFY_ID, tamil ? "இன்றைய டெலிவரிகள்" : "Today's deliveries", line);
        DeliveryStore.setLastDay(app, today);
    }
}
