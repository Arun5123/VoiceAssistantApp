package com.example.voiceassistant.features.delivery;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.features.MainThread;

/** The daily delivery heads-up alarm and its "Jarvis was busy" retries. Needs a manifest entry (not exported). */
public class DeliveryReceiver extends BroadcastReceiver {
    private static final String TAG = "DeliveryReceiver";

    @Override
    public void onReceive(Context context, Intent intent) {
        Context app = context.getApplicationContext();
        try {
            int attempt = intent == null ? 0 : intent.getIntExtra(DeliverySchedule.EXTRA_ATTEMPT, 0);
            if (attempt == 0) DeliverySchedule.schedule(app); // tomorrow's
            if (!DeliveryStore.isOn(app)) return;
            MainThread.get().post(() -> DeliverySchedule.deliver(app, attempt));
        } catch (RuntimeException e) {
            Log.e(TAG, "delivery heads-up failed", e);
        }
    }
}
