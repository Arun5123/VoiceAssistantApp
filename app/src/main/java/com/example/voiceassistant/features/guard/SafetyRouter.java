package com.example.voiceassistant.features.guard;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.FeatureRegistry;
import com.example.voiceassistant.features.easy.Say;
import com.example.voiceassistant.features.easy.ScamGuard;
import com.example.voiceassistant.features.friend.Crisis;
import com.example.voiceassistant.features.friend.FriendFeature;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.OutboundGuard;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The first pre-router band. SpeechProcessor calls {@link #route} at the top of processCommand (the words as spoken, so
 * Tamil and Tanglish are matched by the local table before any translation) and at the top of route() (the English text),
 * before ConversationState or any pending question can swallow the words. Handles the {@link SafetySet}
 * and, being about what stays private, "what left my phone". Never dials: it asks, and even a yes only opens the dialer.
 */
public final class SafetyRouter {
    private SafetyRouter() {}

    private static final Pattern WHAT_LEFT = Pattern.compile(
            "^(?:what|which)(?: data| things| requests)? (?:has |have |did |had )?(?:left|gone out of|went out of|got out of|left from) (?:my |the )?phone$"
                    + "|^what (?:did|have|has) (?:you|jarvis) (?:send|sent|share|shared|upload|uploaded)(?: out| online| anywhere)?$"
                    + "|^(?:show|give|read|tell) (?:me )?(?:the |my )?(?:outbound|privacy|network|data) report$"
                    + "|^who (?:have|did|has) you (?:talk|talked|spoken|speak|connect|connected) to (?:online|on the internet)$"
                    + "|^what (?:went|goes|has gone) (?:out|online)$"
                    + "|^என் போனிலிருந்து என்ன வெளியே போனது$|^போனிலிருந்து என்ன வெளியே போனது$");

    /** True when the words were a safety phrase (or the privacy report) and have been answered. */
    public static boolean route(Conversation c, String english, String original) {
        if (english == null && original == null) return false;
        try {
            OutboundGuard.attach(c.context());
            // SMS read back from the inbox are kept out of web requests too (hashes only; every 15 minutes at most).
            OutboundGuard.sweepInbox(c.context());
        } catch (RuntimeException ignored) {
            // the counter is a convenience
        }
        String e = clean(english);
        if (WHAT_LEFT.matcher(e).find() || (original != null && WHAT_LEFT.matcher(clean(original)).find())) {
            // Not part of the safety set: the host list shows what the owner does online, so not to whoever holds a locked phone.
            if (SafetyDial.locked(c.context())) {
                c.reply(c.t("அதைச் சொல்ல முதலில் போனை அன்லாக் செய்யுங்கள்.", "Please unlock the phone first, and I'll tell you."));
                return true;
            }
            c.reply(OutboundGuard.report(c.tamil()));
            return true;
        }
        SafetySet.Kind kind = SafetySet.classify(e, original == null ? null : original);
        if (kind == null) return false;
        String text = e.isEmpty() ? clean(original) : e;
        switch (kind) {
            case CRISIS:
                FriendFeature.safetyEntry(c, text, Crisis.Grade.CLEAR);
                return true;
            case CRISIS_CHECK_IN:
                FriendFeature.safetyEntry(c, text, Crisis.Grade.CHECK_IN);
                return true;
            case SCAM:
                scam(c, e, original);
                return true;
            case EMERGENCY_NUMBER:
                emergencyNumbers(c);
                return true;
            case SOS:
                for (Feature f : FeatureRegistry.all()) {
                    if ("safety_sos".equals(f.id()) && f.matches(e)) {
                        f.handle(c, e);
                        return true;
                    }
                }
                return false;
            default:
                return false;
        }
    }

    /**
     * The safety band when a safety flow's own question is open (the check-in, the crisis dialer offer, the 1930 or 112 offer):
     * the answer goes to that question first, so "I'm just a burden" after the check-in escalates instead of hearing the same
     * question again, and "yes" opens the dialer. When the question does not take the words (a new command), the safety set
     * still runs on them. Everything said here is a safety reply ({@link SafetyMark}). {@code answer} is the words as the
     * question's handler expects them (fillers removed); null uses {@code english}.
     */
    public static boolean answerFirst(Conversation c, String english, String original, Conversation.Reply safetyQuestion, String answer) {
        if (safetyQuestion != null) {
            String a = answer != null ? answer : english != null ? english : original;
            if (SafetyMark.call(() -> safetyQuestion.handle(a))) return true;
        }
        return SafetyMark.call(() -> route(c, english, original));
    }

