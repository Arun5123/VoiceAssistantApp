package com.example.voiceassistant.features.tts;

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

/** Downloads a Sherpa-ONNX TTS voice pack in the background with notification progress. */
public final class TtsDownload {
    private TtsDownload() {}

    private static final int NOTIFICATION = 0x7751;
    private static volatile int percent;

    public static int percent() {
        return percent;
    }

    public static void start(Context context, TtsVoice voice) {
        if (voice == null || TtsModelStore.isDownloading() || TtsModelStore.isVoiceReady(context, voice)) return;
        Context app = context.getApplicationContext();
        percent = 0;
        TtsModelStore.startDownload(app, voice, (p, error) -> {
            percent = Math.max(0, p);
            boolean tamil = Jarvis.tamil(app);
            if (p < 0) {
                notify(app,
                        tamil ? "குரல் மாதிரி பதிவிறக்கம் நின்றது" : "Voice download stopped",
                        (tamil ? "மீண்டும் முயற்சிக்கவும். " : "Try downloading again. ") + (error == null ? "" : error),
                        -1);
            } else if (p == 100) {
                String ready = tamil
                        ? voice.langName + " நரம்பியல் குரல் தயார். இனி இந்தக் குரலில் பேசுவேன்."
                        : "The " + voice.label + " voice is ready. I'll use it offline from now on.";
                notify(app, tamil ? "குரல் தயார்" : "Voice ready", ready, -1);
                MainThread.get().post(() -> Jarvis.announce(ready));
            } else if (p % 10 == 0) {
                notify(app,
                        tamil ? "குரல் மாதிரி பதிவிறக்கம்" : "Downloading " + voice.label,
                        p + "%", p);
            }
        });
    }

    private static void notify(Context context, String title, String text, int pct) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        NotificationCompat.Builder b = new NotificationCompat.Builder(context, ApplicationClass.CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_mic)
                .setContentTitle(title)
                .setContentText(text)
                .setOnlyAlertOnce(true)
                .setSilent(pct >= 0);
        if (pct >= 0) b.setProgress(100, pct, false).setOngoing(true);
        else b.setAutoCancel(true);
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION, b.build());
        } catch (SecurityException ignored) {
            // permission revoked meanwhile
        }
    }
}
