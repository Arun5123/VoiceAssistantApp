package com.example.voiceassistant.features.timetools;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Phase-change alarms and the notification's Stop button for focus sessions. */
public class FocusReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (FocusScheduler.ACTION_STOP.equals(action)) {
            FocusScheduler.stop(context);
        } else if (FocusScheduler.ACTION_PHASE.equals(action)) {
            FocusScheduler.onBoundary(context);
        }
    }
}
