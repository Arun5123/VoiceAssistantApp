package com.example.voiceassistant.features.digest;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/** The daily-digest alarm (and its "Jarvis was busy" retries). Needs a manifest entry (not exported). */
public class DigestReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Context app = context.getApplicationContext();
        try {
            int attempt = intent == null ? 0 : intent.getIntExtra(DigestSchedule.EXTRA_ATTEMPT, 0);
            if (attempt == 0) DigestSchedule.schedule(app); // tomorrow's
            if (!DigestSchedule.isOn(app)) return;
            DigestSchedule.deliverLater(app, attempt);
        } catch (RuntimeException e) {
            Log.e("DigestReceiver", "digest failed", e);
        }
    }
}
