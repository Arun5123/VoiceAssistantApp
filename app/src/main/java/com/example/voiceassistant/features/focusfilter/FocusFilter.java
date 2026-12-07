package com.example.voiceassistant.features.focusfilter;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.api.PhoneEvents;
import com.example.voiceassistant.features.timetools.FocusScheduler;
import com.example.voiceassistant.services.NotificationReaderService;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The focus filter at runtime. Every incoming message, email and missed call is sorted by
 * {@link Importance} and kept in the {@link MessageLog} (for "what did I miss"). While focus is on
 * (its own "focus mode for 2 hours", or driving/busy mode, or a pomodoro session) Jarvis stays quiet
 * about held notifications, says urgent ones at once (the same caller twice in ten minutes, a contact
 * writing "urgent"), and when its own period ends says what came in.
 *
 * <p>Other apps' notifications are never cancelled: only Jarvis's own announcements are held.
 */
public final class FocusFilter {
    private FocusFilter() {}

    private static final String TAG = "FocusFilter";
    static final int REQUEST_CODE = 0xF0C5;
    static final int NOTIFICATION_ID = 0xF0C5;
    /** Without an end time, focus lasts an hour; never more than twelve. */
    static final long DEFAULT_MS = 3_600_000L;
    static final long MAX_MS = 12 * 3_600_000L;

    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final RepeatCalls CALLS = new RepeatCalls();
    private static final PhoneEvents.MessageListener ON_MESSAGE = FocusFilter::onMessage;
    private static final PhoneEvents.CallListener ON_CALL = FocusFilter::onCall;

    /** Cheap check for matches(), which has no Context: whether the filter's own period was on. */
    static volatile boolean activeHint;

    /** App start (FeatureHooks.onAppStart): listeners, screen/DND receiver, contacts, end alarm. */
    public static void init(Context context) {
        Context app = context.getApplicationContext();
        PhoneEvents.onMessage(ON_MESSAGE);
        PhoneEvents.onCallEnded(ON_CALL);
        try {
            AwayClock.register(app);
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't watch the screen", e);
        }
        FocusState st = FocusState.load(app);
        activeHint = st.on;
        IO.execute(() -> ContactBook.get().refreshIfStale(app));
        if (!st.on) return;
        if (System.currentTimeMillis() >= st.until) {
            MainThread.get().post(() -> finish(app, true));
        } else {
            Jarvis.scheduleAt(app, FocusEndReceiver.class, REQUEST_CODE, st.until, null);
        }
    }

    /**
     * Whether Jarvis should keep quiet about this notification (VoiceAssistantService asks before
     * offering to read it). False whenever focus is off. Main thread; no I/O beyond cached prefs.
     */
    public static boolean shouldHold(Context context, NotificationReaderService.Item item) {
        if (item == null || !filtering(context)) return false;
        String sender = item.groupChat && item.conversationTitle != null && !item.conversationTitle.isEmpty()
                ? item.conversationTitle : item.title;
        return Importance.classify(item.packageName, sender, item.text, item.groupChat, ContactBook.get()).level
                == Importance.Level.HOLD;
    }

