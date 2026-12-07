package com.example.voiceassistant.features.ai;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.voiceassistant.ApplicationClass;
import com.example.voiceassistant.R;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.services.VoiceAssistantService;

/** Downloads the on-device AI in the background, with progress in a notification. */
public final class AiDownload {
    private AiDownload() {}

    private static final int NOTIFICATION = 0xA1D0;

    public static void start(Context context) {
        Context app = context.getApplicationContext();
        new Thread(() -> LocalAi.download(app, (percent, error) -> {
            if (percent < 0) {
                notify(app, "On-device AI download stopped", "It will continue from where it stopped next time. (" + error + ")", -1);
            } else if (percent == 100) {
                notify(app, "On-device AI is ready", "Say: ask the AI, and your question.", -1);
                MainThread.get().post(() -> VoiceAssistantService.announce("The on-device AI is ready. Say: ask the AI, and your question."));
            } else if (percent % 5 == 0) {
                notify(app, "Downloading on-device AI", percent + "%", percent);
            }
        }), "ai-download").start();
    }

    private static void notify(Context context, String title, String text, int percent) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        NotificationCompat.Builder b = new NotificationCompat.Builder(context, ApplicationClass.CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_mic)
                .setContentTitle(title)
                .setContentText(text)
                .setOnlyAlertOnce(true)
                .setSilent(percent >= 0);
        if (percent >= 0) b.setProgress(100, percent, false).setOngoing(true);
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION, b.build());
        } catch (SecurityException ignored) {
            // permission revoked meanwhile
        }
    }
}
