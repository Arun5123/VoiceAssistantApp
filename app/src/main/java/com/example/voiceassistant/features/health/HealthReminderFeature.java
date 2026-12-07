package com.example.voiceassistant.features.health;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

/**
 * Water / eye-break / bedtime reminders and screen time: "remind me to drink water every 2 hours",
 * "stop water reminders", "remind me to rest my eyes", "remind me to sleep at 11 pm",
 * "how much time on Instagram today". Early pass, because the reminder, stop, time ("what time is my
 * bedtime"), email ("time on Gmail") and calendar built-ins would otherwise take them.
 */
public class HealthReminderFeature implements Feature {
    @Override
    public String id() {
        return "health.reminders";
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    /** "Eye break now", "count 20 seconds for my eyes": the 20-second countdown right away. */
    static final java.util.regex.Pattern EYE_BREAK_NOW = java.util.regex.Pattern.compile(
            "\\b(?:(?:take|start|do|give me)(?: an?| my| the)? eye break(?: now)?|eye break now|count (?:20|twenty) seconds|"
                    + "(?:do|start) (?:the )?20 20 20(?: now| rule)?|rest my eyes now)\\b");

    /** "What is the meaning of X", "define X", "translate X to Tamil": word questions for the dictionary. */
    static final java.util.regex.Pattern WORD_QUESTION = java.util.regex.Pattern.compile(
            "\\b(?:meaning|define|definition|spell|spelling|synonyms?|antonyms?|translate|pronounce|pronunciation)\\b");

    @Override
    public boolean matches(String command) {
        if (EYE_BREAK_NOW.matcher(command).find()) return true;
        if (WORD_QUESTION.matcher(command).find()) return false;
        HealthCommands.Cmd cmd = HealthCommands.parse(command);
        if (cmd == null || !HealthCommands.isEarly(cmd.kind)) return false;
        // "cancel the reminder to drink water" with such a reminder saved: that reminder, not the water feature.
        return !(cmd.kind == HealthCommands.Kind.WATER_REMIND_OFF && namesOwnReminder(command));
    }

    private static boolean namesOwnReminder(String command) {
        android.content.Context ctx = com.example.voiceassistant.ApplicationClass.getAppContext();
        if (ctx == null) return false;
        try {
            return com.example.voiceassistant.features.routines.ReminderCommands.cancelsOneOf(command,
                    com.example.voiceassistant.features.routines.ReminderListFeature.load(ctx));
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    public void handle(Conversation c, String command) {
        if (EYE_BREAK_NOW.matcher(command).find()) {
            HealthCoach.countdown(c, true);
            return;
        }
        HealthCommands.Cmd cmd = HealthCommands.parse(command);
        if (cmd == null) {
            c.reply(c.t("மன்னிக்கவும், அது புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        HealthActions.handle(c, cmd, command);
    }
}
