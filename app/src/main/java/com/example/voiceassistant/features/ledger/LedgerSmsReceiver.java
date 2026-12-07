package com.example.voiceassistant.features.ledger;

import android.content.Context;
import android.util.Log;

import java.util.function.Supplier;

/**
 * SMS handler (called by receivers/SmsInbox, no longer a receiver of its own): every incoming SMS goes through the classifier
 * into the money book (on the phone only), off the main thread.
 */
public final class LedgerSmsReceiver {
    private LedgerSmsReceiver() {}

    /**
     * @param hold keeps the broadcast alive: run the returned Runnable when the background work is done
     */
    public static void onSms(Context context, String sender, String body, Supplier<Runnable> hold) {
        // Batch 12: no wording copied from an SMS may leave the phone in a web request (idempotent with SmsInsightsReceiver).
        com.example.voiceassistant.utils.OutboundGuard.noteSms(body);
        com.example.voiceassistant.features.companion.Companion.onSms(context, sender, body);
        Context app = context.getApplicationContext();
        Runnable done = hold.get();
        LedgerSync.WORK.execute(() -> {
            try {
                LedgerSync.onSms(app, sender, body);
            } catch (RuntimeException e) {
                Log.w("LedgerSms", "Couldn't read an SMS: " + e.getMessage());
            } finally {
                done.run();
            }
        });
    }
}
