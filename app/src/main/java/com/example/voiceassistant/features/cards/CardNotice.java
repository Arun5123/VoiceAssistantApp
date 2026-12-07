package com.example.voiceassistant.features.cards;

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
import com.example.voiceassistant.activities.MainActivity;

/** The fallback for a card: a high-priority notification with the same content. Never throws. */
final class CardNotice {
    static final int ID = 7311;

    private CardNotice() {}

    static void post(Context context, Card card, boolean locked) {
        try {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
            String body = CardText.notificationBody(card, locked);
            PendingIntent open = PendingIntent.getActivity(context, ID,
                    new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE);
            NotificationCompat.Builder b = new NotificationCompat.Builder(context, ApplicationClass.CHANNEL_ALERTS)
                    .setSmallIcon(R.drawable.ic_mic)
                    .setContentTitle(card.title)
                    .setContentText(body.length() > 120 ? body.substring(0, 117) + "..." : body)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(true)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                    .setVisibility(card.sensitive ? NotificationCompat.VISIBILITY_PRIVATE : NotificationCompat.VISIBILITY_PUBLIC);
            if (card.sensitive) {
                // lock-screen version without the details
                b.setPublicVersion(new NotificationCompat.Builder(context, ApplicationClass.CHANNEL_ALERTS)
                        .setSmallIcon(R.drawable.ic_mic).setContentTitle(card.title)
                        .setContentText(CardText.lockedNotice(card)).build());
            }
            NotificationManagerCompat.from(context).notify(ID, b.build());
        } catch (RuntimeException ignored) {
            // permission revoked or channel missing: nothing more to try
        }
    }
}
