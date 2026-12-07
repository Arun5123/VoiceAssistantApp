package com.example.voiceassistant.features.companion;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.companion.store.MsgLog;
import com.example.voiceassistant.features.companion.store.MsgRecord;
import com.example.voiceassistant.features.companion.store.MsgStore;
import com.example.voiceassistant.features.focusfilter.ContactBook;
import com.example.voiceassistant.features.focusfilter.FocusFilter;
import com.example.voiceassistant.features.friend.FriendGate;
import com.example.voiceassistant.features.lockscreen.LockGate;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.utils.ConfigManager;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Companion runtime: saves every incoming message notification (and SMS) to the encrypted {@link MsgStore} and, while companion mode is
 * on, says a new important one once. Wiring: {@code Companion.init(context)} at app start (registers the notification listener),
 * {@link #noteSubText} from the notification reader (the Gmail account), {@link #onSms} from the SMS receiver.
 */
public final class Companion {
    private static final String TAG = "Companion";
    private static final String PREFS = "feature_companion";
    private static final String KEY_MODE = "mode";
    private static final String KEY_CAPTURE = "capture";
    private static final String KEY_KEEP_DAYS = "keep_days";

    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static Context app;
    /** Cheap check for matches(), which has no Context: companion mode was on at last load/change. */
    static volatile boolean modeHint;
    private static volatile boolean captureOn = true;

    private static final Map<String, String> SUB_TEXTS = new LinkedHashMap<String, String>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
            return size() > 120;
        }
    };

    private static final NotificationReaderService.Listener LISTENER = Companion::onNotification;

    private Companion() {}

    /** Disk and Keystore work for the feature: off the main thread. */
    static void background(Runnable r) {
        IO.execute(r);
    }

    /** App start (FeatureHooks.onAppStart): registers the notification listener, reads the two switches. */
    public static void init(Context context) {
        app = context.getApplicationContext();
        modeHint = prefs(app).getBoolean(KEY_MODE, false);
        captureOn = prefs(app).getBoolean(KEY_CAPTURE, true);
        NotificationReaderService.addListener(LISTENER);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean isModeOn(Context c) {
        return prefs(c).getBoolean(KEY_MODE, false);
    }

    public static void setMode(Context c, boolean on) {
        prefs(c).edit().putBoolean(KEY_MODE, on).apply();
        modeHint = on;
    }

    public static boolean isCapturing(Context c) {
        return prefs(c).getBoolean(KEY_CAPTURE, true);
    }

    public static void setCapturing(Context c, boolean on) {
        prefs(c).edit().putBoolean(KEY_CAPTURE, on).apply();
        captureOn = on;
    }

    /** D4 / R9: how long a saved message lives, 30 days unless the owner chose another number. */
    public static int keepDays(Context c) {
        try {
            return prefs(c).getInt(KEY_KEEP_DAYS, MsgLog.KEEP_DAYS);
        } catch (RuntimeException e) {
            return MsgLog.KEEP_DAYS;
        }
    }

    public static void setKeepDays(Context c, int days) {
        prefs(c).edit().putInt(KEY_KEEP_DAYS, Math.max(1, days)).apply();
    }

    /** Called by the notification reader just before it tells the listeners: the notification's sub-text (Gmail: the account). */
    public static void noteSubText(String key, String subText) {
        if (key == null || subText == null || subText.trim().isEmpty()) return;
        synchronized (SUB_TEXTS) {
            SUB_TEXTS.put(key, subText.trim());
        }
    }

    private static String subTextOf(String key) {
        synchronized (SUB_TEXTS) {
            String s = SUB_TEXTS.get(key);
            return s == null ? "" : s;
        }
    }

    // ------------------------------------------------------------------ capture

    private static void onNotification(NotificationReaderService.Item item) {
        if (app == null || item == null || !captureOn) return;
        Context ctx = app;
        String sub = subTextOf(item.key);
        IO.execute(() -> {
            try {
                Capture.Result r = Capture.fromItem(item, sub, ContactBook.get());
                if (r.records.isEmpty()) return;
                List<MsgRecord> added = MsgStore.get(ctx).append(r.records, r.exactTime);
                if (!added.isEmpty()) announce(ctx, item, added);
            } catch (RuntimeException e) {
                Log.w(TAG, "Couldn't save a message", e);
            }
        });
    }

    /** SMS receiver hook: saves the message (a copy of the same SMS from the notification is dropped as a duplicate). */
    public static void onSms(Context context, String sender, String body) {
        Context ctx = context.getApplicationContext();
        IO.execute(() -> {
            try {
                if (!isCapturing(ctx)) return;
                MsgRecord r = Capture.fromSms(sender, body, System.currentTimeMillis(), ContactBook.get());
                if (r == null) return;
                List<MsgRecord> one = new ArrayList<>();
                one.add(r);
                MsgStore.get(ctx).append(one, false);
            } catch (RuntimeException e) {
                Log.w(TAG, "Couldn't save an SMS", e);
            }
        });
    }

    // ------------------------------------------------------------------ announce

    private static void announce(Context ctx, NotificationReaderService.Item item, List<MsgRecord> added) {
        if (!isModeOn(ctx)) return;
        List<MsgRecord> say = Announce.worthSaying(added, PromoRules.get(ctx));
        if (say.isEmpty()) return;
        MainThread.get().post(() -> {
            try {
                boolean locked = LockGate.isLocked(ctx);
                boolean quiet = FriendGate.blocker(ctx, false) != null;
                boolean held = FocusFilter.shouldHold(ctx, item);
                if (!Announce.mayAnnounce(true, locked, quiet, held)) return;
                Jarvis.announce(Announce.line(say, ConfigManager.isTamilReplies(ctx)));
            } catch (RuntimeException e) {
                Log.w(TAG, "Couldn't announce", e);
            }
        });
    }

    // ------------------------------------------------------------------ the open report / reading, for "read them" and "add this"

    private static final long SESSION_MS = 3 * 60_000L;
    private static volatile long sessionAt;
    private static volatile MsgRecord lastRead;
    private static volatile List<MsgRecord> queue = new ArrayList<>();
    private static volatile int queuePos;

    static void openSession(List<MsgRecord> messages) {
        queue = new ArrayList<>(messages);
        queuePos = 0;
        sessionAt = System.currentTimeMillis();
    }

    static boolean sessionOpen() {
        return System.currentTimeMillis() - sessionAt < SESSION_MS && queuePos < queue.size();
    }

    /** The next up to {@code n} messages to read out. */
    static List<MsgRecord> takeNext(int n) {
        List<MsgRecord> all = queue;
        List<MsgRecord> out = new ArrayList<>();
        while (out.size() < n && queuePos < all.size()) out.add(all.get(queuePos++));
        if (!out.isEmpty()) lastRead = out.get(out.size() - 1);
        sessionAt = System.currentTimeMillis();
        return out;
    }

    static int remaining() {
        return Math.max(0, queue.size() - queuePos);
    }

    static MsgRecord lastRead() {
        return lastRead;
    }

    static void setLastRead(MsgRecord r) {
        lastRead = r;
    }
}
