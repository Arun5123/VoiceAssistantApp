package com.example.voiceassistant.features.lists;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** "What did I ask you earlier" / "what did you say before": picks lines from the conversation log. */
public final class RecallParser {
    public enum Kind { MY_QUESTIONS, YOUR_ANSWER }

    private static final String LEAD = "^(?:(?:hey |ok |okay )?jarvis )?(?:please |can you |could you )?(?:tell me |remind me )?";
    private static final String TAIL = "(?: please| sir| again| today)*$";

    private static final Pattern MINE = Pattern.compile(LEAD
            + "(?:what (?:did|have) i (?:just )?(?:ask|asked|say|said|tell|told)(?: you| to you)?(?: (?:earlier|before|previously|last|just now|a while ago|recently|first|last time))?"
            + "|what (?:was|were) my (?:last|previous|earlier|recent) (?:question|questions|command|commands|request|requests)"
            + "|what (?:did|have) i (?:been )?asking(?: you)?(?: (?:earlier|before))?"
            + "|(?:repeat|read|tell me) my (?:last|previous) (?:question|questions|command|request))" + TAIL);
    private static final Pattern YOURS = Pattern.compile(LEAD
            + "(?:what (?:did|have) you (?:just )?(?:say|said|tell me|told me|answer|answered|reply|replied)(?: to me)?"
            + "(?: (?:earlier|before|previously|last|just now|a while ago|last time))?"
            + "|what was your (?:last|previous) (?:answer|reply|response))" + TAIL);

    private RecallParser() {}

    public static Kind parse(String command) {
        if (command == null) return null;
        String c = command.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
        if (MINE.matcher(c).matches()) return Kind.MY_QUESTIONS;
        if (YOURS.matcher(c).matches()) return Kind.YOUR_ANSWER;
        return null;
    }

    /** A conversation line: who said it and what. */
    public static final class Line {
        public final boolean fromUser;
        public final String text;

        public Line(boolean fromUser, String text) {
            this.fromUser = fromUser;
            this.text = text;
        }
    }

    /**
     * The user's last {@code max} utterances before the current one, oldest first. The log already
     * holds the current "what did I ask you" line (the service logs before routing), so the newest
     * user line is skipped; recall questions themselves are skipped too.
     */
    public static List<String> lastUserLines(List<Line> log, int max) {
        List<String> out = new ArrayList<>();
        boolean skippedCurrent = false;
        for (int i = log.size() - 1; i >= 0 && out.size() < max; i--) {
            Line l = log.get(i);
            if (!l.fromUser || l.text == null || l.text.trim().isEmpty()) continue;
            if (!skippedCurrent) {
                skippedCurrent = true;
                continue;
            }
            if (parse(l.text) != null || isBareAnswer(l.text)) continue;
            out.add(0, l.text.trim());
        }
        return out;
    }

    /** "no", "yes", "okay": replies to Jarvis's own questions, not requests worth repeating. */
    static boolean isBareAnswer(String text) {
        String t = text.toLowerCase(Locale.ROOT).replaceAll("[\\p{Punct}\\s]+", " ").trim();
        return BARE_ANSWERS.contains(t);
    }

    private static final java.util.Set<String> BARE_ANSWERS = new java.util.HashSet<>(java.util.Arrays.asList(
            "yes", "no", "ok", "okay", "yeah", "yep", "nope", "sure", "no thanks", "yes please", "no sir", "yes sir",
            "ஆம்", "ஆமா", "இல்லை", "வேண்டாம்", "சரி"));

    /** Jarvis's last reply before the current question, or null. */
    public static String lastAssistantLine(List<Line> log) {
        boolean skippedCurrent = false;
        for (int i = log.size() - 1; i >= 0; i--) {
            Line l = log.get(i);
            if (l.fromUser) {
                skippedCurrent = true;
                continue;
            }
            if (skippedCurrent && l.text != null && !l.text.trim().isEmpty()) return l.text.trim();
        }
        return null;
    }
}
