package com.example.voiceassistant.features.lockscreen;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.utils.Conversation;

/**
 * The one check the command router makes before running a command, so Jarvis can be used on the
 * lock screen safely. While the phone is locked:
 * <ul>
 *   <li>safe commands (time, weather, maths, alarms, ...) run as normal;</li>
 *   <li>"any messages?" is answered with only how many and who from;</li>
 *   <li>everything private or that acts (sending, calling, apps, money, notes, settings) gets the reason from
 *       {@link LockPolicy#TABLE} ("I won't talk about your money ... on a locked phone. Unlock and I'll carry on, or ask me the time,
 *       the weather or a timer."), the unlock prompt, and runs after the unlock ("Unlocked, doing it now."; anything that acts
 *       asks again for a fresh yes).</li>
 * </ul>
 * A recognised voice (voice-ID) never unlocks anything here (user decision 8).
 *
 * <p>Call from the router (main thread), with the cleaned English command:
 * <pre>
 * if (!LockGate.allow(this, c, () -> route(original))) return;
 * </pre>
 */
public final class LockGate {
    private LockGate() {}

    private static final String TAG = "LockGate";

    /** Whether the lock screen is showing (with or without a PIN). Screen off without a lock doesn't count. */
    public static boolean isLocked(Context context) {
        KeyguardManager km = context == null ? null : context.getSystemService(KeyguardManager.class);
        return km != null && km.isKeyguardLocked();
    }

    private static volatile boolean lastLocked;

    /**
     * Batch 12 (decision 5): an open question does not survive the screen lock. Called by the router with every utterance (and by
     * the service on SCREEN_OFF / keyguard shown, NEEDS-conversation): when the phone has been locked since the last call, the
     * claim is cleared and any yes-permit for a send or call is revoked.
     */
    public static void clearClaimsOnLock(Context context) {
        boolean locked;
        try {
            locked = isLocked(context);
        } catch (RuntimeException e) {
            return;
        }
        noteLocked(locked);
    }

    /** The lock state seen now (pure; for the service's screen receiver and tests). */
    public static void noteLocked(boolean locked) {
        if (locked && !lastLocked) {
            com.example.voiceassistant.utils.ConversationState.get().clear(com.example.voiceassistant.utils.ConversationState.Reason.LOCK);
            com.example.voiceassistant.features.understand.Understand.forgetFollowUp();
        }
        lastLocked = locked;
    }

    /** As {@link #allow(Conversation, String, Activity, Runnable)} without a visible activity. */
    public static boolean allow(Conversation c, String command, Runnable continuation) {
        return allow(c, command, null, continuation);
    }

    /**
     * @param command      the routed command (English, lower-case, cleaned)
     * @param activity     a visible activity to show the unlock prompt from, or null to use Jarvis's own
     * @param continuation runs the command again once the phone is unlocked
     * @return true to run the command now; false when the gate answered or is waiting for the unlock
     */
    public static boolean allow(Conversation c, String command, Activity activity, Runnable continuation) {
        Context ctx = c == null ? null : c.context();
        try {
            if (ctx == null || !isLocked(ctx)) return true;
            // Batch 12 (decision 11): the protected safety set (crisis, scam, emergency numbers, SOS) never gets "please unlock".
            if (com.example.voiceassistant.features.guard.SafetySet.isProtected(command, null)) return true;
            // Batch 12 (decision 21): one table decides, and the refusal says why. Voice-ID is not consulted (user decision 8).
            LockPolicy.Decision decision = LockPolicy.decide(command, LockSettings.readMessagesOnLock(ctx));
            lastDecision = decision;
            switch (decision.verdict) {
                case SAFE:
                    return true;
                case MESSAGE_COUNT:
                    answerMessages(c, ctx, command);
                    return false;
                default:
                    askToUnlock(c, ctx, activity, decision, continuation);
                    return false;
            }
        } catch (RuntimeException e) {
            // Never block the assistant because of the gate itself.
            Log.e(TAG, "Lock check failed", e);
            return true;
        }
    }

    private static void answerMessages(Conversation c, Context ctx, String command) {
        if (!NotificationReaderService.isEnabled(ctx)) {
            c.reply(c.t("அறிவிப்பு அணுகல் இல்லாததால் செய்திகளைப் பார்க்க முடியவில்லை. அன்லாக் செய்து அமைப்புகளில் அதை இயக்குங்கள்.",
                    "I can't see your messages without notification access. Unlock and turn it on in the app's Settings."));
            return;
        }
        c.reply(LockedMessages.answer(command, LockedMessages.fromItems(Jarvis.unreadNotifications(ctx)), c.tamil()));
    }

    private static volatile LockPolicy.Decision lastDecision;

    /** The last lock decision while locked (for the debug state report, NEEDS-voice V5); null before the first locked command. */
    public static String describeLast() {
        LockPolicy.Decision d = lastDecision;
        return d == null ? "lock-policy none" : d.describe();
    }

    private static void askToUnlock(Conversation c, Context ctx, Activity activity, LockPolicy.Decision decision, Runnable continuation) {
        c.progress(decision.unlockLine(c.tamil()), null);
        UnlockWaiter.start(ctx, activity, new UnlockWaiter.Outcome() {
            @Override
            public void unlocked() {
                if (continuation == null) return;
                // Read-only: "Unlocked, doing it now." Anything that acts runs as UNLOCK_RESUMED and asks for a fresh yes (decision 6).
                c.progress(decision.resumeLine(c.tamil()), continuation);
            }

            @Override
            public void gaveUp(boolean cancelled) {
                c.reply(cancelled
                        ? c.t("சரி, விட்டுவிடுகிறேன். அன்லாக் செய்த பிறகு மீண்டும் கேளுங்கள்.", "Okay, I'll leave it. Ask me again once you've unlocked.")
                        : c.t("போன் இன்னும் லாக் ஆக உள்ளது. அன்லாக் செய்த பிறகு மீண்டும் கேளுங்கள்.",
                        "Your phone is still locked. Ask me again once it's unlocked."));
            }
        });
    }
}
