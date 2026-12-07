package com.example.voiceassistant.features.callnotes;

import android.Manifest;
import android.app.NotificationManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.api.PhoneEvents;
import com.example.voiceassistant.utils.ReminderScheduler;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * After-call notes at runtime: listens for {@link PhoneEvents#onCallEnded}, and after an answered
 * call longer than 20 seconds asks "Anything to remember from that call with Ravi?" (never while
 * driving, in busy mode or in Do Not Disturb; "stop asking after calls" turns it off). When Jarvis
 * is busy it tries again a little later, then leaves a notification instead.
 */
public final class CallNotes {
    private CallNotes() {}

    private static final String TAG = "CallNotes";
    static final String STORE = "callnotes";
    private static final String KEY_NOTES = "notes";
    private static final String KEY_ASK = "ask_after_calls";
    private static final String KEY_LAST_CALL = "last_call";
    private static final int NOTIFICATION_ID = 0xCA11;
    /** Let the dialer give the audio back before Jarvis speaks. */
    private static final long FIRST_DELAY_MS = 4_000;
    private static final long RETRY_DELAY_MS = 30_000;
    private static final int RETRIES = 2;

    static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "callnotes");
        t.setDaemon(true);
        return t;
    });

    private static final PhoneEvents.CallListener LISTENER = CallNotes::onCallEnded;
    private static volatile long lastAskAt;

    /** The real phone behind {@link CallNoteFlow}. */
    static CallNoteFlow.Env realEnv() {
        return new CallNoteFlow.Env() {
            @Override
            public void save(Context context, CallNote note) {
                Context app = context.getApplicationContext();
                WORK.execute(() -> CallNotes.save(app, note));
            }

            @Override
            public void remind(Context context, String text, long at) {
                ReminderScheduler.schedule(context.getApplicationContext(), text, at);
            }

            @Override
            public void setAsking(Context context, boolean on) {
                CallNotes.setAsking(context, on);
            }

            @Override
            public long now() {
                return System.currentTimeMillis();
            }
        };
    }

    /** App-start hook: listens for calls ending. */
    public static void init(Context context) {
        PhoneEvents.onCallEnded(LISTENER);
        com.example.voiceassistant.features.callfollow.CallFollow.setNoteBridge(new com.example.voiceassistant.features.callfollow.CallFollow.NoteBridge() {
            @Override
            public boolean wouldAsk(Context c, String number, String name, long seconds) {
                return CallPromptRules.shouldAsk(seconds, isAsking(c), quietNow(c), number, name, Long.MAX_VALUE);
            }

            @Override
            public void ask(com.example.voiceassistant.utils.Conversation conv, String name, String number, long seconds) {
                CallNoteFlow.start(conv, new CallNoteFlow.Call(name, number, System.currentTimeMillis(), seconds), true);
            }
        });
    }

    // ------------------------------------------------------------------ settings and store

    static boolean isAsking(Context context) {
        return store(context).flag(KEY_ASK, true);
    }

    static void setAsking(Context context, boolean on) {
        store(context).put(KEY_ASK, on);
    }

    static JsonStore store(Context context) {
        return JsonStore.of(context, STORE);
    }

    static synchronized List<CallNote> notes(Context context) {
        return CallNote.decode(store(context).string(KEY_NOTES, ""));
    }

    static synchronized void save(Context context, CallNote note) {
        store(context).put(KEY_NOTES, CallNote.encode(CallNote.add(notes(context), note)));
    }

    /** The last answered call (for "add a note from my last call"), or null. */
    static CallNoteFlow.Call lastCall(Context context) {
        List<CallNote> one = CallNote.decode(store(context).string(KEY_LAST_CALL, ""));
        if (one.isEmpty()) return null;
        CallNote n = one.get(0);
        return new CallNoteFlow.Call(n.name, n.number, n.at, n.seconds);
    }

    // ------------------------------------------------------------------ the call ended

    private static void onCallEnded(Context context, String number, String name, boolean incoming, long seconds) {
        if (seconds <= 0) return;
        Context app = context.getApplicationContext();
        long now = System.currentTimeMillis();
        WORK.execute(() -> {
            try {
                String who = name == null || name.trim().isEmpty() ? nameFor(app, number) : name.trim();
                CallNoteFlow.Call call = new CallNoteFlow.Call(who, number, now, seconds);
                store(app).put(KEY_LAST_CALL, CallNote.encode(java.util.Collections.singletonList(
                        new CallNote(who, number, now, seconds, "-"))));
                // Batch 14b: an unknown caller gets one after-call sequence from callfollow (save/block/skip, then this note question).
                if (com.example.voiceassistant.features.callfollow.CallFollow.willAskVoice(app, number, who, seconds)) return;
                if (!CallPromptRules.shouldAsk(seconds, isAsking(app), quietNow(app), number, who, now - lastAskAt)) return;
                lastAskAt = now;
                MainThread.get().postDelayed(() -> prompt(app, call, 0), FIRST_DELAY_MS);
            } catch (RuntimeException e) {
                Log.e(TAG, "After-call check failed", e);
            }
        });
    }

    private static void prompt(Context app, CallNoteFlow.Call call, int attempt) {
        if (Jarvis.converse(c -> CallNoteFlow.start(c, call, true))) return;
        if (attempt < RETRIES) {
            MainThread.get().postDelayed(() -> prompt(app, call, attempt + 1), RETRY_DELAY_MS);
            return;
        }
        boolean tamil = Jarvis.tamil(app);
        String who = CallNoteBook.who(call.name, call.number, tamil);
        Jarvis.notify(app, NOTIFICATION_ID, tamil ? "அழைப்புக் குறிப்பு" : "Call note",
                tamil ? who + " உடனான அழைப்பில் நினைவில் வைக்க ஏதாவது? 'என் கடைசி அழைப்புக்கு குறிப்பு சேர்' என்று சொல்லுங்கள்."
                        : "Anything to remember from your call with " + who + "? Say \"add a note from my last call\".");
    }

    /** Driving or busy mode, or Do Not Disturb. */
    static boolean quietNow(Context app) {
        long now = System.currentTimeMillis();
        try {
            String comms = app.getSharedPreferences("feature_comms", Context.MODE_PRIVATE).getString("mode_state", "");
            if (CallPromptRules.commsModeOn(comms, now)) return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "Driving mode unknown", e);
        }
        NotificationManager nm = app.getSystemService(NotificationManager.class);
        return nm != null && nm.getCurrentInterruptionFilter() > NotificationManager.INTERRUPTION_FILTER_ALL;
    }

    /** The saved contact name for a number, or "" (background thread). */
    static String nameFor(Context app, String number) {
        if (number == null || number.trim().isEmpty()) return "";
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return "";
        Uri uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number));
        try (Cursor c = app.getContentResolver().query(uri, new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0) == null ? "" : c.getString(0);
        } catch (RuntimeException e) {
            Log.w(TAG, "Contact lookup failed", e);
        }
        return "";
    }
}
