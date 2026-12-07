package com.example.voiceassistant.features.music;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import androidx.core.app.NotificationManagerCompat;

/** Buttons on the music notification. Runs on the main thread, like MusicPlayer needs. */
public class MusicReceiver extends BroadcastReceiver {
    static final String ACTION_TOGGLE = "com.example.voiceassistant.features.music.MUSIC_TOGGLE";
    static final String ACTION_NEXT = "com.example.voiceassistant.features.music.MUSIC_NEXT";
    static final String ACTION_STOP = "com.example.voiceassistant.features.music.MUSIC_STOP";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (action == null) return;
        MusicPlayer player = MusicPlayer.get();
        switch (action) {
            case ACTION_TOGGLE:
                if (player.status() == MusicPlayer.Status.PLAYING) {
                    player.pause();
                } else if (!player.resume()) {
                    player.stop();
                }
                break;
            case ACTION_NEXT:
                player.next(true);
                break;
            case ACTION_STOP:
            default:
                player.stop();
                break;
        }
        // After a process restart the player is empty: don't leave a dead notification behind.
        if (!MusicPlayer.isActive() && context != null) {
            NotificationManagerCompat.from(context).cancel(MusicPlayer.NOTIFICATION_ID);
        }
    }
}
