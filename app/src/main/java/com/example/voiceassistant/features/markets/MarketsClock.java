package com.example.voiceassistant.features.markets;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.trader.NseCalendar;
import com.example.voiceassistant.features.trader.TraderData;
import com.example.voiceassistant.utils.JarvisClock;

/**
 * The alarm of the markets feature, in the pattern of TraderClock: one alarm, booked for the next moment of {@link MarketsSchedule}
 * (rates every 30 minutes on weekdays, India and US scans around their sessions); nothing is booked while the switch is off.
 * Call {@link #schedule} at app start and after boot.
 */
public final class MarketsClock {
    private MarketsClock() {}

    private static final String TAG = "MarketsClock";
    private static final int REQUEST = 0x7AE1;

    /** App-start hook (boot starts the app too) and after the switch changes. */
    public static void schedule(Context context) {
        Context app = context.getApplicationContext();
        MarketsData.SCAN.execute(() -> {
            try {
                book(app);
            } catch (RuntimeException e) {
                Log.w(TAG, "Could not book the markets alarm", e);
            }
        });
    }

    static void book(Context c) {
        if (!MarketsStore.autoOn(c)) {
            Jarvis.cancel(c, Receiver.class, REQUEST);
            return;
        }
        long next = MarketsSchedule.next(JarvisClock.millis(), TraderData.calendar(c));
        Jarvis.scheduleAt(c, Receiver.class, REQUEST, JarvisClock.toReal(next), null);
    }

    /** Next wake-up on {@link JarvisClock} as an India-time label (for the dialogue harness); "" when off. */
    public static String nextLabel(Context c) {
        if (!MarketsStore.autoOn(c)) return "";
        long next = MarketsSchedule.next(JarvisClock.millis(), TraderData.calendar(c));
        return java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(next), NseCalendar.IST).toString();
    }

    /** Fires at the next wake-up; books the one after first, then works on the scan thread (a scan can take a couple of minutes, so the receiver is not held). */
    public static class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Context app = context.getApplicationContext();
            MarketsData.SCAN.execute(() -> {
                try {
                    book(app);
                    MarketsRunner.runDue(app);
                } catch (RuntimeException e) {
                    Log.e(TAG, "Markets check failed", e);
                }
            });
        }
    }
}
