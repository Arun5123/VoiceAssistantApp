package com.example.voiceassistant.features.schedmsg;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.autoreply.MessageSender;
import com.example.voiceassistant.features.autoreply.SpokenTime;

import java.util.List;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Scheduled messages at runtime: the saved list, one alarm for the earliest message (booked again
 * after a reboot by {@link #onBoot}), and sending when it's time: Jarvis says it's sending, sends
 * through {@link MessageSender} (SMS directly; WhatsApp/Telegram by driving the app when the phone
 * is unlocked and free, else through the chat notification's reply box), then posts a notification.
 * A locked or busy phone puts it off by 10 minutes (up to 2 hours) instead of failing.
 */
public final class SchedMsgs {
    private static final String TAG = "SchedMsgs";
    private static final String STORE = "schedmsg";
    private static final String KEY_LIST = "pending";
    private static final int REQUEST = 0x5C4E;
    private static final int NOTIFY_BASE = 0x5C40;
    static final long WAIT_MS = 10 * 60_000L;

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "sched-msg");
        t.setDaemon(true);
        return t;
    });

    private SchedMsgs() {}

    /** Boot / app update: alarms don't survive, so book the next one again (and send any missed). */
    public static void onBoot(Context context) {
        Context app = context.getApplicationContext();
        WORKER.execute(() -> {
            List<ScheduledMessage> all = load(app);
            long now = System.currentTimeMillis();
            boolean changed = false;
            for (ScheduledMessage m : ScheduledMessage.due(all, now)) {
                if (now - m.at > ScheduledMessage.STALE_MS) {
                    all.remove(m);
                    changed = true;
                    boolean ta = Jarvis.tamil(app);
                    Jarvis.notify(app, notifyId(m), ta ? "அனுப்பப்படாத மெசேஜ்" : "Scheduled message not sent",
                            (ta ? "போன் அணைந்திருந்ததால் " + m.person + " அவர்களுக்கு மெசேஜ் போகவில்லை: \"" : "Your phone was off, so the message to "
                                    + m.person + " didn't go: \"") + m.text + "\"");
                }
            }
            if (changed) save(app, all);
            reschedule(app, all);
        });
    }

    // ---------------------------------------------------------------- store

    static JsonStore store(Context context) {
        return JsonStore.of(context, STORE);
    }

    /** Background thread. */
    static List<ScheduledMessage> load(Context context) {
        return ScheduledMessage.decode(store(context).string(KEY_LIST, ""));
    }

    private static void save(Context context, List<ScheduledMessage> all) {
        store(context).put(KEY_LIST, ScheduledMessage.encode(all));
    }

    /** Adds the message and books the alarm. Background thread. */
    static void add(Context context, ScheduledMessage m) {
        Context app = context.getApplicationContext();
        List<ScheduledMessage> all = load(app);
        m.id = ScheduledMessage.newId(all, System.currentTimeMillis());
        all.add(m);
        save(app, all);
        reschedule(app, all);
    }

    /** Removes these messages (by id); how many went. Background thread. */
    static int remove(Context context, List<ScheduledMessage> gone) {
        Context app = context.getApplicationContext();
        List<ScheduledMessage> all = load(app);
        int n = 0;
        for (ScheduledMessage g : gone) {
            for (int i = all.size() - 1; i >= 0; i--) {
                if (all.get(i).id == g.id) {
                    all.remove(i);
                    n++;
                }
            }
        }
        save(app, all);
        reschedule(app, all);
        return n;
    }

    private static void reschedule(Context app, List<ScheduledMessage> all) {
        long next = ScheduledMessage.next(all);
        if (next < 0) Jarvis.cancel(app, DueReceiver.class, REQUEST);
        else Jarvis.scheduleAt(app, DueReceiver.class, REQUEST, Math.max(next, System.currentTimeMillis() + 2_000L), null);
    }

    private static int notifyId(ScheduledMessage m) {
        return NOTIFY_BASE + (int) (Math.abs(m.id) % 15);
    }

    // ---------------------------------------------------------------- sending

    /** The alarm: sends every message that is due, one after another. */
    public static class DueReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Context app = context.getApplicationContext();
            PendingResult result = goAsync();
            WORKER.execute(() -> {
                List<ScheduledMessage> due;
                try {
                    due = ScheduledMessage.due(load(app), System.currentTimeMillis());
                    if (due.isEmpty()) reschedule(app, load(app));
                } catch (RuntimeException e) {
                    Log.e(TAG, "Reading scheduled messages failed", e);
                    due = java.util.Collections.emptyList();
                } finally {
                    // Sending may wait on another app for a while: let the broadcast go now.
                    result.finish();
                }
                if (!due.isEmpty()) sendNext(app, due, 0, null);
            });
        }
    }

    private static void sendNext(Context app, List<ScheduledMessage> due, int i, BroadcastReceiver.PendingResult result) {
        if (i >= due.size()) {
            reschedule(app, load(app));
            if (result != null) result.finish();
            return;
        }
        ScheduledMessage m = due.get(i);
        boolean ta = Jarvis.tamil(app);
        String appName = ScheduledMessage.appLabel(m.app, ta);
        if (m.waits == 0) {
            Jarvis.announce(ta ? m.person + " அவர்களுக்கு நீங்கள் திட்டமிட்ட மெசேஜை " + appName + "-இல் இப்போது அனுப்புகிறேன்."
                    : "Sending your scheduled message to " + m.person + " on " + appName + " now.");
        }
        MessageSender.send(app, m.packageName(), m.person, m.number, m.text, false, (outcome, how) -> WORKER.execute(() -> {
            try {
                after(app, m, outcome, how, ta, appName);
            } catch (RuntimeException e) {
                Log.e(TAG, "After send failed", e);
            }
            sendNext(app, due, i + 1, result);
        }));
    }

    private static void after(Context app, ScheduledMessage m, MessageSender.Outcome outcome, String how, boolean ta, String appName) {
        Log.i(TAG, "Scheduled message to " + m.person + ": " + outcome + " (" + how + ")");
        List<ScheduledMessage> all = load(app);
        ScheduledMessage cur = null;
        for (ScheduledMessage x : all) if (x.id == m.id) cur = x;
        if (cur == null) return; // cancelled meanwhile
        if (outcome == MessageSender.Outcome.SENT) {
            all.remove(cur);
            save(app, all);
            Jarvis.notify(app, notifyId(m), ta ? "மெசேஜ் அனுப்பப்பட்டது" : "Scheduled message sent",
                    (ta ? m.person + " (" + appName + "): \"" : "To " + m.person + " on " + appName + ": \"") + m.text + "\"");
            return;
        }
        if (outcome == MessageSender.Outcome.LATER && cur.waits < ScheduledMessage.MAX_WAITS) {
            cur.waits++;
            cur.at = System.currentTimeMillis() + WAIT_MS;
            boolean tell = !cur.toldWaiting;
            cur.toldWaiting = true;
            save(app, all);
            if (tell) {
                String why = SchedMsgText.waitReason(how, ta);
                Jarvis.notify(app, notifyId(m), ta ? "மெசேஜ் காத்திருக்கிறது" : "Message waiting",
                        ta ? m.person + " அவர்களுக்கான மெசேஜ் " + why + " சில நிமிடங்களில் மீண்டும் முயல்கிறேன்."
                                : "The message to " + m.person + " is waiting " + why + " I'll try again in a few minutes.");
            }
            return;
        }
        all.remove(cur);
        save(app, all);
        String why = SchedMsgText.failReason(how, ta);
        String title = ta ? "மெசேஜ் அனுப்ப முடியவில்லை" : "Couldn't send scheduled message";
        String body = ta ? m.person + " அவர்களுக்கு " + appName + "-இல் அனுப்ப முடியவில்லை (" + why + "). மெசேஜ்: \"" + m.text + "\""
                : "I couldn't send it to " + m.person + " on " + appName + " (" + why + "). The message: \"" + m.text + "\"";
        Jarvis.notify(app, notifyId(m), title, body);
        Jarvis.announce(ta ? m.person + " அவர்களுக்கு மெசேஜ் அனுப்ப முடியவில்லை; விவரம் அறிவிப்பில் உள்ளது."
                : "I couldn't send the message to " + m.person + ". The details are in a notification.");
    }

    /** "on Friday at 10 AM" for the list and confirmations. */
    static String when(long at, boolean tamil) {
        return SpokenTime.when(at, System.currentTimeMillis(), TimeZone.getDefault(), tamil);
    }
}
