package com.example.voiceassistant.features.followups;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.api.PhoneEvents;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The follow-up tracker on the phone: listens to message notifications of every app (WhatsApp,
 * Telegram, Teams, Gmail, Outlook, SMS) and to ended calls through {@link PhoneEvents}, keeps the
 * book, and wakes at the next deadline to ask "Ravi promised to send the document by Friday, and
 * nothing's come yet. Shall I send Ravi a polite reminder?" (a notification when Jarvis can't talk).
 */
public final class FollowUps {
    private FollowUps() {}

    private static final String TAG = "FollowUps";
    private static final int REQUEST_CHECK = 0xF011;
    private static final int NOTIFY_ID = 0xF011;
    /** Busy: try the conversation again this much later. */
    private static final long RETRY_MINUTES = 20;
    /** One thread for all book changes, so two notifications never overwrite each other's save. */
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "followups");
        t.setDaemon(true);
        return t;
    });

    private static volatile boolean registered;

    private static final PhoneEvents.MessageListener ON_MESSAGE = (context, app, sender, text, group, timeMs) -> {
        Context ctx = context.getApplicationContext();
        WORKER.execute(() -> onMessage(ctx, app, sender, text, group, timeMs));
    };

    private static final PhoneEvents.CallListener ON_CALL = (context, number, name, incoming, seconds) -> {
        Context ctx = context.getApplicationContext();
        WORKER.execute(() -> {
            try {
                FollowUpBook book = FollowUpStore.load(ctx);
                if (book.onCall(name, seconds, LocalDateTime.now())) commit(ctx, book);
            } catch (RuntimeException e) {
                Log.e(TAG, "Call check failed", e);
            }
        });
    };

    /** FeatureHooks (app start and service start): listen to messages and calls, and book the next check. */
    public static void init(Context context) {
        Context app = context.getApplicationContext();
        if (!registered) {
            registered = true;
            PhoneEvents.onMessage(ON_MESSAGE);
            PhoneEvents.onCallEnded(ON_CALL);
        }
        WORKER.execute(() -> {
            try {
                schedule(app, FollowUpStore.load(app));
            } catch (RuntimeException e) {
                Log.e(TAG, "Follow-up init failed", e);
            }
        });
    }

    private static void onMessage(Context context, String app, String sender, String text, boolean group, long timeMs) {
        try {
            if (!FollowUpStore.isOn(context)) return;
            LocalDateTime at = timeMs > 0 ? LocalDateTime.ofInstant(Instant.ofEpochMilli(timeMs), ZoneId.systemDefault()) : LocalDateTime.now();
            FollowUpBook book = FollowUpStore.load(context);
            FollowUpBook.Outcome o = book.onMessage(app, sender, text, group, at, Jarvis.ownerName(context));
            if (o != FollowUpBook.Outcome.IGNORED) commit(context, book);
        } catch (RuntimeException e) {
            Log.e(TAG, "Message check failed", e);
        }
    }

    /** Saves the book and books the alarm for its next deadline. */
    static void commit(Context context, FollowUpBook book) {
        FollowUpStore.save(context, book);
        schedule(context, book);
    }

    private static void schedule(Context context, FollowUpBook book) {
        LocalDateTime next = book.nextCheck(LocalDateTime.now());
        if (next == null) {
            Jarvis.cancel(context, Receiver.class, REQUEST_CHECK);
            return;
        }
        scheduleAt(context, next);
    }

    private static void scheduleAt(Context context, LocalDateTime at) {
        long millis = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        Jarvis.scheduleAt(context, Receiver.class, REQUEST_CHECK, millis, null);
    }

    /** The alarm at a deadline. Declared in the manifest by the lead. */
    public static class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Context app = context.getApplicationContext();
            PendingResult result = goAsync();
            WORKER.execute(() -> {
                try {
                    check(app);
                } catch (RuntimeException e) {
                    Log.e(TAG, "Follow-up check failed", e);
                } finally {
                    result.finish();
                }
            });
        }
    }

    /** At a deadline: brings up what's due, or posts a notification and tries again when Jarvis is busy. */
    static void check(Context context) {
        LocalDateTime now = LocalDateTime.now();
        FollowUpBook book = FollowUpStore.load(context);
        List<Promise> due = book.due(now);
        if (due.isEmpty()) {
            schedule(context, book);
            return;
        }
        if (!FollowUpBook.awake(now).equals(now)) {
            scheduleAt(context, FollowUpBook.awake(now));
            return;
        }
        boolean ta = Jarvis.tamil(context);
        MainThread.get().post(() -> {
            boolean talking = Jarvis.converse(c -> FollowUpFlow.alert(c, book, due, LocalDateTime.now(), actions(context, book, c.tamil())));
            if (talking) return;
            Promise first = due.get(0);
            Jarvis.notify(context, NOTIFY_ID, ta ? "பின்தொடர்தல்" : "Follow-up",
                    FollowUpText.capitalize(FollowUpText.promise(first, ta)) + (due.size() > 1
                            ? (ta ? " (மேலும் " + (due.size() - 1) + ")" : " (and " + (due.size() - 1) + " more)") : "") + ".");
            scheduleAt(context, FollowUpBook.awake(LocalDateTime.now().plusMinutes(RETRY_MINUTES)));
        });
    }

    /** What the flows do with a book the conversation holds. */
    static FollowUpFlow.Actions actions(Context context, FollowUpBook book, boolean tamil) {
        Context app = context.getApplicationContext();
        return new FollowUpFlow.Actions() {
            @Override
            public void save() {
                WORKER.execute(() -> {
                    try {
                        commit(app, merged(app, book));
                    } catch (RuntimeException e) {
                        Log.e(TAG, "Saving follow-ups failed", e);
                    }
                });
            }

            @Override
            public void send(Promise p, String text, FollowUpFlow.Sent sent) {
                FollowUpSender.send(app, p, text, tamil, sent);
            }
        };
    }

    /**
     * The conversation's copy with anything new from the store added (a copy: the conversation's
     * list is never touched here), so a message that arrived while Jarvis was talking is not lost.
     */
    private static FollowUpBook merged(Context context, FollowUpBook mine) {
        List<Promise> ours;
        synchronized (mine) {
            ours = new java.util.ArrayList<>(mine.items);
        }
        FollowUpBook out = new FollowUpBook(ours);
        for (Promise p : FollowUpStore.load(context).items) {
            Promise o = out.byId(p.id);
            if (o == null) {
                ours.add(p);
            } else if (p.status != Promise.Status.OPEN && o.status == Promise.Status.OPEN) {
                // Kept meanwhile (a message or a call came in): the store knows better.
                o.status = p.status;
                o.closedAt = p.closedAt;
            } else if (p.heardAt != null && (o.heardAt == null || p.heardAt.isAfter(o.heardAt))) {
                o.heardAt = p.heardAt;
                o.heardText = p.heardText;
            }
        }
        return out;
    }

    /** The book for a voice command (background thread), and the actions to save it. */
    static FollowUpBook load(Context context) {
        return FollowUpStore.load(context);
    }

    static void post(Runnable r) {
        WORKER.execute(r);
    }
}
