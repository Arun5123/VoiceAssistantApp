package com.example.voiceassistant.features.callguard;

import android.Manifest;
import android.app.role.RoleManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.ContactsContract;
import android.telecom.TelecomManager;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.assist.CallAssistant;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.api.PhoneEvents;
import com.example.voiceassistant.features.autoreply.MessageSender;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.Conversation;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Call screening and polite auto-decline at runtime.
 *
 * <p>Screening (feature 8): when the user made Jarvis the phone's call-screening app (Android's
 * own "Caller ID &amp; spam app" role, asked for from Settings), {@link JarvisCallScreeningService}
 * hands every call from a number that isn't saved here: Jarvis says what it can tell from the
 * number, silences spam-looking ones when the user turned that on, and after a missed unknown call
 * offers to text "Who is this, please?" (sent only after a yes). Android doesn't let any app talk
 * to the caller on the call, so Jarvis never pretends to.
 *
 * <p>Auto-decline (feature 9): while a window is on, calls it covers are declined (by the screening
 * service when it sees the call, otherwise by {@link TelecomManager#endCall} when the phone starts
 * ringing) and texted once per number; a caller who tries again within 3 minutes rings through.
 * When the window ends Jarvis says who called and who got the text. The user approved these texts
 * when starting the window, like auto-reply.
 */
public final class CallGuard {
    private CallGuard() {}

    private static final String TAG = "CallGuard";
    static final String STORE = "callguard";
    private static final String KEY_SESSION = "session";
    private static final String KEY_LAST = "last_session";
    private static final String KEY_SCREEN = "screen_on";
    private static final String KEY_SILENCE = "silence_spam";
    private static final String KEY_SPAM = "spam_numbers";
    private static final String KEY_LAST_UNKNOWN = "last_unknown";
    static final int REQUEST_END = 0xCA6D;
    private static final int NOTIFY_END = 0xCA6D;
    private static final int NOTIFY_MISSED = 0xCA6E;
    /** The text offered after a missed unknown call; {@link CallTexts#withNote} adds the assistant note when it is sent (R7). */
    static final String WHO_IS_THIS = "Hi, I missed your call. Who is this, please?";

    static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "call-guard");
        t.setDaemon(true);
        return t;
    });

    /** Numbers Jarvis declined lately (key -> time), so other call features leave those calls alone. */
    private static final Map<String, Long> DECLINED = new ConcurrentHashMap<>();
    private static final PhoneEvents.CallListener LISTENER = CallGuard::onCallEnded;

    /** What the screening service should do with a call. */
    enum Verdict { ALLOW, SILENCE, REJECT }

    // ------------------------------------------------------------------ hooks

    /** App-start hook: hears when calls end, and ends a window whose time passed while the phone was off. */
    public static void init(Context context) {
        Context app = context.getApplicationContext();
        PhoneEvents.onCallEnded(LISTENER);
        com.example.voiceassistant.features.callfollow.CallFollow.setSpamCheck((c, n) -> CallerInfo.spamLooking(n, false, isMarkedSpam(c, n)));
        WORKER.execute(() -> {
            DeclineSession s = session(app);
            if (s.isExpired(System.currentTimeMillis())) finish(app, true);
            else if (s.isOn()) Jarvis.scheduleAt(app, DeclineEndReceiver.class, REQUEST_END, s.until, null);
        });
    }

    /**
     * From the phone-state broadcast when the phone starts ringing (the lead wires this in
     * CallStateReceiver). Declines the call if an auto-decline window covers it. Returns at once;
     * the decision runs in the background.
     */
    public static void onRinging(Context context, String number) {
        if (number == null || number.trim().isEmpty()) return; // the broadcast without the number; the next one has it
        Context app = context.getApplicationContext();
        // A moment after CallAssistant has reset its own state for this ring.
        MainThread.get().postDelayed(() -> WORKER.execute(() -> {
            try {
                ringing(app, number);
            } catch (RuntimeException e) {
                Log.e(TAG, "Auto-decline failed", e);
            }
        }), 300);
    }

    /** True when Jarvis declined a call from this number in the last 2 minutes (call announcer, text-back: leave it). */
    public static boolean declinedRecently(String number) {
        Long at = DECLINED.get(CallerInfo.key(number));
        return at != null && System.currentTimeMillis() - at < 120_000L;
    }

    /**
     * What to say while an unknown number rings ("Unknown number calling, a Chennai landline: 044 ...").
     * For CallAnnouncer, when the caller isn't in the contacts.
     */
    public static String unknownCallerIntro(Context context, String number, boolean tamil) {
        return CallerInfo.intro(number, CallerInfo.spamLooking(number, false, isMarkedSpam(context, number)), tamil);
    }

    // ------------------------------------------------------------------ the screening role

    /** Whether Jarvis is the phone's call-screening app (Android 10+). */
    public static boolean hasScreeningRole(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false;
        RoleManager rm = context.getSystemService(RoleManager.class);
        return rm != null && rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) && rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING);
    }

    /**
     * The system dialog that asks the user to make Jarvis the call-screening app; null before
     * Android 10 or when the phone has no such role. Start it from an Activity with
     * startActivityForResult (Settings button).
     */
    public static Intent screeningRoleRequest(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null;
        RoleManager rm = context.getSystemService(RoleManager.class);
        if (rm == null || !rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) return null;
        return rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING);
    }

    // ------------------------------------------------------------------ settings

    static JsonStore store(Context context) {
        return JsonStore.of(context, STORE);
    }

    static boolean screeningOn(Context context) {
        return store(context).flag(KEY_SCREEN, false);
    }

    static void setScreening(Context context, boolean on) {
        store(context).put(KEY_SCREEN, on);
    }

    static boolean silenceSpam(Context context) {
        return store(context).flag(KEY_SILENCE, false);
    }

    static void setSilenceSpam(Context context, boolean on) {
        store(context).put(KEY_SILENCE, on);
    }

    static boolean isMarkedSpam(Context context, String number) {
        String key = CallerInfo.key(number);
        if (key.length() < 6) return false;
        for (String n : store(context).string(KEY_SPAM, "").split(",")) if (n.equals(key)) return true;
        return false;
    }

    /** Marks the last unknown caller as spam; their number, or null when there was none. */
    static String markLastUnknownAsSpam(Context context) {
        String number = lastUnknown(context);
        if (number == null) return null;
        Set<String> all = new LinkedHashSet<>();
        for (String n : store(context).string(KEY_SPAM, "").split(",")) if (!n.isEmpty()) all.add(n);
        all.add(CallerInfo.key(number));
        while (all.size() > 200) all.remove(all.iterator().next());
        store(context).put(KEY_SPAM, String.join(",", all));
        return number;
    }

    /** The newest missed unknown number within a day, or null. */
    static String lastUnknown(Context context) {
        String v = store(context).string(KEY_LAST_UNKNOWN, "");
        int bar = v.indexOf('|');
        if (bar <= 0) return null;
        try {
            long at = Long.parseLong(v.substring(bar + 1));
            if (System.currentTimeMillis() - at > 86_400_000L) return null;
        } catch (NumberFormatException e) {
            return null;
        }
        return v.substring(0, bar);
    }

    // ------------------------------------------------------------------ decline window

    static DeclineSession session(Context context) {
        return DeclineSession.decode(store(context).string(KEY_SESSION, ""));
    }

    static DeclineSession lastSession(Context context) {
        return DeclineSession.decode(store(context).string(KEY_LAST, ""));
    }

    private static void save(Context context, DeclineSession s) {
        store(context).put(KEY_SESSION, s.encode());
    }

    static void start(Context context, DeclineSession s) {
        Context app = context.getApplicationContext();
        WORKER.execute(() -> {
            save(app, s);
            Jarvis.scheduleAt(app, DeclineEndReceiver.class, REQUEST_END, s.until, null);
        });
    }

    /** Ends the window now; its summary, or null when none was on. Background thread. */
    static String stop(Context context, boolean tamil) {
        Context app = context.getApplicationContext();
        DeclineSession s = session(app);
        if (!s.isOn()) return null;
        store(app).put(KEY_LAST, s.encode());
        save(app, new DeclineSession());
        Jarvis.cancel(app, DeclineEndReceiver.class, REQUEST_END);
        return s.summary(tamil);
    }

    /** The end alarm or a late app start: stop and say what happened. Background thread. */
    static void finish(Context app, boolean announce) {
        boolean ta = Jarvis.tamil(app);
        DeclineSession s = session(app);
        if (!s.isOn()) return;
        if (System.currentTimeMillis() < s.until - 60_000L) {
            Jarvis.scheduleAt(app, DeclineEndReceiver.class, REQUEST_END, s.until, null); // extended meanwhile
            return;
        }
        String summary = stop(app, ta);
        if (summary == null || !announce) return;
        String title = ta ? "அழைப்புகள் மீண்டும் ஒலிக்கும்" : "Calls ring again";
        Jarvis.announce((ta ? "அழைப்பு நிராகரிப்பு முடிந்தது. " : "Your calls will ring again. ") + summary);
        Jarvis.notify(app, NOTIFY_END, title, summary);
    }

    private static void ringing(Context app, String number) {
        long now = System.currentTimeMillis();
        String ringName = contactName(app, number);
        if ((ringName == null || ringName.isEmpty()) && com.example.voiceassistant.features.callfollow.BlockList.isBlocked(app, number) && endCall(app)) {
            DECLINED.put(CallerInfo.key(number), now);
            CallAssistant.markHandled(app);
            return;
        }
        DeclineSession s = session(app);
        if (!s.isOn()) return;
        if (s.isExpired(now)) {
            finish(app, true);
            return;
        }
        // The screening service may have handled this very call already.
        for (DeclineSession.Call call : s.calls) {
            if (CallerInfo.same(call.number, number) && now - call.at < 15_000L) return;
        }
        String name = contactName(app, number);
        DeclineSession.Decision d = s.decide(number, name, now);
        if (d == DeclineSession.Decision.PASS) return;
        if (d == DeclineSession.Decision.PASS_REPEAT) {
            s.record(number, name, now, true);
            save(app, s);
            return;
        }
        if (!endCall(app)) {
            Log.i(TAG, "Couldn't decline (no answer-calls permission or not allowed); leaving it ringing");
            return;
        }
        DECLINED.put(CallerInfo.key(number), now);
        CallAssistant.markHandled(app); // no second text from the text-back assistant
        DeclineSession.Call call = s.record(number, name, now, false);
        save(app, s);
        if (d == DeclineSession.Decision.DECLINE_AND_TEXT) textCaller(app, s.startedAt, call, s.text);
    }

    /**
     * From {@link JarvisCallScreeningService}: what to do with an incoming call (always answered
     * within 4 seconds, ALLOW when unsure). Main thread.
     */
    static void screen(Context context, String number, boolean verificationFailed, Consumer<Verdict> respond) {
        Context app = context.getApplicationContext();
        AtomicBoolean answered = new AtomicBoolean(false);
        Consumer<Verdict> once = v -> {
            if (answered.compareAndSet(false, true)) respond.accept(v);
        };
        MainThread.get().postDelayed(() -> once.accept(Verdict.ALLOW), 4_000);
        WORKER.execute(() -> {
            Verdict v = Verdict.ALLOW;
            try {
                v = decideScreen(app, number, verificationFailed);
            } catch (RuntimeException e) {
                Log.e(TAG, "Screening failed", e);
            }
            Verdict result = v;
            MainThread.get().post(() -> once.accept(result));
        });
    }

    private static Verdict decideScreen(Context app, String number, boolean verificationFailed) {
        long now = System.currentTimeMillis();
        String name = contactName(app, number);
        if ((name == null || name.isEmpty()) && com.example.voiceassistant.features.callfollow.BlockList.isBlocked(app, number)) {
            DECLINED.put(CallerInfo.key(number), now); // other call features leave it alone; callfollow does not ask again
            return Verdict.REJECT;
        }
        DeclineSession s = session(app);
        if (s.isExpired(now)) finish(app, true);
        else if (s.isOn()) {
            DeclineSession.Decision d = s.decide(number, name, now);
            if (d == DeclineSession.Decision.PASS_REPEAT) {
                s.record(number, name, now, true);
                save(app, s);
            } else if (d == DeclineSession.Decision.DECLINE || d == DeclineSession.Decision.DECLINE_AND_TEXT) {
                DECLINED.put(CallerInfo.key(number), now);
                DeclineSession.Call call = s.record(number, name, now, false);
                save(app, s);
                if (d == DeclineSession.Decision.DECLINE_AND_TEXT) textCaller(app, s.startedAt, call, s.text);
                return Verdict.REJECT;
            }
        }
        if (name != null && !name.isEmpty()) return Verdict.ALLOW; // a contact: normal ringing
        boolean spam = CallerInfo.spamLooking(number, verificationFailed, isMarkedSpam(app, number));
        if (spam && silenceSpam(app)) {
            Log.i(TAG, "Silenced a spam-looking call");
            return Verdict.SILENCE;
        }
        // CallAnnouncer already speaks for ringing calls when "announce calls" is on (with our intro).
        if (screeningOn(app) && !ConfigManager.isAnnounceCalls(app)) {
            Jarvis.announce(CallerInfo.intro(number, spam, Jarvis.tamil(app)));
        }
        return Verdict.ALLOW;
    }

    /** Sends the window's text once, then notes it. Background thread. */
    private static void textCaller(Context app, long sessionStart, DeclineSession.Call call, String text) {
        // R7: the caller is told an automated assistant wrote this.
        MessageSender.send(app, "sms", call.name.isEmpty() ? call.number : call.name, call.number, CallTexts.withNote(text), false,
                (outcome, how) -> WORKER.execute(() -> {
                    DeclineSession cur = session(app);
                    if (cur.startedAt != sessionStart) return; // a new window began meanwhile
                    for (DeclineSession.Call c : cur.calls) {
                        if (c.at == call.at && CallerInfo.same(c.number, call.number)) c.texted = outcome == MessageSender.Outcome.SENT;
                    }
                    save(app, cur);
                    Log.i(TAG, "Auto-decline text: " + outcome + " (" + how + ")");
                }));
    }

    // ------------------------------------------------------------------ call answering: decline and text (batch 14h)

    private static final String KEY_ANSWER_TEXTED = "answer_texted";
    private static final long ANSWER_TEXT_GAP_MS = 6 * 60 * 60 * 1000L;

    /**
     * Call answering's text route: declines the ringing call (when {@code decline}) and sends the caller {@code text} once.
     * Same rules as the auto-decline text: never to a hidden number, short code, landline or telemarketer ({@link CallerInfo#textable}),
     * and only once per number in six hours. Blocking; call from a background thread.
     *
     * @return "sent", "notTextable", "alreadyTexted", "failed" (text not sent), or "declineFailed" (the call could not be declined: nothing sent)
     */
    public static String declineAndText(Context context, String number, String contactName, String text, boolean decline) {
        Context app = context.getApplicationContext();
        if (decline) {
            boolean ended = com.example.voiceassistant.features.dialer.CallHub.get().declineRinging() || endCall(app);
            if (!ended) return "declineFailed";
            if (number != null && !number.trim().isEmpty()) DECLINED.put(CallerInfo.key(number), System.currentTimeMillis());
            CallAssistant.markHandled(app); // no second text from the text-back assistant
        }
        return textOnce(app, number, contactName, text);
    }

    /** Whether a text could be sent to this number at all (not hidden, a short code, a landline or a telemarketer). */
    public static boolean canText(String number) {
        return number != null && !number.trim().isEmpty() && CallerInfo.kind(number) != CallerInfo.Kind.HIDDEN && CallerInfo.textable(number);
    }

    /** Whether the "once per number" text already went to this number in the last six hours (read only, sends nothing). */
    public static boolean textedRecently(Context app, String number) {
        try {
            if (number == null || number.trim().isEmpty()) return false;
            String key = CallerInfo.key(number);
            long now = System.currentTimeMillis();
            for (String part : store(app).string(KEY_ANSWER_TEXTED, "").split(";")) {
                int c = part.indexOf(':');
                if (c <= 0 || !part.substring(0, c).equals(key)) continue;
                try {
                    if (now - Long.parseLong(part.substring(c + 1)) <= ANSWER_TEXT_GAP_MS) return true;
                } catch (NumberFormatException e) {
                    // skip a damaged entry
                }
            }
        } catch (RuntimeException e) {
            return false;
        }
        return false;
    }

    /** The "once per number" text: see {@link #declineAndText}. Blocking, background thread. */
    public static String textOnce(Context app, String number, String contactName, String text) {
        try {
            if (number == null || number.trim().isEmpty() || CallerInfo.kind(number) == CallerInfo.Kind.HIDDEN || !CallerInfo.textable(number)) return "notTextable";
            String key = CallerInfo.key(number);
            long now = System.currentTimeMillis();
            JsonStore st = store(app);
            StringBuilder keep = new StringBuilder();
            boolean again = false;
            for (String part : st.string(KEY_ANSWER_TEXTED, "").split(";")) {
                int c = part.indexOf(':');
                if (c <= 0) continue;
                long at;
                try {
                    at = Long.parseLong(part.substring(c + 1));
                } catch (NumberFormatException e) {
                    continue;
                }
                if (now - at > ANSWER_TEXT_GAP_MS) continue;
                if (part.substring(0, c).equals(key)) again = true;
                keep.append(part).append(';');
            }
            if (again) return "alreadyTexted";
            final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
            final MessageSender.Outcome[] out = new MessageSender.Outcome[1];
            MessageSender.send(app, "sms", contactName == null || contactName.isEmpty() ? number : contactName, number, text, false, (outcome, how) -> {
                out[0] = outcome;
                latch.countDown();
            });
            try {
                latch.await(10, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            if (out[0] != MessageSender.Outcome.SENT) return "failed";
            keep.append(key).append(':').append(now).append(';');
            st.put(KEY_ANSWER_TEXTED, keep.toString());
            return "sent";
        } catch (RuntimeException e) {
            Log.w(TAG, "textOnce: " + e.getClass().getSimpleName());
            return "failed";
        }
    }

    @SuppressWarnings("deprecation")
    private static boolean endCall(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false;
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        TelecomManager tm = context.getSystemService(TelecomManager.class);
        try {
            return tm != null && tm.endCall();
        } catch (SecurityException | UnsupportedOperationException e) {
            Log.w(TAG, "endCall failed: " + e.getMessage());
            return false;
        }
    }

    // ------------------------------------------------------------------ after a missed unknown call

    private static void onCallEnded(Context context, String number, String name, boolean incoming, long seconds) {
        if (!incoming || seconds > 0 || (name != null && !name.isEmpty())) return;
        if (number == null || CallerInfo.key(number).length() < 6 || declinedRecently(number)) return;
        Context app = context.getApplicationContext();
        WORKER.execute(() -> {
            try {
                missedUnknown(app, number);
            } catch (RuntimeException e) {
                Log.e(TAG, "Missed-call offer failed", e);
            }
        });
    }

    private static void missedUnknown(Context app, String number) {
        if (!screeningOn(app)) return;
        String saved = contactName(app, number);
        if (saved != null && !saved.isEmpty()) return; // the call log's name was just stale
        store(app).put(KEY_LAST_UNKNOWN, number + "|" + System.currentTimeMillis());
        if (ConfigManager.isCallAssistantEnabled(app)) return; // the text-back assistant already texts missed callers
        boolean spam = CallerInfo.spamLooking(number, false, isMarkedSpam(app, number));
        if (spam || !CallerInfo.textable(number)) return; // never text a scam or a landline
        boolean ta = Jarvis.tamil(app);
        MainThread.get().post(() -> {
            boolean talking = Jarvis.converse(c -> offerWhoIsThis(c, number));
            if (!talking) {
                Jarvis.notify(app, NOTIFY_MISSED, ta ? "தெரியாத எண்ணிலிருந்து தவறிய அழைப்பு" : "Missed call from an unknown number",
                        CallerInfo.spoken(number) + (ta ? ". \"கடைசி தெரியாத எண்ணுக்கு யார் என்று கேள்\" என்று சொல்லுங்கள்."
                                : ". Say \"text the last unknown caller who is this\" and I'll ask who it was."));
            }
        });
    }

    /** "You missed a call from ... Shall I text them 'Who is this, please?'" — sends only after a yes. */
    static void offerWhoIsThis(Conversation c, String number) {
        String about = CallerInfo.spoken(number);
        String text = CallTexts.withNote(WHO_IS_THIS);
        c.ask(c.t(about + " என்ற தெரியாத எண்ணிலிருந்து அழைப்பு தவறியது. \"" + text + "\" என்று மெசேஜ் அனுப்பட்டுமா?",
                "You missed a call from an unknown number, " + about + ". Shall I text them \"" + text + "\"?"), reply -> {
            String r = reply.toLowerCase(java.util.Locale.ROOT);
            if (r.matches(".*\\b(?:spam|scam|telemarketing|block)\\b.*")) {
                WORKER.execute(() -> markLastUnknownAsSpam(c.context()));
                c.say(c.t("சரி, அதை ஸ்பேம் என்று குறித்தேன்.", "Okay, I've marked it as spam. I won't offer to text it again."), false, null);
                return true;
            }
            if (c.isYes(reply)) {
                sendWhoIsThis(c, number);
                return true;
            }
            if (c.isNo(reply)) {
                c.say(c.t("சரி.", "Okay, I'll leave it."), false, null);
                return true;
            }
            return false;
        });
    }

    static void sendWhoIsThis(Conversation c, String number) {
        // R7: the person is told an automated assistant wrote this.
        MessageSender.send(c.context(), "sms", number, number, CallTexts.withNote(WHO_IS_THIS), false, (outcome, how) -> {
            if (outcome == MessageSender.Outcome.SENT) {
                c.say(c.t("அனுப்பினேன். பதில் வந்தால் சொல்கிறேன்.", "Sent. I'll tell you if they reply."), false, null);
            } else if ("no_sms_permission".equals(how)) {
                c.say(c.t("மெசேஜ் அனுப்ப அனுமதி இல்லை. அமைப்புகளில் அனுமதி கொடுங்கள்.",
                        "I don't have permission to send texts. Please allow SMS in Jarvis Settings."), false, null);
            } else {
                c.say(c.t("மன்னிக்கவும், அனுப்ப முடியவில்லை.", "Sorry, I couldn't send it."), false, null);
            }
        });
    }

    // ------------------------------------------------------------------ contacts

    /** The contact's name for a number, or null when it isn't saved. Background thread. */
    static String contactName(Context context, String number) {
        if (number == null || CallerInfo.key(number).length() < 6) return null;
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null;
        try (Cursor c = context.getContentResolver().query(
                Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
                new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && c.getString(0) != null && !c.getString(0).isEmpty()) return c.getString(0);
        } catch (RuntimeException e) {
            Log.w(TAG, "Phone lookup failed: " + e.getMessage());
        }
        return null;
    }

    static TimeZone tz() {
        return TimeZone.getDefault();
    }
}
