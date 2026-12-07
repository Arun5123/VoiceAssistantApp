package com.example.voiceassistant.features.ledger;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.voiceassistant.R;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.friend.FriendGate;

import java.util.TimeZone;

/**
 * After each new money message: a quiet notification (default), and the same sentence spoken only when the user
 * asked for it by voice, Jarvis is resting, and the phone is not in a call, driving or busy mode, or at night.
 */
final class LedgerNotify {
    private LedgerNotify() {}

    private static final String CHANNEL = "ledger_money";

    static void after(Context ctx, Parsed p) {
        long now = System.currentTimeMillis();
        TimeZone tz = TimeZone.getDefault();
        LedgerBook.AccountView view = p.account == null ? null : LedgerStore.read(ctx, b -> b.viewOf(p.account, now, tz));
        String name = p.account == null ? "" : LedgerStore.read(ctx, b -> b.nameOf(p.account));
        boolean ta = Jarvis.tamil(ctx);
        if (LedgerStore.notifyOn(ctx)) {
            String text = LedgerText.afterMessage(p, view, name, now, tz, ta, false);
            post(ctx, p, ta ? "பணப் பரிவர்த்தனை" : "Money message", text);
        }
        if (LedgerStore.speakOn(ctx) && FriendGate.blocker(ctx, false) == null) {
            Jarvis.converse(c -> c.say(LedgerText.afterMessage(p, view, name, now, tz, c.tamil(), true), false, null));
        }
    }

    private static void post(Context ctx, Parsed p, String title, String text) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        try {
            NotificationManager nm = ctx.getSystemService(NotificationManager.class);
            if (nm != null && nm.getNotificationChannel(CHANNEL) == null) {
                NotificationChannel ch = new NotificationChannel(CHANNEL, "Money messages", NotificationManager.IMPORTANCE_LOW);
                ch.setDescription("A quiet note after each bank or card message");
                ch.setLockscreenVisibility(android.app.Notification.VISIBILITY_PRIVATE);
                nm.createNotificationChannel(ch);
            }
            PendingIntent open = PendingIntent.getActivity(ctx, 0xD01, LedgerActivity.intent(ctx), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            NotificationCompat.Builder pub = new NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_mic).setContentTitle(title)
                    .setContentText("New money message");
            NotificationManagerCompat.from(ctx).notify(0xD10 + (p.id.hashCode() & 0x3F), new NotificationCompat.Builder(ctx, CHANNEL)
                    .setSmallIcon(R.drawable.ic_mic)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                    .setContentIntent(open)
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setPublicVersion(pub.build())
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(true)
                    .setSilent(true)
                    .build());
        } catch (RuntimeException ignored) {
            // permission revoked meanwhile, or the channel could not be made: the book is still right
        }
    }
}
