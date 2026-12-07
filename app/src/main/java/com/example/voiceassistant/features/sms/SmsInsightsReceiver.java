package com.example.voiceassistant.features.sms;

import android.content.Context;

import java.util.function.Supplier;

/**
 * SMS handler (called by receivers/SmsInbox, no longer a receiver of its own): every incoming SMS; bank payments go straight
 * into the expense tracker.
 */
public final class SmsInsightsReceiver {
    private SmsInsightsReceiver() {}

    /**
     * @param hold keeps the broadcast alive: run the returned Runnable when the background work is done
     */
    public static void onSms(Context context, String from, String body, long timeMs, Supplier<Runnable> hold) {
        // Batch 12: no wording copied from an SMS may leave the phone in a web request (hashes only, in memory).
        com.example.voiceassistant.utils.OutboundGuard.noteSms(body);
        SmsInsights.Message m = new SmsInsights.Message(from, body, timeMs);
        // Saving the expense touches storage: off the main thread.
        Context app = context.getApplicationContext();
        Runnable done = hold.get();
        new Thread(() -> {
            try {
                SmsInsights.onSms(app, m);
            } catch (RuntimeException e) {
                android.util.Log.w("SmsInsights", "Couldn't read an SMS: " + e.getMessage());
            } finally {
                done.run();
            }
        }, "sms-insights").start();
    }
}
