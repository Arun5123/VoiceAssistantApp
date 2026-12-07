package com.example.voiceassistant.features.survival;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The 15-minute alarm: restart Jarvis when it should be listening and is not, or say so once. */
public class WatchdogReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Survival.ACTION_WATCHDOG.equals(intent.getAction())) return;
        try {
            Survival.watchdog(context);
        } catch (RuntimeException e) {
            android.util.Log.e("Watchdog", "Watchdog failed: " + e.getMessage());
        }
    }
}
