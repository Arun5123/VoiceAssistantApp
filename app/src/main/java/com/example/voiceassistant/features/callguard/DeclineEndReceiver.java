package com.example.voiceassistant.features.callguard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/** The auto-decline window's end alarm: calls ring again and Jarvis says who was declined. */
public class DeclineEndReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Context app = context.getApplicationContext();
        PendingResult result = goAsync();
        CallGuard.WORKER.execute(() -> {
            try {
                CallGuard.finish(app, true);
            } catch (RuntimeException e) {
                Log.e("DeclineEnd", "End failed", e);
            } finally {
                result.finish();
            }
        });
    }
}