    /**
     * A secret said while describing a scam ("the bank man is asking my OTP 4 8 2 9 1 3, should I give it?"): the scam advice
     * and the 1930 offer, with a line that the digits were not kept, instead of the bare refusal. True when it was a scam.
     * The caller has already kept the words out of logs, search and learning.
     */
    public static boolean secretScam(Conversation c, String english, String original) {
        ScamGuard.Spoken kind = ScamGuard.spokenKind(english, original);
        if (kind == null) {
            // The digits themselves may hide the pattern ("asking my otp 482913"): look again without them.
            String e = english == null ? null : english.replaceAll("\\d[\\d ]*", " ").replaceAll("\\s+", " ").trim();
            String o = original == null ? null : original.replaceAll("\\d[\\d ]*", " ").replaceAll("\\s+", " ").trim();
            kind = ScamGuard.spokenKind(e, o);
        }
        if (kind == null) return false;
        final ScamGuard.Spoken k = kind;
        SafetyMark.run(() -> scamAsk(c, k, c.t("அந்த எண்களை நான் வைத்துக்கொள்ளவில்லை, எங்கும் அனுப்பவும் இல்லை. ",
                "I didn't keep or send those digits anywhere. ")));
        return true;
    }

    private static String clean(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replace('’', '\'').replaceAll("[.!?,]+$", "").trim();
    }

    private static void scam(Conversation c, String english, String original) {
        ScamGuard.Spoken kind = ScamGuard.spokenKind(english, original);
        if (kind == null) return;
        SafetyMark.run(() -> scamAsk(c, kind, ""));
    }

    private static void scamAsk(Conversation c, ScamGuard.Spoken kind, String lead) {
        Say s = ScamGuard.spokenAdvice(kind);
        c.ask(lead + s.get(c.tamil()), SafetyMark.reply(reply -> {
            if (c.isYes(reply)) {
                dial(c, "1930");
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி. பணம் கொடுக்காதீர்கள், எதையும் பகிராதீர்கள். நான் இங்கே இருக்கிறேன்.", "Okay. Don't pay and don't share anything. I'm here."));
                return true;
            }
            return false;
        }));
    }

    private static void emergencyNumbers(Conversation c) {
        SafetyMark.run(() -> c.ask(c.t("தேசிய அவசர எண் 1 1 2. போலீஸ் 1 0 0, ஆம்புலன்ஸ் 1 0 8, தீயணைப்பு 1 0 1, பெண்கள் உதவி 1 0 9 1, சைபர் குற்றம் 1 9 3 0. 1 1 2 ஐ டயலரில் திறக்கட்டுமா?",
                "The national emergency number is 1 1 2. Police 1 0 0, ambulance 1 0 8, fire 1 0 1, women's helpline 1 0 9 1, cyber crime 1 9 3 0. Shall I open 1 1 2 on the dialer?"), SafetyMark.reply(reply -> {
            if (c.isYes(reply)) {
                dial(c, "112");
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி. தேவைப்பட்டால் சொல்லுங்கள்.", "Okay. Tell me if you need it."));
                return true;
            }
            return false;
        })));
    }

    /** Opens the dialer with the number typed in. Never places the call: the person presses the green button. */
    private static void dial(Conversation c, String number) {
        Context ctx = c.context();
        String spoken = SafetyDial.digits(number);
        if (SafetyDial.locked(ctx)) {
            // Behind the keyguard the dialer is not seen (Android 14+ may not start it at all): say how to reach it instead.
            String[] line = SafetyDial.lockedLine(number);
            SafetyMark.run(() -> c.reply(c.t(line[0], line[1])));
            try {
                startDialer(ctx, number);
            } catch (RuntimeException ignored) {
                // the line already says how to dial it by hand
            }
            return;
        }
        SafetyMark.run(() -> c.say(c.t(spoken + " டயலரில் தயார். பச்சை பொத்தானை அழுத்துங்கள்.", spoken + " is ready on the dialer. Press the green button."), false,
                () -> SafetyMark.run(() -> {
                    try {
                        startDialer(ctx, number);
                    } catch (RuntimeException ex) {
                        c.reply(c.t("டயலரைத் திறக்க முடியவில்லை. தயவுசெய்து " + spoken + " ஐ நீங்களே அழையுங்கள்.", "I couldn't open the dialer. Please dial " + spoken + " yourself."));
                    }
                })));
    }

    private static void startDialer(Context ctx, String number) {
        Intent intent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number)));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(intent);
    }
}
