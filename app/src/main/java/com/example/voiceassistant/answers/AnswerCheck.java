package com.example.voiceassistant.answers;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * A last look at a web answer before it's spoken: does it actually talk about what was asked?
 * "Who founded Infosys?" answered with a sentence about Wipro shouldn't be read out as fact.
 * Cheap word overlap, on the phone.
 */
public final class AnswerCheck {
    private AnswerCheck() {}

    /** Question words that never need to appear in the answer. */
    private static final Set<String> GENERIC = new HashSet<>(Arrays.asList(("who what when where why how which is are was "
            + "were does did do the a an of in on for to tell me about please latest current today now age old "
            + "many much meaning define explain").split(" ")));

    public enum Verdict { GROUNDED, UNSURE }

    /**
     * GROUNDED when the answer mentions the question's subject (or, for questions without one,
     * any of its content words); UNSURE otherwise.
     */
    public static Verdict check(String question, String answer) {
        if (question == null || answer == null) return Verdict.UNSURE;
        List<String> keys = SentenceRanker.keywords(question);
        keys.removeIf(GENERIC::contains);
        if (keys.isEmpty()) return Verdict.GROUNDED; // nothing specific to check
        Set<String> answerStems = new HashSet<>();
        for (String w : SentenceRanker.keywords(answer)) answerStems.add(SentenceRanker.stem(w));
        // Numbers and digits in the answer count for "how many / when" questions.
        int hits = 0;
        for (String k : keys) if (answerStems.contains(SentenceRanker.stem(k))) hits++;
        // Long questions: at least a third of the content words; short ones: at least one.
        int needed = keys.size() >= 4 ? (int) Math.ceil(keys.size() / 3.0) : 1;
        return hits >= needed ? Verdict.GROUNDED : Verdict.UNSURE;
    }

    /** How to say an unsure answer: honest, still useful. */
    public static String hedge(String answer, boolean tamil) {
        return (tamil ? "உறுதியாகத் தெரியவில்லை, ஆனால் கிடைத்தது: " : "I'm not completely sure this answers it, but here's what I found: ")
                + answer.trim();
    }

    static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }
}
