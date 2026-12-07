package com.example.voiceassistant.features.learning;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.features.MainThread;

/** The daily-word alarm and its "Jarvis was busy" retries. Needs a manifest entry (not exported). */
public class LearningReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Context app = context.getApplicationContext();
        try {
            int attempt = intent == null ? 0 : intent.getIntExtra(LearningSchedule.EXTRA_ATTEMPT, 0);
            if (attempt == 0) LearningSchedule.schedule(app); // tomorrow's
            if (!LearningStore.isOn(app)) return;
            MainThread.get().post(() -> LearningSchedule.deliver(app, attempt));
        } catch (RuntimeException e) {
            Log.e("LearningReceiver", "daily word failed", e);
        }
    }
}
