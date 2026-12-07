package com.example.voiceassistant.features.health;

import android.content.Context;

import com.example.voiceassistant.assist.SmallTalk;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.regex.Pattern;

/**
 * The health nudges as small conversations instead of announcements:
 * <ul>
 *   <li>eye break: "Look at something 20 feet away. Shall I count 20 seconds?", then a spoken
 *       countdown and "20 seconds are over, you can continue with your work";</li>
 *   <li>water: "Have you had some water?", logging a glass on yes, or asking to drink one and
 *       checking back five minutes later on no.</li>
 * </ul>
 */
public final class HealthCoach {
    private HealthCoach() {}

    static final int EYE_SECONDS = 20;
    private static final long WATER_CHECK_BACK_MS = 5 * 60_000L;
    private static final Pattern LATER = TextMatcher.keywords("later", "not now", "busy", "skip", "after some time",
            "பிறகு", "இப்போது இல்லை");
    private static final Pattern DRANK = TextMatcher.keywords("drank", "had water", "had some", "finished", "done", "already",
            "just had", "குடித்தேன்", "குடிச்சேன்");

    // ------------------------------------------------------------------ eye breaks

    /** Reminder time: asks, and counts when the user agrees. False when Jarvis can't talk now. */
    static boolean offerEyeBreak(boolean lastOne) {
        return VoiceAssistantService.converseWhenIdle(c -> {
            String n = name(c);
            c.ask(c.t("கண் ஓய்வு நேரம்" + n + ". 20 அடி தொலைவில் உள்ள ஒன்றைப் பாருங்கள். 20 வினாடிகள் எண்ணட்டுமா?",
                    "Time for an eye break" + n + ". Look at something about 20 feet away. Shall I count 20 seconds for you?"),
                    reply -> {
                        if (c.isYes(reply) || wantsCountdown(reply)) {
                            countdown(c, lastOne);
                        } else if (TextMatcher.contains(reply, LATER) || c.isNo(reply)) {
                            c.say(c.t("சரி. அடுத்த முறை நினைவூட்டுகிறேன். கண்களுக்கும் ஓய்வு தேவை!",
                                    "Okay, I'll remind you next time. Your eyes will thank you for a break!"), false, null);
                        } else {
                            return false;
                        }
                        return true;
                    });
        });
    }

    /** Whole words only: "look at the weather", "restart my phone" and "account balance" are new commands. */
    private static final Pattern COUNT_ME = Pattern.compile(
            "^(?:(?:yes|yeah|sure|ok|okay|please|go ahead|jarvis)\\W*)*(?:count|start|ok|okay|go|do it|sure)\\b(?: (?:it|now|please|for me|the timer|counting))*\\W*$"
                    + "|எண்ணு|ஆரம்பி|சரி");

    /** "Count", "start", "ok go", "சரி எண்ணு": the user wants the 20-second count. */
    static boolean wantsCountdown(String reply) {
        if (reply == null) return false;
        return COUNT_ME.matcher(reply.toLowerCase(java.util.Locale.ROOT).trim()).find();
    }

    /** "Look away now... 10 more seconds... 20 seconds are over, you can continue." */
    public static void countdown(Conversation c, boolean lastOne) {
        c.progress(c.t("சரி, இப்போது தொலைவில் பாருங்கள். 20 வினாடிகள் எண்ணுகிறேன்.",
                "Okay, look far away now. I'm counting 20 seconds."), () -> {
            long half = EYE_SECONDS * 1000L / 2;
            MainThread.get().postDelayed(() -> c.progress(c.t("இன்னும் 10 வினாடிகள்.", "Ten more seconds. Keep looking far."), null), half);
            MainThread.get().postDelayed(() -> c.say(c.t("20 வினாடிகள் முடிந்தது! நன்றாகச் செய்தீர்கள். இப்போது உங்கள் வேலையைத் தொடரலாம்.",
                            "Twenty seconds are over. Well done! Now you can continue with your work.")
                            + (lastOne ? c.t(" இதுவே கடைசி கண் ஓய்வு.", " That was the last eye break for now.")
                            : c.t(" 20 நிமிடத்தில் மீண்டும் நினைவூட்டுகிறேன்.", " I'll remind you again in 20 minutes.")),
                    false, null), EYE_SECONDS * 1000L);
        });
    }

    // ------------------------------------------------------------------ water

    /** Reminder time: "Have you had some water?" False when Jarvis can't talk now. */
    static boolean askAboutWater(Context ctx) {
        int had = HealthStore.waterToday(ctx);
        return VoiceAssistantService.converseWhenIdle(c -> {
            String n = name(c);
            String so_far = had == 0 ? c.t("இன்று இன்னும் தண்ணீர் குறிக்கவில்லை.", "You haven't logged any water today yet.")
                    : c.t("இதுவரை " + HealthText.glasses(had, true) + ".", "So far you've had " + HealthText.glasses(had, false) + " of 8.");
            c.ask(c.t("தண்ணீர் நேரம்" + n + "! " + so_far + " சமீபத்தில் தண்ணீர் குடித்தீர்களா?",
                    "Water time" + n + "! " + so_far + " Have you had a glass of water recently?"), reply -> waterAnswer(c, ctx, reply, false));
        });
    }

    static boolean waterAnswer(Conversation c, Context ctx, String reply, boolean checkingBack) {
        if (c.isYes(reply) || TextMatcher.contains(reply, DRANK)) {
            int total = HealthStore.addWater(ctx, 1);
            c.say(total >= 8
                    ? c.t("அருமை! இன்றைய 8 குவளை இலக்கை எட்டிவிட்டீர்கள்!", "Brilliant! That's " + total + " glasses: you've reached today's goal!")
                    : c.t("சூப்பர்! " + HealthText.glasses(total, true) + " குறித்தேன்.", "Great, I've noted it. That's "
                    + HealthText.glasses(total, false) + " today. " + (8 - total) + " more to go!"), false, null);
            return true;
        }
        if (c.isNo(reply) || TextMatcher.contains(reply, LATER)) {
            if (checkingBack) {
                c.say(c.t("சரி, மறக்காமல் குடியுங்கள்!", "Okay. Please don't forget, a glass of water helps you stay fresh."), false, null);
                return true;
            }
            c.say(c.t("இப்போது ஒரு குவளை குடியுங்கள். 5 நிமிடத்தில் மீண்டும் கேட்கிறேன்.",
                    "Please have a glass now. I'll check back with you in 5 minutes."), false, null);
            MainThread.get().postDelayed(() -> VoiceAssistantService.converseWhenIdle(cc -> cc.ask(
                    cc.t("தண்ணீர் குடித்தீர்களா?", "Just checking: did you drink your water?"),
                    r -> waterAnswer(cc, ctx, r, true))), WATER_CHECK_BACK_MS);
            return true;
        }
        return false;
    }

    private static String name(Conversation c) {
        String n = SmallTalk.name(c);
        return n.isEmpty() ? "" : ", " + n;
    }
}
