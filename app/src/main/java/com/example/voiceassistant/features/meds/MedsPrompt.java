package com.example.voiceassistant.features.meds;

import com.example.voiceassistant.utils.Conversation;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The question at medicine time: "Time for your BP tablet. Have you taken it?". "Yes" / "I took it"
 * marks it taken; "not yet" / "later" asks again in 15 minutes ("in 30 minutes" works too); on the
 * second ask a "no" leaves a notification instead; "skip it today" skips without nagging.
 * Unrelated replies run as new commands (the re-ask is already booked).
 */
final class MedsPrompt {
    private MedsPrompt() {}

    /** What the answer does; the receiver books alarms and saves the mark. */
    interface Actions {
        void taken();

        /** Ask again in {@code minutes} (first ask only). */
        void later(int minutes);

        void skip();

        /** Second ask still not taken: leave a notification. */
        void giveUp();

        /** After "taken": may ask a follow-up ("running low, shall I message the pharmacy?") including {@code said}. */
        default boolean afterTaken(Conversation c, String said) {
            return false;
        }
    }

    static final int AGAIN_MINUTES = 15;

    private static final Pattern SKIP = Pattern.compile("\\b(?:skip(?:ping)?|not today|no need today|not taking (?:it|that) today|"
            + "doctor (?:said|told) (?:me )?(?:to )?stop|stopped it)\\b");
    private static final Pattern DONE_ALREADY = Pattern.compile("\\b(?:already (?:took|taken|had|done)|i took it|took it|i've taken|"
            + "ive taken|i have taken|just took|had it|taken it|done)\\b");
    private static final Pattern NOT_YET = Pattern.compile("\\b(?:no|nope|not yet|not now|haven't|have not|havent|didn't|did not|didnt|"
            + "later|wait|after (?:some ?time|a while|food|eating|lunch|dinner|breakfast)|in a (?:while|bit|minute)|"
            // Only snooze phrases: "remind me to buy milk" / "give me the weather" / "say that again" are new commands.
            + "give me (?:a few |a |some |\\d+ |five |ten |fifteen |twenty |thirty )?(?:more )?(?:minutes?|mins?|time|while|moment|bit|seconds?)|"
            + "remind me (?:later|again|after|in|soon)|(?:ask|check with) me (?:again|later)|"
            + "forgot|soon|will take|going to take|gonna take|an hour|half an hour|not done|not taken|\\d+ (?:minutes?|mins?))\\b");
    private static final Pattern MINUTES = Pattern.compile("\\b(\\d{1,3})\\s*(?:minutes?|mins?)\\b");
    private static final Pattern HOUR = Pattern.compile("\\b(?:an|one|1) hour\\b");
    /** Yes-like answers. "had"/"finished"/"ate" only with it or a medicine word: "I had breakfast" isn't the tablet. */
    private static final Pattern YES_WORDS = Pattern.compile("\\b(?:yes|yeah|yep|yup|yea|took|taken|swallowed|(?:had|finished|ate) (?:it|them))\\b"
            + "|\\b(?:had|finished|ate)\\b.*\\b(?:" + MedsParser.MED_WORDS + ")\\b");

    static void ask(Conversation c, String medicine, boolean again, Actions a) {
        String q = again
                ? c.t("மீண்டும் கேட்கிறேன்: உங்கள் " + medicine + " எடுத்துக்கொண்டீர்களா?", "Just checking again: have you taken your " + medicine + "?")
                : c.t("உங்கள் " + medicine + " எடுக்கும் நேரம். எடுத்துக்கொண்டீர்களா?", "Time for your " + medicine + ". Have you taken it?");
        ask(c, q, medicine, again, a, false);
    }

    private static void ask(Conversation c, String question, String medicine, boolean again, Actions a, boolean repeated) {
        c.ask(question, reply -> {
            String r = reply == null ? "" : reply.toLowerCase();
            if (SKIP.matcher(r).find()) {
                a.skip();
                c.say(c.t("சரி, இன்று தவிர்க்கிறேன்.", "Okay, I'll skip it for today."), false, null);
                return true;
            }
            if (DONE_ALREADY.matcher(r).find() && !r.matches(".*\\b(?:not|haven't|havent|didn't|didnt)\\b.*")) {
                taken(c, a);
                return true;
            }
            if (NOT_YET.matcher(r).find() || c.isNo(r)) {
                if (again) {
                    a.giveUp();
                    c.say(c.t("சரி. மறக்காமல் இருக்க அறிவிப்பில் குறித்து வைக்கிறேன்.",
                            "Okay. I'll leave a note in your notifications so you don't forget."), false, null);
                } else {
                    int minutes = minutes(r);
                    a.later(minutes);
                    c.say(c.t(minutes + " நிமிடத்தில் மீண்டும் கேட்கிறேன்.", "Okay, I'll ask again in " + minutes + " minutes."), false, null);
                }
                return true;
            }
            if (c.isYes(r) || YES_WORDS.matcher(r).find()) {
                taken(c, a);
                return true;
            }
            if (r.trim().split("\\s+").length <= 3 && !repeated) {
                ask(c, c.t("மன்னிக்கவும், புரியவில்லை. உங்கள் " + medicine + " எடுத்துக்கொண்டீர்களா?",
                        "Sorry, I didn't get that. Have you taken your " + medicine + "?"), medicine, again, a, true);
                return true;
            }
            return false; // something else: run it as a command; the follow-up alarm still asks later
        });
    }

    private static void taken(Conversation c, Actions a) {
        a.taken();
        String said = c.t("நல்லது! எடுத்துக்கொண்டதாக குறித்தேன்.", "Great, I've marked it as taken.");
        if (!a.afterTaken(c, said)) c.say(said, false, null);
    }

    /** "in 30 minutes" -> 30, "in an hour" -> 60, otherwise 15. */
    static int minutes(String reply) {
        Matcher m = MINUTES.matcher(reply);
        if (m.find()) {
            int n = Integer.parseInt(m.group(1));
            if (n >= 5 && n <= 180) return n;
        }
        if (HOUR.matcher(reply).find()) return 60;
        if (reply.contains("half an hour") || reply.contains("half hour")) return 30;
        return AGAIN_MINUTES;
    }
}
