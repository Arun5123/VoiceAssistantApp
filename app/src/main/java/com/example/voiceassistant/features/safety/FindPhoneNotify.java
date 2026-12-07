package com.example.voiceassistant.features.safety;

import android.Manifest;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.voiceassistant.ApplicationClass;
import com.example.voiceassistant.R;
import com.example.voiceassistant.utils.ConfigManager;

import java.util.TimeZone;

/**
 * Tells the owner about every find-my-phone locate / ring and every wrong-code block (review S10), and logs it to the
 * local history. Only on this phone: nothing is sent anywhere. The lock screen gets a public version with no number and
 * no location; the full text shows only once the phone is unlocked.
 */
final class FindPhoneNotify {
    private static final int ID_BASE = 0xF1D0;

    private FindPhoneNotify() {}

    static void record(Context context, FindPhoneHistory.Entry e) {
        Context ctx = context.getApplicationContext();
        try {
            FindPhoneStore.addHistory(ctx, e);
        } catch (RuntimeException ignored) {
            // the notification below still tells the owner
        }
        post(ctx, e);
    }

    private static void post(Context ctx, FindPhoneHistory.Entry e) {
        try {
            if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return; // the history in Safety settings still has it
            }
            boolean ta = ConfigManager.isTamilReplies(ctx);
            String title = FindPhoneHistory.title(e.kind, ta);
            String text = FindPhoneHistory.message(e, TimeZone.getDefault(), ta);
            PendingIntent open = PendingIntent.getActivity(ctx, ID_BASE,
                    new Intent(ctx, SafetySettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            NotificationCompat.Builder pub = new NotificationCompat.Builder(ctx, ApplicationClass.CHANNEL_ALERTS)
                    .setSmallIcon(R.drawable.ic_mic)
                    .setContentTitle(title)
                    .setContentText(FindPhoneHistory.lockedText(ta));
            NotificationManagerCompat.from(ctx).notify(ID_BASE + e.kind.ordinal(),
                    new NotificationCompat.Builder(ctx, ApplicationClass.CHANNEL_ALERTS)
                            .setSmallIcon(R.drawable.ic_mic)
                            .setContentTitle(title)
                            .setContentText(text)
                            .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                            .setContentIntent(open)
                            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                            .setPublicVersion(pub.build())
                            .setPriority(NotificationCompat.PRIORITY_HIGH)
                            .setCategory(NotificationCompat.CATEGORY_STATUS)
                            .setWhen(e.timeMs)
                            .setShowWhen(true)
                            .setAutoCancel(true)
                            .build());
        } catch (RuntimeException ignored) {
            // permission revoked meanwhile or no channel: the history still has it
        }
    }
}
