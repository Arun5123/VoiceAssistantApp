package com.example.voiceassistant.features.voiceid;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.voiceassistant.ApplicationClass;
import com.example.voiceassistant.R;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;

/** Downloads the voice model in the background (Wi-Fi only), with progress in a notification. */
final class ModelDownload {
    private ModelDownload() {}

    private static final int NOTIFICATION = 0x701D;
    private static volatile int percent;

    static int percent() {
        return percent;
    }

    /** Starts the download unless it's running or done; the caller checked for Wi-Fi. */
    static void start(Context context) {
        if (SpeakerModel.isDownloading() || SpeakerModel.isReady(context)) return;
        Context app = context.getApplicationContext();
        percent = 0;
        new Thread(() -> SpeakerModel.download(app, (p, error) -> {
            percent = Math.max(0, p);
            boolean tamil = Jarvis.tamil(app);
            if (p < 0) {
                notify(app, tamil ? "குரல் மாதிரி பதிவிறக்கம் நின்றது" : "Voice model download stopped",
                        tamil ? "மீண்டும் 'என் குரலைக் கற்றுக்கொள்' என்று சொல்லுங்கள்." : "Say \"learn my voice\" to try again. (" + error + ")", -1);
            } else if (p == 100) {
                String ready = tamil ? "குரல் மாதிரி தயார். 'என் குரலைக் கற்றுக்கொள்' என்று சொல்லுங்கள்."
                        : "The voice model is ready. Say \"learn my voice\" and I'll learn it.";
                notify(app, tamil ? "குரல் மாதிரி தயார்" : "Voice model ready", ready, -1);
                MainThread.get().post(() -> Jarvis.announce(ready));
            } else if (p % 10 == 0) {
                notify(app, tamil ? "குரல் மாதிரி பதிவிறக்கம்" : "Downloading the voice model", p + "%", p);
            }
        }), "voice-model-download").start();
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
        else b.setAutoCancel(true);
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION, b.build());
        } catch (SecurityException ignored) {
            // permission revoked meanwhile
        }
    }
}
