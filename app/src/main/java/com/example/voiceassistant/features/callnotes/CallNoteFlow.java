package com.example.voiceassistant.features.callnotes;

import android.content.Context;

import com.example.voiceassistant.utils.Conversation;

import java.util.TimeZone;

/**
 * The after-call conversation: "Anything to remember from that call with Ravi?" -> the user's words
 * are saved as a note tied to Ravi, "remind me to ..." parts become reminders, "no" / "nothing"
 * ends politely, "stop asking after calls" turns the question off.
 */
final class CallNoteFlow {
    private CallNoteFlow() {}

    /** The call a note belongs to. */
    static final class Call {
        final String name;
        final String number;
        final long endedAt;
        final long seconds;

        Call(String name, String number, long endedAt, long seconds) {
            this.name = name == null ? "" : name;
            this.number = number == null ? "" : number;
            this.endedAt = endedAt;
            this.seconds = seconds;
        }
    }

    /** What the flow needs from the phone; replaced in tests. */
    interface Env {
        void save(Context context, CallNote note);

        void remind(Context context, String text, long at);

        void setAsking(Context context, boolean on);

        long now();
    }

    static Env env;

    private static Env env() {
        if (env == null) env = CallNotes.realEnv();
        return env;
    }

    /**
     * Asks about {@code call}. {@code prompted} is true when Jarvis brought it up after the call;
     * false when the user said "add a note from my call with Ravi".
     */
    static void start(Conversation c, Call call, boolean prompted) {
        String who = CallNoteBook.who(call.name, call.number, c.tamil());
        String q = prompted ? CallPromptRules.question(who, c.tamil())
                : c.t(who + " உடனான அழைப்பிலிருந்து என்ன குறித்துக்கொள்ளட்டும்?", "What should I note from your call with " + who + "?");
        c.ask(q, reply -> answer(c, call, who, reply, prompted));
    }

    static boolean answer(Conversation c, Call call, String who, String reply, boolean prompted) {
        if (reply == null) return false;
        if (CallNoteParser.isStopAsking(reply)) {
            env().setAsking(c.context(), false);
            c.say(c.t("சரி, இனி அழைப்புகளுக்குப் பிறகு கேட்க மாட்டேன். மீண்டும் வேண்டுமானால் 'அழைப்புகளுக்குப் பிறகு கேள்' என்று சொல்லுங்கள்.",
                    "Okay, I won't ask after calls any more. Say \"ask me after calls\" to turn it back on."), false, null);
            return true;
        }
        boolean hasRemind = reply.toLowerCase(java.util.Locale.ROOT).contains("remind");
        if (CallNoteParser.isNothing(reply) || (c.isNo(reply) && !hasRemind && wordCount(reply) <= 3)) {
            c.say(prompted ? c.t("சரி.", "Alright.") : c.t("சரி, எதுவும் சேமிக்கவில்லை.", "Okay, nothing saved."), false, null);
            return true;
        }
        if (c.isYes(reply) && wordCount(reply) <= 2) {
            c.ask(c.t("சொல்லுங்கள், என்ன குறித்துக்கொள்ளட்டும்?", "Go ahead, what should I note?"),
                    r -> answer(c, call, who, r, false));
            return true;
        }
        String english = reply.trim();
        String spoken = c.original() == null || c.original().trim().isEmpty() ? english : c.original().trim();
        if (spoken.length() < 3) return false;
        long now = env().now();
        // The note keeps the user's own words (Tamil stays Tamil); reminders are read from the English.
        CallNoteParser.Parsed parsed = CallNoteParser.parse(english, now);
        String note = tidy(spoken);
        env().save(c.context(), new CallNote(call.name, call.number, call.endedAt, call.seconds, note));
        for (CallNoteParser.Reminder r : parsed.reminders) {
            env().remind(c.context(), CallPromptRules.reminderText(r.task, who, c.tamil()), r.at);
        }
        c.say(CallPromptRules.saved(who, parsed.reminders, now, TimeZone.getDefault(), c.tamil()), false, null);
        return true;
    }

    static String tidy(String s) {
        String t = s.trim().replaceAll("\\s+", " ");
        if (t.isEmpty()) return t;
        t = Character.toUpperCase(t.charAt(0)) + t.substring(1);
        return t.matches("(?s).*[.!?।]$") ? t : t + ".";
    }

    static int wordCount(String s) {
        String t = s == null ? "" : s.trim();
        return t.isEmpty() ? 0 : t.split("\\s+").length;
    }
}