    /** Own period, driving/busy mode, or a pomodoro session. */
    static boolean filtering(Context context) {
        Context ctx = context.getApplicationContext();
        if (FocusState.load(ctx).activeAt(System.currentTimeMillis())) return true;
        try {
            if (AwayClock.commsSince(ctx) > 0) return true;
            return FocusScheduler.load(ctx) != null;
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ the period

    static void start(Context context, long until) {
        Context ctx = context.getApplicationContext();
        FocusState old = FocusState.load(ctx);
        long now = System.currentTimeMillis();
        long start = old.activeAt(now) ? old.start : now;
        FocusState.save(ctx, true, start, until);
        activeHint = true;
        Jarvis.scheduleAt(ctx, FocusEndReceiver.class, REQUEST_CODE, until, null);
        IO.execute(() -> ContactBook.get().refreshIfStale(ctx));
    }

    /** Ends the own period; returns what came in during it, or null when it wasn't on. */
    static List<Entry> stop(Context context) {
        Context ctx = context.getApplicationContext();
        FocusState st = FocusState.load(ctx);
        Jarvis.cancel(ctx, FocusEndReceiver.class, REQUEST_CODE);
        activeHint = false;
        if (!st.on) return null;
        long now = System.currentTimeMillis();
        FocusState.save(ctx, false, st.start, Math.min(now, st.until));
        AwayClock.add(ctx, AwayWindow.FOCUS, st.start, Math.min(now, st.until));
        return MessageLog.since(ctx, st.start);
    }

    /** The end alarm: ends focus and says what came in. */
    static void onAlarm(Context context) {
        Context ctx = context.getApplicationContext();
        FocusState st = FocusState.load(ctx);
        if (!st.on) return;
        if (System.currentTimeMillis() < st.until - 60_000L) {
            Jarvis.scheduleAt(ctx, FocusEndReceiver.class, REQUEST_CODE, st.until, null); // extended meanwhile
            return;
        }
        finish(ctx, true);
    }

    private static void finish(Context ctx, boolean announce) {
        List<Entry> came = stop(ctx);
        if (came == null || !announce) return;
        String text = FocusReport.end(Jarvis.tamil(ctx), came);
        Jarvis.announce(text);
        Jarvis.notify(ctx, NOTIFICATION_ID, Jarvis.tamil(ctx) ? "ஃபோகஸ் முடிந்தது" : "Focus is over", text);
    }

    // ------------------------------------------------------------------ events

    private static void onMessage(Context context, String app, String sender, String text, boolean group, long timeMs) {
        if (context == null || app == null || app.equals(context.getPackageName())) return;
        Importance.Verdict v = Importance.classify(app, sender, text, group, ContactBook.get());
        Entry e = new Entry(app, sender, text, group, timeMs > 0 ? timeMs : System.currentTimeMillis(), v.kind, v.level);
        Context ctx = context.getApplicationContext();
        IO.execute(() -> {
            try {
                MessageLog.add(ctx, e);
            } catch (RuntimeException ex) {
                Log.w(TAG, "Couldn't log a message", ex);
            }
        });
        if (v.level == Importance.Level.URGENT && filtering(ctx)) {
            boolean tamil = Jarvis.tamil(ctx);
            Jarvis.announce(tamil ? e.person() + " அவசரமாக எழுதியிருக்கிறார்: " + e.shortText(12)
                    : "Urgent from " + e.person() + ": " + e.shortText(12));
        }
    }

    private static void onCall(Context context, String number, String name, boolean incoming, long seconds) {
        if (context == null || !incoming || seconds > 0) return;
        long now = System.currentTimeMillis();
        boolean repeated = CALLS.missed(number, name, now);
        Importance.Verdict v = Importance.missedCall(number, name, repeated, ContactBook.get());
        String who = name != null && !name.trim().isEmpty() ? name.trim() : number == null ? "" : number;
        Entry e = new Entry(Entry.CALL, who, "", false, now, v.kind, v.level);
        Context ctx = context.getApplicationContext();
        IO.execute(() -> {
            try {
                MessageLog.add(ctx, e);
            } catch (RuntimeException ex) {
                Log.w(TAG, "Couldn't log a call", ex);
            }
        });
        if (repeated && filtering(ctx)) {
            int n = CALLS.count(number, name, now);
            String spoken = who.isEmpty() ? null : who;
            boolean tamil = Jarvis.tamil(ctx);
            Jarvis.announce(tamil
                    ? (spoken == null ? "ஒரே எண்" : spoken) + " பத்து நிமிடத்தில் " + n + " முறை அழைத்தார். அவசரமாக இருக்கலாம்."
                    : (spoken == null ? "The same number" : spoken) + " has called " + times(n) + " in ten minutes. It may be urgent.");
        }
    }

    static String times(int n) {
        return n <= 2 ? "twice" : n + " times";
    }
}
