package com.example.voiceassistant.features.diary;

import com.example.voiceassistant.features.photos.PastDates;
import com.example.voiceassistant.utils.TimeParser;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The evening journal's commands, parsed without Android:
 * <ul>
 *   <li>"ask me about my day at 9 pm", "ask me how my day went every evening at 9:30",
 *       "journal prompt at 10", "start the journal" (on, optionally at a time)</li>
 *   <li>"stop the journal", "stop asking about my day", "no more evening check-ins" (off)</li>
 *   <li>"what did I write last Sunday", "what did I write in my diary yesterday",
 *       "what did I say in my journal on 3 November" (read one day back)</li>
 * </ul>
 */
final class JournalCommands {
    private JournalCommands() {}

    enum Kind { ON, OFF, WROTE }

    static final class Command {
        final Kind kind;
        /** For ON: {hour, minute}, or null to keep the current time. */
        final int[] time;
        /** For WROTE: {from, to} millis. */
        final long[] range;

        Command(Kind kind, int[] time, long[] range) {
            this.kind = kind;
            this.time = time;
            this.range = range;
        }
    }

    private static final String JOURNAL = "(?:the |my |evening )?journal(?:ing)?(?: prompts?| reminders?)?"
            + "|(?:asking |to ask )(?:me )?(?:about my day|how my day (?:was|went))|(?:the |my )?evening check.?ins?";
    private static final Pattern OFF = Pattern.compile(
            "^(?:please )?(?:stop|turn off|pause|disable|cancel|no more|don't do|end)\\s+(?:the |my )?(?:" + JOURNAL + ")$"
                    + "|^(?:don't|do not) ask (?:me )?(?:about my day|how my day (?:was|went))(?: anymore| any more)?$");
    private static final Pattern ON = Pattern.compile(
            "^(?:please )?(?:(?:start|turn on|resume|enable|restart)\\s+(?:the |my )?(?:" + JOURNAL + ")"
                    + "|ask me (?:about my day|how my day (?:was|went)|how was my day)"
                    + "|(?:give me |set )?(?:a |the |my )?(?:daily |evening )?journal prompt)"
                    + "(?:\\s+(?:every|each) (?:evening|night|day))?(?:\\s+(?:at|around|by)\\s+(.+?))?(?:\\s+(?:every|each) (?:evening|night|day))?$");
    private static final Pattern WROTE = Pattern.compile(
            "^what did i (write|note down|note|say|tell you)(?: about)?(?: in my (?:diary|journal)| in the (?:diary|journal))?(?:\\s+(.*))?$");
    private static final Pattern IN_DIARY = Pattern.compile("\\bin (?:my|the) (?:diary|journal)\\b");

    /** The command, or null when the words aren't a journal command. */
    static Command parse(String command, long now) {
        if (command == null) return null;
        String c = command.trim();
        if (OFF.matcher(c).matches()) return new Command(Kind.OFF, null, null);
        Matcher on = ON.matcher(c);
        if (on.matches()) {
            int[] time = null;
            if (on.group(1) != null) {
                time = eveningTime(on.group(1));
                if (time == null) return null; // "ask me about my day at the office": not a time
            }
            return new Command(Kind.ON, time, null);
        }
        Matcher w = WROTE.matcher(c);
        if (w.matches()) {
            String rest = w.group(2) == null ? "" : w.group(2);
            if (rest.startsWith("to ") || rest.startsWith("him") || rest.startsWith("her")) return null; // a message, not the diary
            long[] range = PastDates.range(rest, now);
            boolean diary = IN_DIARY.matcher(c).find();
            boolean say = w.group(1).equals("say") || w.group(1).equals("tell you");
            if (range == null && diary) range = PastDates.range("last week", now);
            if (range == null || (say && !diary)) return null; // "what did I say yesterday" could be anything
            return new Command(Kind.WROTE, null, range);
        }
        return null;
    }

    /** "9 pm" -> {21, 0}; "9" or "9:30" -> evening; "8 am" stays morning. Null when there's no time. */
    static int[] eveningTime(String text) {
        TimeParser.Clock clock = TimeParser.parseClock("at " + text.replaceAll("\\b(?:in the|at) (?:evening|night)\\b", "").trim());
        if (clock == null) return null;
        int h = clock.hour;
        if (clock.ambiguous && h >= 1 && h < 12) h += 12;
        return new int[]{h, clock.minute};
    }

    /** "21:00" -> "9 PM", "21:30" -> "9:30 PM". */
    static String clock(int hour, int minute) {
        int h = hour % 12 == 0 ? 12 : hour % 12;
        return h + (minute == 0 ? "" : String.format(":%02d", minute)) + (hour < 12 ? " AM" : " PM");
    }

    /** The one gentle follow-up after "how was your day", in Tamil and English: {tamil, english}. */
    static String[] followUp(String answer) {
        int score = MoodWords.score(answer);
        List<String> topics = MoodWords.topics(answer);
        String en = topics.isEmpty() ? null : MoodWords.topicName(topics.get(0), false);
        String ta = topics.isEmpty() ? null : MoodWords.topicName(topics.get(0), true);
        if (score <= 2) {
            return en == null
                    ? new String[]{"கேட்க வருத்தமாக இருக்கிறது. எது மிகவும் கஷ்டமாக இருந்தது?", "I'm sorry it was a hard one. What was the hardest part?"}
                    : new String[]{"கஷ்டமாக இருந்திருக்கும். " + ta + " பற்றி என்ன நடந்தது?", "That sounds tough. What happened with " + en + "?"};
        }
        if (score >= 4) {
            return en == null
                    ? new String[]{"கேட்க மகிழ்ச்சி! எது மிகவும் பிடித்தது?", "That's lovely! What was the best part?"}
                    : new String[]{"அருமை! " + ta + " பற்றி எது மிகவும் பிடித்தது?", "That's lovely! What was the best part about " + en + "?"};
        }
        return new String[]{"இன்று நினைவில் வைத்துக்கொள்ள ஏதாவது இருக்கிறதா?", "Anything from today you'd like to remember?"};
    }

    /** "no", "nothing", "that's all" after the follow-up: keep just the first answer. */
    static boolean nothingMore(String reply) {
        return reply.matches("^(?:no|nope|nothing|nothing much|nothing else|not really|that's all|thats all|that's it|thats it|"
                + "no thanks|nah|skip|leave it|இல்லை|ஒன்றும் இல்லை|அவ்வளவுதான்)(?: thanks| thank you)?$");
    }
}
