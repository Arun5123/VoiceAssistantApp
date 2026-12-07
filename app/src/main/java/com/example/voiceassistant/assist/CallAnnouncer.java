package com.example.voiceassistant.assist;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.telecom.TelecomManager;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.regex.Pattern;

/**
 * "Ravi is calling. Shall I answer?" while the phone rings: answer, reject, or reject and text
 * "I'll call you back" (after a yes). Needs the assistant running and the answer-calls permission.
 */
public final class CallAnnouncer {
    private CallAnnouncer() {}

    private static final String TAG = "CallAnnouncer";
    private static final Pattern ANSWER = TextMatcher.keywords("answer", "pick up", "pickup", "attend", "accept",
            "take it", "connect", "எடு", "அட்டெண்ட்", "பேசு");
    private static final Pattern REJECT = TextMatcher.keywords("reject", "decline", "cut", "ignore", "don't answer",
            "busy", "later", "call back", "கட் பண்ணு", "வேண்டாம்", "பிறகு");
    /** "Don't answer", "no, don't pick up", "எடுக்க வேண்டாம்": a refusal, even though it names answering. */
    private static final Pattern NEGATED = Pattern.compile(
            "(?i)\\b(?:don'?t|do not|never|no)\\s+(?:answer|pick|attend|accept|take|connect)|எடுக்காத|எடுக்க வேண்டாம்|வேண்டாம்");
    /** Things people ask Jarvis that are not about the ringing call. */
    private static final Pattern OTHER_REQUEST = TextMatcher.keywords("alarm", "timer", "reminder", "remind me", "weather", "calendar",
            "volume", "flashlight", "torch", "wifi", "bluetooth", "brightness", "what time", "what's the time", "news", "அலாரம்", "டைமர்");
    private static final Pattern ABOUT_THE_CALL = TextMatcher.keywords("call", "phone", "him", "her", "them", "it", "this", "that", "caller", "கால்", "அழைப்பு");
    private static final Pattern TEXT_BACK = TextMatcher.keywords("message", "text", "sms", "busy", "call back",
            "later", "மெசேஜ்", "பிறகு");
    /** Created on first use, so the reply logic can be unit-tested without Android. */
    private static final com.example.voiceassistant.features.MainThread MAIN = com.example.voiceassistant.features.MainThread.get();

    /** One announcement per ring; the broadcast comes twice (with and without the number). */
    private static boolean ringing;
    private static String number;
    private static final Runnable ANNOUNCE = CallAnnouncer::announce;
    private static Context appContext;

    public static void onRinging(Context context, String incoming) {
        if (!ConfigManager.isAnnounceCalls(context)) return;
        appContext = context.getApplicationContext();
        if (incoming != null && !incoming.isEmpty()) number = incoming;
        if (ringing) return;
        ringing = true;
        // Batch 12 (decision 5): a call starting ends whatever Jarvis was asking, and revokes any yes not yet acted on.
        com.example.voiceassistant.utils.ConversationState.get().clear(com.example.voiceassistant.utils.ConversationState.Reason.CALL);
        // Wait a moment for the broadcast that carries the number.
        MAIN.postDelayed(ANNOUNCE, 800);
    }

    /** Answered, rejected or missed: stop asking. */
    public static void onCallEnded() {
        MAIN.removeCallbacks(ANNOUNCE);
        if (ringing) VoiceAssistantService.endCallQuestion();
        ringing = false;
        number = null;
    }

    private static void announce() {
        if (!ringing || appContext == null) return;
        Context ctx = appContext;
        String incoming = number;
        // The contact lookup reads the contacts database: off the main thread, then ask.
        new Thread(() -> {
            String who = incoming == null ? null : CallAssistant.contactName(ctx, incoming);
            MAIN.post(() -> {
                if (!ringing) return; // stopped ringing meanwhile
                // Declined by "decline calls till 5": not announced.
                if ((number != null && com.example.voiceassistant.features.callguard.CallGuard.declinedRecently(number))
                        || (incoming != null && com.example.voiceassistant.features.callguard.CallGuard.declinedRecently(incoming))) return;
                String callNumber = number != null ? number : incoming;
                String name = who != null ? who : callNumber != null && !callNumber.equals(incoming)
                        ? CallAssistant.contactName(ctx, callNumber) : null;
                String caller = name != null ? name : callNumber != null ? spokenNumber(callNumber) : null;
                boolean started = VoiceAssistantService.converse(c -> ask(c, caller, name, callNumber));
                Log.i(TAG, "Announced call: " + started);
            });
        }, "call-announce").start();
    }

    /** What the user wants done with the ringing call. */
    enum Choice { ANSWER, REJECT, OTHER }

    /**
     * "Answer it" / "yes" answers; "reject", "I'm busy", "no", and "don't answer" (which names
     * answering) reject. Refusals are checked first, so "no, don't pick up" never connects the call.
     */
    static Choice choice(String reply, boolean yes, boolean no) {
        // BUG-34: "cancel my 6 am alarm" said while a call question was open was taken as "no" and rejected the call.
        // A request about something else is a new command (the question passes it on), never an answer.
        if (TextMatcher.contains(reply, OTHER_REQUEST)) return Choice.OTHER;
        if (TextMatcher.wordCount(reply) > 5 && !TextMatcher.contains(reply, ABOUT_THE_CALL)) return Choice.OTHER;
        if (TextMatcher.contains(reply, NEGATED) || TextMatcher.contains(reply, REJECT)) return Choice.REJECT;
        if (TextMatcher.contains(reply, ANSWER)) return Choice.ANSWER;
        // A bare yes / no is a short reply: a longer sentence that merely contains "cancel" or "stop" is not one.
        boolean shortReply = TextMatcher.wordCount(reply) <= 4;
        if (no && shortReply) return Choice.REJECT;
        if (yes && shortReply) return Choice.ANSWER;
        return Choice.OTHER;
    }

