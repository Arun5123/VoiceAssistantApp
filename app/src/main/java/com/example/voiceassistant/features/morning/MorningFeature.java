package com.example.voiceassistant.features.morning;

import com.example.voiceassistant.utils.JarvisClock;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

import java.util.Calendar;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Talking morning by voice: "good morning" (before noon) starts the morning check-in, "Did you
 * sleep well?", today's calendar and the weather; "stop the morning check-in" / "start the morning
 * check-in" turn the first-unlock check-in off and on.
 */
public class MorningFeature implements Feature {
    /** Only a bare greeting: "good morning, what's the weather" is a weather question. */
    private static final Pattern GOOD_MORNING = Pattern.compile(
            "^(?:hey |hi |hello )?(?:good morning|morning|gm|vanakkam good morning|காலை வணக்கம்)"
                    + "(?: (?:jarvis|buddy|friend|dear|there|to you|ஜார்விஸ்))?$");
    private static final Pattern TOGGLE = Pattern.compile(
            "\\b(stop|start|turn off|turn on|switch off|switch on|disable|enable|no more|resume|pause|don't do|dont do)\\b"
                    + ".*\\bmorning (?:check ?-?ins?|greetings?|chats?|talks?|wishes|questions?)\\b");
    /** "stop sending good morning wishes to Ravi" is messaging, not the check-in. */
    private static final Pattern MESSAGING = Pattern.compile("\\b(?:send|sending|message|messaging|text|texting|whatsapp|forward)\\b");
    /** "turn the morning check-in off", "morning greetings on". */
    private static final Pattern TOGGLE_AFTER = Pattern.compile(
            "^(?:(?:turn|switch|put) )?(?:the |my )?(?:good )?morning (?:check ?-?ins?|greetings?|chats?|talks?|wishes|questions?)"
                    + " (on|off)$");

    @Override
    public String id() {
        return "morning";
    }

    @Override
    public boolean matches(String command) {
        return matches(command, JarvisClock.calendar().get(Calendar.HOUR_OF_DAY));
    }

    /** {@link #matches(String)} at a given hour, for tests. */
    static boolean matches(String command, int hour) {
        if (command == null) return false;
        String c = command.trim();
        return toggle(c) != null || (MorningText.isMorning(hour) && GOOD_MORNING.matcher(c).matches());
    }

    /** True for "start/turn on/resume...", false for "stop/turn off/no more...", null when it isn't a toggle. */
    static Boolean toggle(String command) {
        String c = command == null ? "" : command.trim();
        if (MESSAGING.matcher(c).find()) return null;
        Matcher after = TOGGLE_AFTER.matcher(c);
        if (after.matches()) return after.group(1).equals("on");
        Matcher m = TOGGLE.matcher(c);
        if (!m.find()) return null;
        return m.group(1).matches("start|turn on|switch on|enable|resume");
    }

    @Override
    public boolean overridesBuiltIns() {
        return true; // "turn off morning greetings" isn't a device toggle; "good morning" isn't the plain hello
    }

    @Override
    public void handle(Conversation c, String command) {
        Boolean on = toggle(command);
        if (on != null) {
            MorningCheckIn.setOn(c.context(), on);
            c.reply(on ? c.t("சரி, ஒவ்வொரு காலையும் 5 முதல் 11 மணிக்குள் போனை முதலில் திறக்கும்போது காலை வணக்கம் சொல்கிறேன்.",
                    "Okay, I'll say good morning the first time you unlock your phone between 5 and 11 each morning.")
                    : c.t("சரி, காலை விசாரிப்பை நிறுத்தினேன். 'காலை வணக்கம்' என்று சொன்னால் இன்னும் பேசுவேன்.",
                    "Okay, no more morning check-ins. You can still say 'good morning' to me anytime."));
            return;
        }
        MorningCheckIn.fromVoice(c);
    }
}
