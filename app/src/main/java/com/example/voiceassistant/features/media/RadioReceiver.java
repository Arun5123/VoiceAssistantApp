package com.example.voiceassistant.features.media;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Buttons on the radio notification. Runs on the main thread, like RadioPlayer needs. */
public class RadioReceiver extends BroadcastReceiver {
    static final String ACTION_STOP = "com.example.voiceassistant.features.media.RADIO_STOP";
    static final String ACTION_PAUSE = "com.example.voiceassistant.features.media.RADIO_PAUSE";
    static final String ACTION_PLAY = "com.example.voiceassistant.features.media.RADIO_PLAY";
    static final String ACTION_NEXT = "com.example.voiceassistant.features.media.RADIO_NEXT";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (action == null) return;
        RadioPlayer radio = RadioPlayer.get();
        switch (action) {
            case ACTION_PAUSE:
                radio.pause();
                break;
            case ACTION_PLAY:
                if (!radio.resume()) radio.stop();
                break;
            case ACTION_NEXT:
                radio.step(true);
                break;
            case ACTION_STOP:
            default:
                // Also clears a notification left over after the process was restarted.
                radio.stop();
                break;
        }
        // After a process restart the player is empty: don't leave a dead notification behind.
        if (!RadioPlayer.isActive()) {
            androidx.core.app.NotificationManagerCompat.from(context).cancel(RadioPlayer.NOTIFICATION_ID);
        }
    }
}
