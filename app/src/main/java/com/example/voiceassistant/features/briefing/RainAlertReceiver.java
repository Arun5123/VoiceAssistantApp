package com.example.voiceassistant.features.briefing;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.concurrent.atomic.AtomicBoolean;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.example.voiceassistant.ApplicationClass;
import com.example.voiceassistant.R;
import com.example.voiceassistant.activities.MainActivity;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.ConfigManager;

/** Fires at 07:00 when rain alerts are on: checks today's hourly forecast and warns if rain is likely. */
public class RainAlertReceiver extends BroadcastReceiver {
    private static final String TAG = "RainAlertReceiver";
    private static final int NOTIFICATION_ID = 0x0B21E;

    @Override
    public void onReceive(Context context, Intent intent) {
        Context app = context.getApplicationContext();
        if (!RainAlerts.isEnabled(app)) return;
        RainAlerts.rescheduleAll(app); // one-shot alarm: book tomorrow's check
        boolean tamil = ConfigManager.isTamilReplies(app);
        PendingResult result = goAsync();
        Handler main = new Handler(Looper.getMainLooper());
        AtomicBoolean finished = new AtomicBoolean(false);
        // Two slow lookups (with Http's retry) could pass the ~60 s broadcast limit: give up quietly before that.
        main.postDelayed(() -> {
            if (finished.compareAndSet(false, true)) result.finish();
        }, 45_000);
        new Thread(() -> {
            String message = null;
            try {
                message = RainAlerts.check(app, tamil);
            } catch (Exception e) {
                Log.e(TAG, "Rain check failed", e);
            }
            final String text = message;
            main.post(() -> {
                if (!finished.compareAndSet(false, true)) return;
                try {
                    if (text != null) alert(app, text, tamil);
                } finally {
                    result.finish();
                }
            });
        }, "rain-alert").start();
    }

    private static void alert(Context context, String text, boolean tamil) {
        VoiceAssistantService.State state = VoiceAssistantService.getState();
        // Don't talk over a conversation in progress; the notification still arrives.
        if (state == VoiceAssistantService.State.WAKE || state == VoiceAssistantService.State.IDLE) {
            VoiceAssistantService.announce(text);
        }
        if (!RainAlerts.canNotify(context)) return;
        PendingIntent open = PendingIntent.getActivity(context, NOTIFICATION_ID,
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE);
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID,
                    new NotificationCompat.Builder(context, ApplicationClass.CHANNEL_ALERTS)
                    .setSmallIcon(R.drawable.ic_mic)
                    .setContentTitle(tamil ? "மழை எச்சரிக்கை" : "Rain alert")
                    .setContentText(text)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build());
        } catch (SecurityException e) {
            Log.w(TAG, "Notification permission revoked", e);
        }
    }
}
