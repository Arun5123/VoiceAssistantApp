package com.example.voiceassistant.features.comms;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

import com.example.voiceassistant.assist.CallAssistant;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.ConfigManager;

import java.util.TimeZone;

/**
 * Driving / busy mode at runtime: persists the {@link ModeState}, listens to new notifications and
 * auto-replies (once per sender per hour, never to groups or e-mail), and ends busy mode with an
 * alarm. When a mode ends the user hears who messaged.
 */
public final class CommsModes {
    private static final String TAG = "CommsModes";
    private static final String PREFS = "feature_comms";
    private static final String KEY_STATE = "mode_state";
    private static final String KEY_LAST = "last_mode_state";
    private static final int REQUEST_CODE = 0x0C0DE;
    private static final int NOTIFICATION_ID = 0x0C0DE;

    private static Context app;
    /** Cheap check for matches(), which has no Context: whether a mode was on at last load/change. */
    static volatile boolean activeHint;

    private static final NotificationReaderService.Listener LISTENER = CommsModes::onNotification;

    private CommsModes() {}

    /** App-start / service-start hook: registers the notification listener and restores the mode. */
    public static void init(Context context) {
        app = context.getApplicationContext();
        NotificationReaderService.addListener(LISTENER);
        ModeState st = load(app);
        activeHint = st.isOn();
        if (st.isExpired(System.currentTimeMillis())) finish(app, true);
    }

    /** Boot hook: alarms don't survive a reboot. */
    public static void onBoot(Context context) {
        init(context);
        ModeState st = load(app);
        if (st.isOn()) schedule(app, st.until);
    }

    static ModeState state(Context context) {
        return load(context.getApplicationContext());
    }

    static void start(Context context, String mode, String reason, long until, boolean untilSpoken) {
        init(context);
        ModeState st = new ModeState();
        st.start(mode, reason, System.currentTimeMillis(), until, untilSpoken);
        save(app, st);
        schedule(app, until);
    }

    /** The mode that ended last (for "who messaged me while I was driving"), or an empty state. */
    static ModeState lastEnded(Context context) {
        return ModeState.decode(prefs(context.getApplicationContext()).getString(KEY_LAST, ""));
    }

    /** Ends the mode now; returns the spoken summary (null when no mode was on). */
    static String stop(Context context, boolean tamil) {
        Context ctx = context.getApplicationContext();
        ModeState st = load(ctx);
        if (!st.isOn()) return null;
        String summary = st.summary(tamil);
        prefs(ctx).edit().putString(KEY_LAST, st.encode()).apply();
        st.clear();
        save(ctx, st);
        cancel(ctx);
        return summary;
    }

    /** Alarm at the end time: ends the mode and tells the user who messaged. */
    static void onExpired(Context context) {
        app = context.getApplicationContext();
        ModeState st = load(app);
        if (!st.isOn()) return;
        if (System.currentTimeMillis() < st.until - 60_000L) {
            schedule(app, st.until); // Mode was extended after this alarm was set.
            return;
        }
        finish(app, true);
    }

    private static void finish(Context ctx, boolean announce) {
        boolean tamil = ConfigManager.isTamilReplies(ctx);
        ModeState st = load(ctx);
        String what = ModeState.DRIVING.equals(st.mode) ? (tamil ? "டிரைவிங் மோட் முடிந்தது" : "Driving mode ended")
                : (tamil ? "பிஸி மோட் முடிந்தது" : "Busy mode ended");
        String summary = stop(ctx, tamil);
        if (summary == null || !announce) return;
        String text = what + ". " + summary;
        if (VoiceAssistantService.isRunning()) {
            VoiceAssistantService.announce(text);
        }
        CallAssistant.post(ctx, NOTIFICATION_ID, what, summary);
    }

    // ---------------------------------------------------------------- notifications

    private static void onNotification(NotificationReaderService.Item item) {
        if (app == null || item == null) return;
        ModeState st = load(app);
        if (!st.isOn()) return;
        long now = System.currentTimeMillis();
        if (st.isExpired(now)) {
            finish(app, true);
            return;
        }
        if (!NotificationReaderService.isMessagingApp(item.packageName) || ModeState.isEmailApp(item.packageName)) return;
        if (ModeState.isSummaryTitle(item.title, item.appName) || ModeState.isOwnAutoReply(item.text)) return;
        // Banks and shops are not people who messaged; never auto-reply to them or to OTP messages.
        if (ModeState.isServiceSender(item.title) || OtpExtractor.extract(item.title + " " + item.text) != null) return;
        st.recordMessage(item.packageName, item.title, item.appName);
        if (!ModeState.looksLikeGroupText(item.text)
                && st.shouldAutoReply(item.packageName, item.title, item.appName, item.canReply(), now)) {
            try {
                if (NotificationReaderService.reply(app, item, st.autoReplyText(TimeZone.getDefault()))) {
                    st.recordReply(item.packageName, item.title, now);
                }
            } catch (RuntimeException e) {
                Log.w(TAG, "Auto-reply failed", e);
            }
        }
        save(app, st);
    }

    // ---------------------------------------------------------------- storage and alarm

    private static ModeState load(Context ctx) {
        return ModeState.decode(prefs(ctx).getString(KEY_STATE, ""));
    }

    private static void save(Context ctx, ModeState st) {
        prefs(ctx).edit().putString(KEY_STATE, st.encode()).apply();
        activeHint = st.isOn();
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static void schedule(Context ctx, long at) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        // Inexact is fine (a few minutes late at most) and needs no exact-alarm grant.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pendingIntent(ctx));
    }

    private static void cancel(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(pendingIntent(ctx));
    }

    private static PendingIntent pendingIntent(Context ctx) {
        Intent intent = new Intent(ctx, ModeExpiryReceiver.class);
        return PendingIntent.getBroadcast(ctx, REQUEST_CODE, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
