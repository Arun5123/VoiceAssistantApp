package com.example.voiceassistant.features.dialer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.app.Person;

import com.example.voiceassistant.R;
import com.example.voiceassistant.features.api.Jarvis;

/**
 * The incoming-call and ongoing-call notifications. The incoming one carries the full-screen intent (the call screen over the lock screen)
 * and Answer / Decline buttons that work even if the screen itself fails. Telecom rings (the service does not declare that it rings),
 * so this notification is silent.
 */
final class CallNotifier {
    private CallNotifier() {}

    private static final String TAG = "Dialer";
    static final String CHANNEL = "jarvis_calls";
    static final int ID = 0xD1A1;
    static final String ACTION_ANSWER = "com.example.voiceassistant.dialer.ANSWER";
    static final String ACTION_DECLINE = "com.example.voiceassistant.dialer.DECLINE";
    static final String ACTION_HANGUP = "com.example.voiceassistant.dialer.HANGUP";
    static final String EXTRA_KEY = "key";

    static boolean canNotify(Context c) {
        try {
            return NotificationManagerCompat.from(c).areNotificationsEnabled();
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static void ensureChannel(Context c) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null || nm.getNotificationChannel(CHANNEL) != null) return;
        boolean ta = Jarvis.tamil(c);
        NotificationChannel ch = new NotificationChannel(CHANNEL, DialerText.t(ta, "Phone calls", "தொலைபேசி அழைப்புகள்"), NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(null, null);
        ch.enableVibration(false);
        ch.setShowBadge(false);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);
    }

    private static PendingIntent action(Context c, String action, String key, int req) {
        Intent i = new Intent(c, CallActionReceiver.class).setAction(action).putExtra(EXTRA_KEY, key);
        return PendingIntent.getBroadcast(c, req, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent screen(Context c, int req) {
        return PendingIntent.getActivity(c, req, InCallActivity.intent(c, false), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Shows what the call book says: the incoming card, the ongoing card, or nothing. */
    static void update(Context c) {
        try {
            CallInfo ring = CallHub.get().book().ringing();
            CallInfo p = CallHub.get().book().primary();
            if (ring != null) {
                incoming(c, ring);
            } else if (p != null && p.kind.live()) {
                ongoing(c, p);
            } else {
                clear(c);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "notification: " + e.getClass().getSimpleName());
        }
    }

    static void clear(Context c) {
        try {
            NotificationManagerCompat.from(c).cancel(ID);
        } catch (RuntimeException e) {
            Log.w(TAG, "clear: " + e.getClass().getSimpleName());
        }
    }

    private static String title(Context c, CallInfo i) {
        String t = i.title();
        return t.isEmpty() ? DialerText.unknownCaller(Jarvis.tamil(c)) : t;
    }

    @android.annotation.SuppressLint("MissingPermission") // permission checked before the call (or SecurityException caught); lint cannot see the helper
    private static void incoming(Context c, CallInfo i) {
        ensureChannel(c);
        boolean ta = Jarvis.tamil(c);
        PendingIntent open = screen(c, 1);
        PendingIntent answer = action(c, ACTION_ANSWER, i.key, 2);
        PendingIntent decline = action(c, ACTION_DECLINE, i.key, 3);
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title(c, i))
                .setContentText(DialerText.status(CallKind.RINGING, true, ta))
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setOngoing(true)
                .setAutoCancel(false)
                .setOnlyAlertOnce(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(open)
                .setFullScreenIntent(open, true);
        boolean styled = false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                Person who = new Person.Builder().setName(title(c, i)).setImportant(true).build();
                b.setStyle(NotificationCompat.CallStyle.forIncomingCall(who, decline, answer));
                styled = true;
            } catch (RuntimeException e) {
                Log.w(TAG, "call style: " + e.getClass().getSimpleName());
            }
        }
        if (!styled) {
            b.addAction(0, DialerText.label("decline", ta), decline).addAction(0, DialerText.label("answer", ta), answer);
        }
        NotificationManagerCompat.from(c).notify(ID, b.build());
    }

    @android.annotation.SuppressLint("MissingPermission") // permission checked before the call (or SecurityException caught); lint cannot see the helper
    private static void ongoing(Context c, CallInfo i) {
        ensureChannel(c);
        boolean ta = Jarvis.tamil(c);
        String status = i.kind == CallKind.ACTIVE ? DialerText.duration((System.currentTimeMillis() - i.connectedAt) / 1000) : DialerText.status(i.kind, i.incoming, ta);
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title(c, i))
                .setContentText(status)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setUsesChronometer(i.kind == CallKind.ACTIVE)
                .setWhen(i.connectedAt > 0 ? i.connectedAt : System.currentTimeMillis())
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(screen(c, 1))
                .addAction(0, DialerText.label("end", ta), action(c, ACTION_HANGUP, i.key, 4));
        NotificationManagerCompat.from(c).notify(ID, b.build());
    }
}
