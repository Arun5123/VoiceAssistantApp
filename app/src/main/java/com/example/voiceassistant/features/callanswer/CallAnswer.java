package com.example.voiceassistant.features.callanswer;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.telephony.TelephonyManager;
import android.util.Log;

import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.callguard.CallGuard;
import com.example.voiceassistant.features.companion.store.MsgRecord;
import com.example.voiceassistant.features.companion.store.MsgStore;
import com.example.voiceassistant.features.companion.store.Source;

import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Auto-answers selected incoming calls with a spoken assistant (see {@link AnswerFlow}). Hooks, from CallStateReceiver:
 * {@link #onRinging} when the phone rings, {@link #onPhoneState} for every state change (an answer or hang-up cancels the
 * timer). The decision runs when the timer fires, so a call the owner answered meanwhile is never touched.
 */
public final class CallAnswer {
    private CallAnswer() {}

    private static final String TAG = "CallAnswer";
    private static final int NOTIFY_ID = 0xCA77;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final RingTracker TRACKER = new RingTracker();
    private static final AtomicBoolean RUNNING = new AtomicBoolean();
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "call-answer");
        t.setDaemon(true);
        return t;
    });

    /** From the phone-state receiver when the state is RINGING; {@code number} may be null on the first broadcast. Main thread. */
    public static void onRinging(Context context, String number) {
        try {
            Context app = context.getApplicationContext();
            AnswerConfig cfg = AnswerPrefs.config(app);
            if (!cfg.enabled) return;
            long nowMs = System.currentTimeMillis();
            int gen = TRACKER.onRinging(number, nowMs);
            if (gen < 0) return;
            OwnerPresence.onRingStart(app, nowMs);
            Log.i(TAG, "CALLANSWER ringing, will decide in " + cfg.delaySec + "s");
            MAIN.postDelayed(() -> WORKER.execute(() -> fire(app, gen)), cfg.delaySec * 1000L);
        } catch (RuntimeException e) {
            Log.w(TAG, "onRinging: " + e.getClass().getSimpleName());
        }
    }

    /** From the phone-state receiver for OFFHOOK and IDLE. Main thread. */
    public static void onPhoneState(String state) {
        if (TelephonyManager.EXTRA_STATE_OFFHOOK.equals(state) || TelephonyManager.EXTRA_STATE_IDLE.equals(state)) {
            OwnerPresence.onRingEnd();
            if (!RUNNING.get()) TRACKER.onNotRinging();
        }
    }

    private static void fire(Context app, int gen) {
        try {
            final String[] number = new String[1];
            final boolean[] valid = new boolean[1];
            java.util.concurrent.CountDownLatch l = new java.util.concurrent.CountDownLatch(1);
            MAIN.post(() -> {
                valid[0] = TRACKER.valid(gen);
                number[0] = TRACKER.number();
                l.countDown();
            });
            l.await(2, java.util.concurrent.TimeUnit.SECONDS);
            String num = number[0] == null ? "" : number[0];
            AnswerConfig cfg = AnswerPrefs.config(app);
            AnswerPolicy.Input in = new AnswerPolicy.Input();
            in.config = cfg;
            int cs = AnswerPhone.callState(app);
            in.stillRinging = valid[0] && (cs == TelephonyManager.CALL_STATE_RINGING || cs < 0);
            // Only the owner's own "decline calls" window counts: Jarvis's earlier text-route decline of this number must not block it (owner's phone, 2026-12-01).
            in.autoDeclineOn = AnswerPhone.autoDeclineOn(app);
            in.focusOn = AnswerPhone.focusOn(app);
            in.onAnotherCall = AnswerPhone.onAnotherCall(app);
            in.inActiveUse = AnswerPhone.inActiveUse(app);
            String[] contact = AnswerPhone.contact(app, num);
            in.isContact = contact != null;
            in.isFavourite = contact != null && "1".equals(contact[1]);
            AnswerPolicy.Decision d = AnswerPolicy.decide(in);
            if (!d.answer) {
                Log.i(TAG, "CALLANSWER skip: " + d.reason);
                if (d.reason != AnswerPolicy.Reason.OFF && d.reason != AnswerPolicy.Reason.NOT_RINGING) {
                    AnswerPrefs.saveSkip(app, System.currentTimeMillis(), num, AnswerPolicy.explain(d.reason, Jarvis.tamil(app)));
                }
                return;
            }
            if (!RUNNING.compareAndSet(false, true)) return;
            try {
                String contactName = contact == null ? "" : contact[0];
                AnswerRoute.Decision route = routeFor(app, cfg, in.isContact);
                Log.i(TAG, "CALLANSWER " + route.diag());
                if (route.route == AnswerRoute.Route.TEXT && (!CallGuard.canText(num) || CallGuard.textedRecently(app, num))) {
                    // The SMS can't go (hidden number, short code, or already texted in the last 6 h): never decline silently.
                    if (route.why == AnswerRoute.Why.OWNER_NEAR || route.why == AnswerRoute.Why.OWNER_SILENCED) {
                        Log.i(TAG, "CALLANSWER text route blocked (" + (CallGuard.canText(num) ? "alreadyTexted" : "notTextable") + "), answering by voice instead");
                        answer(app, num, contactName, AnswerRoute.Decision.voiceInstead(route));
                    } else {
                        Log.i(TAG, "CALLANSWER text route blocked, " + route.why.key + ": leaving the call to ring");
                        AnswerPrefs.saveSkip(app, System.currentTimeMillis(), num, Jarvis.tamil(app)
                                ? "SMS அனுப்ப முடியவில்லை (" + route.why.key + "), அழைப்பை ஒலிக்க விட்டேன்"
                                : "couldn't text them (" + route.why.key + "), so I left the call ringing");
                    }
                } else if (route.route == AnswerRoute.Route.TEXT) {
                    textRoute(app, num, contactName, route);
                } else {
                    answer(app, num, contactName, route);
                }
            } finally {
                RUNNING.set(false);
                MAIN.post(TRACKER::onNotRinging);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            Log.e(TAG, "CALLANSWER fire failed", e);
        }
    }

    /** "Answer now" from the call screen: the owner chose it, so only the voice route is used. Background thread inside. */
    public static void answerNow(Context context, String number, String contactName) {
        Context app = context.getApplicationContext();
        WORKER.execute(() -> {
            if (!RUNNING.compareAndSet(false, true)) return;
            try {
                AnswerConfig cfg = AnswerPrefs.config(app);
                AnswerRoute.Input in = new AnswerRoute.Input();
                in.mode = AnswerMode.SMART;
                AnswerRoute.Decision d = AnswerRoute.decide(in);
                answer(app, number == null ? "" : number, contactName == null ? "" : contactName, d);
            } catch (RuntimeException e) {
                Log.e(TAG, "CALLANSWER answerNow failed", e);
            } finally {
                RUNNING.set(false);
                MAIN.post(TRACKER::onNotRinging);
                try {
                    com.example.voiceassistant.features.dialer.CallHub.get().setJarvisAnswering(false);
                } catch (RuntimeException ignored) {
                    // the screen just stops saying so
                }
            }
        });
    }

    /** Picks voice or text just before answering (see {@link AnswerRoute}). Samples the mic only when everything else says voice. */
    static AnswerRoute.Decision routeFor(Context app, AnswerConfig cfg, boolean savedContact) {
        AnswerRoute.Input in = new AnswerRoute.Input();
        in.mode = cfg.mode;
        in.voiceHeld = cfg.voiceHeldFor(savedContact);
        in.ringerMode = AnswerPhone.ringerMode(app);
        in.dnd = AnswerPhone.dnd(app);
        in.ownerSilenced = OwnerPresence.silencedByOwner();
        in.ownerNear = AnswerRoute.ownerNear(OwnerPresence.screenOnAtRing(), OwnerPresence.sinceUseMs());
        in.headset = AnswerPhone.headset(app);
        in.defaultDialer = com.example.voiceassistant.features.dialer.DialerRole.held(app) && com.example.voiceassistant.features.dialer.CallHub.get().serviceBound();
        if (AnswerRoute.worthSamplingNoise(in)) in.noiseDb = NoiseProbe.measure(app);
        return AnswerRoute.decide(in);
    }

    /** The text route: decline the call and text the caller (once per number, never to hidden numbers or short codes). */
    private static void textRoute(Context app, String number, String contactName, AnswerRoute.Decision route) {
        boolean ta = Jarvis.tamil(app);
        String owner = callerSafeName(app, contactName);
        long at = System.currentTimeMillis();
        AnswerDiag d = new AnswerDiag();
        d.note("route", "text");
        d.note("reason", route.why.key);
        if (!Double.isNaN(route.noiseDb)) d.note("noise", Math.round(route.noiseDb) + "dB");
        String sms;
        if (!CallGuard.canText(number)) {
            // Nobody to text (hidden number, short code, landline): leave the call to ring, do not hang up on someone we cannot answer.
            sms = "notTextable";
            d.note("declined", "false");
        } else {
            sms = CallGuard.declineAndText(app, number, contactName, AnswerText.textBack(owner, ta), true);
            d.note("declined", "declineFailed".equals(sms) ? "false" : "true");
        }
        d.note("sms", "sent".equals(sms) ? "ok" : "fail".equals(sms) || "failed".equals(sms) ? "fail" : sms);
        String who = who(contactName, number, ta);
        Log.i(TAG, "CALLANSWER diag " + d.line());
        boolean declined = !"notTextable".equals(sms) && !"declineFailed".equals(sms);
        if (!declined) {
            AnswerPrefs.saveLast(app, at, who, "", "", d.line(), false);
            return;
        }
        String note = AnswerText.textNote(route.why.key, "sent".equals(sms), ta);
        try {
            AnswerNotes.save(app, at, 0, contactName, number, note);
        } catch (RuntimeException e) {
            Log.w(TAG, "call note not saved: " + e.getClass().getSimpleName());
        }
        try {
            MsgRecord rec = new MsgRecord("callanswer-" + at, Source.OTHER, "", who, ta ? "அழைப்பு" : "Call", note, at, "callanswer-" + at, 0);
            MsgStore.get(app).append(Collections.singletonList(rec), true);
        } catch (RuntimeException e) {
            Log.w(TAG, "companion record not saved: " + e.getClass().getSimpleName());
        }
        AnswerPrefs.saveLast(app, at, who, "", note, d.line(), false);
        boolean locked = AnswerPhone.locked(app);
        Jarvis.notify(app, NOTIFY_ID, locked ? (ta ? "Jarvis ஒரு அழைப்பை நிராகரித்தது" : "Jarvis declined a call") : (ta ? "Jarvis " + who + " அழைப்பை நிராகரித்தது" : "Jarvis declined " + who),
                locked ? (ta ? "திறந்த பிறகு \"கடைசி அழைப்பு எப்படி இருந்தது\" என்று கேளுங்கள்." : "Unlock your phone and ask \"how did the last answered call go\".") : note);
    }

    private static void answer(Context app, String number, String contactName, AnswerRoute.Decision route) {
        boolean ta = Jarvis.tamil(app);
        String owner = callerSafeName(app, contactName);
        long at = System.currentTimeMillis();
        AnswerFlow.Options o = new AnswerFlow.Options();
        o.privateMode = true; // the caller never hears the owner or the room
        o.requireSpeaker = route.requireSpeaker;
        o.mutedCaptureKnownGood = AnswerPrefs.mutedCaptureWorks(app);
        o.notes.put("route", "voice");
        o.notes.put("reason", route.why.key);
        if (!Double.isNaN(route.noiseDb)) o.notes.put("noise", Math.round(route.noiseDb) + "dB");
        AnswerFlow.Result r = AnswerFlow.run(new AndroidAnswerEnv(app, ta), owner, ta, o);
        if (!r.answered) {
            AnswerPrefs.saveLast(app, at, who(contactName, number, ta), "", "", r.diag.line(), false);
            return;
        }
        if (r.heardWhileMuted) AnswerPrefs.setMutedCaptureWorks(app);
        String sms = "";
        if (r.smsFallback) {
            sms = CallGuard.textOnce(app, number, contactName, AnswerText.textBack(owner, ta));
            r.diag.note("sms", "sent".equals(sms) ? "ok" : sms.equals("failed") ? "fail" : sms);
            if (r.diag.noteValue("speaker").equals("unconfirmed")) r.diag.note("route", "text");
        }
        afterwards(app, number, contactName, at, r, ta, sms);
    }

    /** Saves the call note, the companion record, the last-call details and posts the notification. */
    private static void afterwards(Context app, String number, String contactName, long at, AnswerFlow.Result r, boolean ta, String sms) {
        String who = who(contactName, number, ta);
        String note = AnswerText.noteText(r.said, r.heardSound, r.hungUp, ta) + (r.smsFallback ? AnswerText.smsAsked(sms, ta) : "");
        long seconds = r.diag.elapsedSec();
        try {
            AnswerNotes.save(app, at, seconds, contactName, number, note);
        } catch (RuntimeException e) {
            Log.w(TAG, "call note not saved: " + e.getClass().getSimpleName());
        }
        try {
            MsgRecord rec = new MsgRecord("callanswer-" + at, Source.OTHER, "", who, ta ? "அழைப்பு" : "Call", note, at, "callanswer-" + at, 0);
            MsgStore.get(app).append(Collections.singletonList(rec), true);
        } catch (RuntimeException e) {
            Log.w(TAG, "companion record not saved: " + e.getClass().getSimpleName());
        }
        AnswerPrefs.saveLast(app, at, who, r.said, note, r.diag.line(), r.heardSound);
        String[] n = AnswerText.notification(who, r.said, AnswerPhone.locked(app), ta);
        Jarvis.notify(app, NOTIFY_ID, n[0], n[1]);
    }

    /** The owner's name for a saved contact only; "" for anyone else, so the caller hears "the person you called" (S4 / D2). */
    static String callerSafeName(Context app, String contactName) {
        boolean saved = contactName != null && !contactName.trim().isEmpty();
        return AnswerText.nameForCaller(saved ? Jarvis.ownerName(app) : "", saved);
    }

    /** "Ravi", else the number, else "an unknown number". */
    static String who(String contactName, String number, boolean ta) {
        if (contactName != null && !contactName.trim().isEmpty()) return contactName.trim();
        String d = number == null ? "" : number.trim();
        if (!d.isEmpty()) return d;
        return ta ? "தெரியாத எண்" : "an unknown number";
    }
}
