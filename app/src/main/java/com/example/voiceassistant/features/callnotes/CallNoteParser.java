package com.example.voiceassistant.features.callnotes;

import com.example.voiceassistant.assist.DateParser;
import com.example.voiceassistant.utils.TimeParser;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the user's answer to "Anything to remember from that call?": the whole answer is the note,
 * and each "remind me to ..." part also becomes a reminder ("remind me to send the papers tomorrow
 * at 10"). A reminder without a time is set for tomorrow at 9 AM. Pure Java.
 */
final class CallNoteParser {
    private CallNoteParser() {}

    /** Hour of a reminder that had no time spoken. */
    static final int DEFAULT_HOUR = 9;

    static final class Reminder {
        final String task;
        final long at;
        /** False when the user gave no time and the default was used. */
        final boolean timeSpoken;

        Reminder(String task, long at, boolean timeSpoken) {
            this.task = task;
            this.at = at;
            this.timeSpoken = timeSpoken;
        }
    }

    static final class Parsed {
        final String note;
        final List<Reminder> reminders;

        Parsed(String note, List<Reminder> reminders) {
            this.note = note;
            this.reminders = reminders;
        }
    }

    private static final Pattern REMIND = Pattern.compile(
            "(?i)(?:\\b(?:and|also|then|so|please)\\s+)*\\b(?:remind me|set a reminder|reminder)\\s*(?:to|that|about|of)?\\s+");
    private static final Pattern DAY_WORDS = Pattern.compile(
            "(?i)\\b(?:day after tomorrow|tomorrow|today|tonight|(?:on |this |next )?(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday)"
                    + "|(?:in the |this )(?:morning|afternoon|evening))\\b");

    /** Splits the answer into the note (all of it) and its reminders. */
    static Parsed parse(String answer, long now) {
        String text = answer == null ? "" : answer.trim().replaceAll("\\s+", " ");
        List<Reminder> reminders = new ArrayList<>();
        Matcher m = REMIND.matcher(text);
        List<int[]> starts = new ArrayList<>();
        while (m.find()) starts.add(new int[]{m.start(), m.end()});
        for (int i = 0; i < starts.size(); i++) {
            int end = i + 1 < starts.size() ? starts.get(i + 1)[0] : text.length();
            String chunk = text.substring(starts.get(i)[1], end).trim();
            Reminder r = reminder(chunk, now);
            if (r != null) reminders.add(r);
        }
        return new Parsed(text, reminders);
    }

    /** One "remind me ..." part: the task and when. Null when there is no task. */
    static Reminder reminder(String chunk, long now) {
        String c = chunk.replaceAll("[.,;!]+$", "").trim();
        if (c.isEmpty()) return null;
        long day = DateParser.parseDay(c, now);
        long at = day >= 0 ? TimeParser.resolveOnDay(day, c, now) : TimeParser.resolveTriggerMillis(c, now);
        boolean spoken = at > 0;
        if (at <= 0) at = defaultTime(day, now);
        String task = DAY_WORDS.matcher(TimeParser.stripTimePhrases(c)).replaceAll(" ").replaceAll("\\s+", " ").trim()
                .replaceAll("(?i)^(?:me\\s+)?(?:to|that|about|of)\\s+", "")
                .replaceAll("(?i)\\s+(?:to|that|on|at|by|in)$", "").replaceAll("[.,;]+$", "").trim();
        if (task.isEmpty() || task.matches("(?i)(?:it|this|that|something|me)")) return null;
        return new Reminder(task, at, spoken);
    }

    /** 9 AM on the named day, else tomorrow 9 AM (the next 9 AM when that day's 9 AM has passed). */
    static long defaultTime(long dayMidnight, long now) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(dayMidnight >= 0 ? dayMidnight : now);
        if (dayMidnight < 0) c.add(Calendar.DAY_OF_MONTH, 1);
        c.set(Calendar.HOUR_OF_DAY, DEFAULT_HOUR);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        while (c.getTimeInMillis() <= now) c.add(Calendar.DAY_OF_MONTH, 1);
        return c.getTimeInMillis();
    }

    // ------------------------------------------------------------------ short answers

    private static final Pattern NOTHING = Pattern.compile("(?i)^(?:(?:no|nope|nah|nothing|not really|not now|no thanks|no thank you|"
            + "nothing much|nothing really|nothing special|nothing important|nothing to remember|nothing for now|"
            + "no need|skip|skip it|forget it|leave it|its fine|it's fine|all good|thats all|that's all|never mind|"
            + "இல்லை|ஒன்றுமில்லை|ஒன்றும் இல்லை|ஒண்ணுமில்ல|வேண்டாம்|பரவாயில்லை)[ ,.!]*)+(?:thanks|thank you|jarvis)?[ .!]*$");

    /** "no", "nothing", "not now", "இல்லை": the user has nothing to note. */
    static boolean isNothing(String reply) {
        return reply != null && NOTHING.matcher(reply.trim()).matches();
    }

    private static final Pattern STOP_ASKING = Pattern.compile("^(?:please )?(?:(?:stop|dont|do not|never) (?:ask|asking)(?: me)?"
            + "(?: (?:that|this|about (?:my |the )?calls?))?(?: (?:after|at the end of) (?:my |the |every |each |a )?(?:phone )?calls?)?"
            + "(?: (?:again|any ?more|from now on))?"
            + "|(?:turn|switch) off (?:the )?(?:call (?:notes?|summary|summaries)|after ?call (?:questions?|notes?))"
            + "|stop (?:the )?call (?:notes?|summary|summaries))(?: please| jarvis)?$");

    /** "stop asking after calls", "don't ask me that again" (inside the after-call question too). */
    static boolean isStopAsking(String reply) {
        return reply != null && STOP_ASKING.matcher(norm(reply)).matches();
    }

    /** Lower case, no punctuation or apostrophes, single spaces. */
    static String norm(String s) {
        return s.toLowerCase(Locale.ROOT).replace("'", "").replace("’", "").replaceAll("[^\\p{L}\\p{M}\\p{N} ]+", " ")
                .replaceAll("\\s+", " ").trim();
    }
}
