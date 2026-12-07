package com.example.voiceassistant.features.autoreply;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.api.PhoneEvents;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.ContactAliases;
import com.example.voiceassistant.utils.ContactHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Auto-reply at runtime: keeps the session, the saved allow-list, groups ("my family") and the
 * user's own text; listens to {@link PhoneEvents#onMessage} and answers allow-listed people once
 * per session through {@link MessageSender}; ends the session with an alarm and tells the user who
 * got a reply. All decisions run on one background thread, so two quick messages never send twice.
 */
public final class AutoReply {
    private static final String TAG = "AutoReply";
    static final String STORE = "autoreply";
    private static final String KEY_SESSION = "session";
    private static final String KEY_LAST = "last_session";
    private static final String KEY_LIST = "allow_list";
    private static final String KEY_GROUP = "group_";
    private static final String KEY_TEXT = "custom_text";
    private static final String KEY_TAMIL = "tamil_text";
    private static final int REQUEST_END = 0xA7E0;
    private static final int NOTIFY_ID = 0xA7E0;

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "auto-reply");
        t.setDaemon(true);
        return t;
    });
    private static final PhoneEvents.MessageListener LISTENER = AutoReply::onMessage;

    private AutoReply() {}

    /** App-start hook (runs after a reboot too): listens for messages and re-books the end alarm. */
    public static void init(Context context) {
        Context app = context.getApplicationContext();
        PhoneEvents.onMessage(LISTENER);
        WORKER.execute(() -> {
            AutoReplySession s = session(app);
            if (s.isExpired(System.currentTimeMillis())) finish(app, true);
            else if (s.isOn()) Jarvis.scheduleAt(app, EndReceiver.class, REQUEST_END, s.until, null);
        });
    }

    /**
     * True while an allow-list session is on. features.comms driving mode can check this to leave
     * replies to it, so only the people the user picked get one.
     */
    public static boolean isActive(Context context) {
        return session(context.getApplicationContext()).isActive(System.currentTimeMillis());
    }

    // ---------------------------------------------------------------- store

    static JsonStore store(Context context) {
        return JsonStore.of(context, STORE);
    }

    static AutoReplySession session(Context context) {
        return AutoReplySession.decode(store(context).string(KEY_SESSION, ""));
    }

    static AutoReplySession lastSession(Context context) {
        return AutoReplySession.decode(store(context).string(KEY_LAST, ""));
    }

    private static void save(Context context, AutoReplySession s) {
        store(context).put(KEY_SESSION, s.encode());
    }

    static List<AutoReplySession.Person> savedList(Context context) {
        return AutoReplySession.decodePeople(store(context).string(KEY_LIST, ""));
    }

    static void saveList(Context context, List<AutoReplySession.Person> people) {
        store(context).put(KEY_LIST, AutoReplySession.encodePeople(people));
    }

    /** "family" -> the people saved for "my family"; empty when not set. */
    static List<AutoReplySession.Person> group(Context context, String name) {
        return AutoReplySession.decodePeople(store(context).string(KEY_GROUP + name, ""));
    }

    static void saveGroup(Context context, String name, List<AutoReplySession.Person> people) {
        store(context).put(KEY_GROUP + name, AutoReplySession.encodePeople(people));
    }

    static String customText(Context context) {
        return store(context).string(KEY_TEXT, "");
    }

    static void setCustomText(Context context, String text) {
        store(context).put(KEY_TEXT, text == null ? "" : text.trim());
    }

    static boolean tamilText(Context context) {
        return store(context).flag(KEY_TAMIL, false);
    }

    static void setTamilText(Context context, boolean tamil) {
        store(context).put(KEY_TAMIL, tamil);
    }

    /** The exact words that will be sent for this session. */
    static String replyText(Context context, AutoReplySession s) {
        boolean ta = tamilText(context);
        String untilWords = s.untilSpoken ? SpokenTime.clock(s.until, TimeZone.getDefault(), ta) : "";
        return AutoReplyText.text(customText(context), s.state, ta, untilWords);
    }

    /** Spoken names -> people with contact name and number. Reads contacts: background thread only. */
    static List<AutoReplySession.Person> resolve(Context context, List<String> spoken) {
        List<AutoReplySession.Person> out = new ArrayList<>();
        for (String name : spoken) {
            String query = name;
            try {
                String alias = ContactAliases.resolve(context, name);
                if (alias != null) query = alias;
            } catch (RuntimeException ignored) {
                // no alias store yet
            }
            Contact c = null;
            try {
                c = ContactHelper.hasPermission(context) ? ContactHelper.findContactByName(context, query) : null;
            } catch (RuntimeException e) {
                Log.w(TAG, "Contact lookup failed", e);
            }
            out.add(new AutoReplySession.Person(name, c == null ? "" : c.getName(), c == null ? "" : c.getPhoneNumber()));
        }
        return out;
    }

    // ---------------------------------------------------------------- start / stop

    static void start(Context context, String state, List<AutoReplySession.Person> people, long until, boolean untilSpoken) {
        Context app = context.getApplicationContext();
        AutoReplySession s = new AutoReplySession();
        s.start(state, people, System.currentTimeMillis(), until, untilSpoken);
        WORKER.execute(() -> {
            save(app, s);
            Jarvis.scheduleAt(app, EndReceiver.class, REQUEST_END, until, null);
        });
        PhoneEvents.onMessage(LISTENER);
    }

    /** Ends the session now; the summary of who got replies, or null when none was on. Background thread. */
    static String stop(Context context, boolean tamil) {
        Context app = context.getApplicationContext();
        AutoReplySession s = session(app);
        if (!s.isOn()) return null;
        store(app).put(KEY_LAST, s.encode());
        save(app, new AutoReplySession());
        Jarvis.cancel(app, EndReceiver.class, REQUEST_END);
        return s.summary(tamil);
    }

    private static void finish(Context app, boolean announce) {
        boolean ta = Jarvis.tamil(app);
        String summary = stop(app, ta);
        if (summary == null || !announce) return;
        String title = ta ? "தானியங்கி பதில் முடிந்தது" : "Auto-reply ended";
        Jarvis.announce(title + ". " + summary);
        Jarvis.notify(app, NOTIFY_ID, title, summary);
    }

    /** The end-time alarm. */
    public static class EndReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Context app = context.getApplicationContext();
            PendingResult result = goAsync();
            WORKER.execute(() -> {
                try {
                    AutoReplySession s = session(app);
                    if (!s.isOn()) return;
                    if (System.currentTimeMillis() < s.until - 60_000L) {
                        Jarvis.scheduleAt(app, EndReceiver.class, REQUEST_END, s.until, null); // extended meanwhile
                        return;
                    }
                    finish(app, true);
                } catch (RuntimeException e) {
                    Log.e(TAG, "End failed", e);
                } finally {
                    result.finish();
                }
            });
        }
    }

    // ---------------------------------------------------------------- incoming messages

    private static void onMessage(Context context, String pkg, String sender, String text, boolean group, long timeMs) {
        Context app = context.getApplicationContext();
        WORKER.execute(() -> {
            try {
                handle(app, pkg, sender, text, group);
            } catch (RuntimeException e) {
                Log.e(TAG, "Auto-reply failed", e);
            }
        });
    }

    private static void handle(Context app, String pkg, String sender, String text, boolean group) {
        long now = System.currentTimeMillis();
        AutoReplySession s = session(app);
        if (!s.isOn()) return;
        if (s.isExpired(now)) {
            finish(app, true);
            return;
        }
        // Driving mode (features.comms) already answers everyone: never send a second reply.
        String comms = app.getSharedPreferences("feature_comms", Context.MODE_PRIVATE).getString("mode_state", "");
        if (AutoReplySession.commsModeActive(comms, now)) return;
        AutoReplySession.Person p = s.shouldReply(pkg, sender, text, group, now);
        if (p == null) return;
        String reply = replyText(app, s);
        s.begin(p, appName(pkg), now);
        save(app, s);
        String number = p.number;
        if (number.isEmpty() && MessageSender.isSmsApp(app, pkg) && sender.replaceAll("[+0-9 ()-]", "").isEmpty()) number = sender;
        MessageSender.send(app, pkg, sender, number, reply, true, (outcome, how) -> WORKER.execute(() -> {
            AutoReplySession cur = session(app);
            if (cur.started != s.started) return; // a new session began meanwhile
            cur.finished(p, outcome == MessageSender.Outcome.SENT, reply);
            save(app, cur);
            Log.i(TAG, "Auto-reply to " + p.label() + ": " + outcome + " (" + how + ")");
        }));
    }

    static String appName(String pkg) {
        if (pkg == null) return "";
        switch (pkg) {
            case "com.whatsapp": return "WhatsApp";
            case "com.whatsapp.w4b": return "WhatsApp Business";
            case "org.telegram.messenger": return "Telegram";
            case "org.thoughtcrime.securesms": return "Signal";
            case "com.microsoft.teams": return "Teams";
            case "com.facebook.orca": return "Messenger";
            case "com.instagram.android": return "Instagram";
            default: return "SMS";
        }
    }
}