    private static void ask(Conversation c, String caller, String contactName, String callNumber) {
        String intro = contactName == null && callNumber != null
                ? com.example.voiceassistant.features.callguard.CallGuard.unknownCallerIntro(c.context(), callNumber, c.tamil())
                : caller == null ? c.t("ஒரு அழைப்பு வருகிறது.", "Someone is calling.")
                : c.t(caller + " அழைக்கிறார்.", caller + " is calling.");
        c.ask(intro + c.t(" எடுக்கட்டுமா, கட் பண்ணட்டுமா?", " Shall I answer or reject?"), reply -> {
            if (!ringing) return true; // the call already ended
            Choice choice = choice(reply, c.isYes(reply), c.isNo(reply));
            if (choice == Choice.ANSWER) {
                // Speak before connecting, so the caller doesn't hear it.
                c.say(c.t("இணைக்கிறேன்.", "Connecting."), false, () -> {
                    if (!answer(c.context())) {
                        c.say(c.t("அழைப்பை எடுக்க முடியவில்லை, நீங்களே எடுங்கள்.", "I couldn't answer it. Please swipe to answer."),
                                false, null);
                    }
                });
            } else if (choice == Choice.REJECT) {
                boolean textBack = callNumber != null && TextMatcher.contains(reply, TEXT_BACK);
                // The user is deciding about a text: the call assistant mustn't send its own as well.
                if (textBack) CallAssistant.markHandled(c.context());
                boolean rejected = reject(c.context());
                if (!rejected) {
                    c.say(c.t("அழைப்பைக் கட் செய்ய முடியவில்லை.", "I couldn't reject it."), false, null);
                } else if (textBack) {
                    offerTextBack(c, contactName != null ? contactName : caller, callNumber);
                } else {
                    c.say(c.t("அழைப்பைக் கட் செய்தேன்.", "Rejected."), false, null);
                }
            } else {
                return false;
            }
            return true;
        }, com.example.voiceassistant.utils.ConversationState.Spec.choice("call.announce", 30_000L).leaves(w -> false));
    }

    /** Rejected with "I'm busy": offers the text, and sends it only after a yes. */
    private static void offerTextBack(Conversation c, String who, String callNumber) {
        String text = c.t("இப்போது பேச முடியவில்லை, பிறகு அழைக்கிறேன்.", "Sorry, I can't talk right now. I'll call you back.");
        c.ask(c.t("அழைப்பைக் கட் செய்தேன். " + who + " அவர்களுக்கு '" + text + "' என்று மெசேஜ் அனுப்பட்டுமா?",
                "Rejected. Shall I text " + who + ": " + text + "?"), reply -> {
            if (c.isYes(reply)) {
                // Decision 6: the text goes only on a fresh, live yes to this question.
                com.example.voiceassistant.utils.ConversationState.Permit permit =
                        com.example.voiceassistant.utils.ConversationState.get().permit(TEXT_BACK_OWNER);
                if (permit == null || !permit.use()) {
                    c.say(com.example.voiceassistant.utils.ConversationState.noPermitLine().in(c.tamil()), false, null);
                    return true;
                }
                boolean sent = sender.send(c.context(), callNumber, text);
                c.say(sent ? c.t("அனுப்பினேன்.", "Sent.") : c.t("மன்னிக்கவும், மெசேஜ் அனுப்ப முடியவில்லை.", "Sorry, I couldn't send the text."), false, null);
            } else if (c.isNo(reply)) {
                c.say(c.t("சரி, அனுப்பவில்லை.", "Okay, I won't text them."), false, null);
            } else {
                return false;
            }
            return true;
        }, com.example.voiceassistant.utils.ConversationState.Spec.confirm(TEXT_BACK_OWNER).onStop("சரி, அனுப்பவில்லை.", "Okay, I won't text them."));
    }

    static final String TEXT_BACK_OWNER = "call.textback";

    /** The SMS seam (tests count sends instead of sending). */
    interface TextSender {
        boolean send(Context context, String number, String text);
    }

    static TextSender sender = CallAssistant::sendText;

    /** Tests: the text-back offer after a rejected call. */
    static void offerTextBackForTests(Conversation c, String who, String callNumber) {
        offerTextBack(c, who, callNumber);
    }

    @SuppressWarnings("deprecation") // acceptRingingCall is the way for a non-dialer app
    private static boolean answer(Context context) {
        TelecomManager tm = context.getSystemService(TelecomManager.class);
        if (tm == null || !hasPermission(context)) return false;
        try {
            tm.acceptRingingCall();
            return true;
        } catch (SecurityException e) {
            Log.w(TAG, "Couldn't answer: " + e.getMessage());
            return false;
        }
    }

    private static boolean reject(Context context) {
        TelecomManager tm = context.getSystemService(TelecomManager.class);
        if (tm == null || !hasPermission(context) || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false;
        try {
            return tm.endCall();
        } catch (SecurityException e) {
            Log.w(TAG, "Couldn't reject: " + e.getMessage());
            return false;
        }
    }

    private static boolean hasPermission(Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** "+919876543210" read as digits, not as a nine-billion number. */
    static String spokenNumber(String number) {
        String digits = number.replaceAll("[^0-9]", "");
        if (digits.length() > 10) digits = digits.substring(digits.length() - 10);
        return String.join(" ", digits.split(""));
    }
}
