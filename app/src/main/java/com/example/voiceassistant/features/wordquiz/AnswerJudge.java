package com.example.voiceassistant.features.wordquiz;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Judges a spoken meaning leniently: shared keywords with the dictionary meaning (English, or the
 * Tamil meaning when the user answers in Tamil), with simple stemming so "thankful" matches
 * "feeling thankful" and "hard working" matches "hard-working and careful". Also builds the
 * prompt for the on-device model and reads its yes/no. Pure Java.
 */
final class AnswerJudge {
    private AnswerJudge() {}

    enum Verdict { RIGHT, CLOSE, WRONG, DONT_KNOW }

    /** Words that carry no meaning of their own, on either side. */
    private static final Set<String> STOP = new HashSet<>(Arrays.asList(
            "a", "an", "the", "to", "of", "or", "and", "in", "on", "at", "by", "for", "with", "from", "into", "it", "its",
            "is", "are", "was", "be", "been", "being", "that", "this", "which", "who", "what", "when", "where", "as",
            "means", "mean", "meaning", "meant", "word", "i", "think", "guess", "maybe", "probably", "like", "um", "uh",
            "hmm", "so", "just", "very", "really", "quite", "some", "something", "someone", "somebody", "thing", "things",
            "person", "people", "way", "you", "your", "yourself", "them", "they", "their", "he", "she", "his", "her",
            "do", "does", "doing", "done", "make", "makes", "have", "has", "having", "get", "gets", "can", "could",
            "would", "should", "will", "if", "about", "more", "most", "much", "other", "others", "another", "one",
            "kind", "sort", "type", "ability", "able", "quality", "state", "situation", "feeling", "feel", "usual",
            "it's", "there", "not", "no", "then", "than", "out", "up", "all", "also", "too", "well", "know", "say", "said"));

    private static final Pattern DONT_KNOW = Pattern.compile(
            "\\b(?:don'?t know|do not know|dunno|no idea|not sure|forgot|forget|can'?t remember|cannot remember|"
                    + "don'?t remember|i give up|give up|pass|skip|tell me|you tell|no clue|what does it mean|what is it)\\b"
                    + "|தெரியாது|மறந்து|ஞாபகம் இல்லை|நினைவில்லை|சொல்லுங்கள்");
    private static final Pattern STOP_QUIZ = Pattern.compile(
            "^(?:(?:ok|okay|please)\\s+)?(?:stop|quit|exit|end|cancel|enough|finish)(?: (?:the|this|my))?(?: (?:word|words|vocabulary))?"
                    + "(?: quiz| test| questions?)?(?: (?:now|please))?$"
                    + "|\\b(?:that'?s enough|no more questions|(?:stop|end|quit) the (?:word |vocabulary )?quiz)\\b"
                    + "|^போதும்$|^நிறுத்து$|^நிறுத்துங்கள்$");
    /** Replies that are clearly a new command rather than a guess. */
    private static final Pattern COMMAND = Pattern.compile(
            "^(?:call|dial|open|launch|send|message|text|whatsapp|play|pause|set|remind|turn|switch|navigate|search|google|"
                    + "show|take|start|create|add|delete|remove|read|check|what'?s the (?:time|weather|date)|what time|"
                    + "how is the weather|weather|volume|increase|decrease|mute)\\b");
    private static final Pattern SPLIT = Pattern.compile("[^\\p{L}\\p{M}\\p{N}']+");

    /** "no", "not now", "maybe later", "I'm busy": not a guess, the user would rather not play now. */
    private static final Pattern DECLINE = Pattern.compile(
            "^(?:(?:ok|okay|sorry|um|uh)\\s+)?(?:no|nope|nah|no thanks|no thank you|not now|not right now|not today|maybe later|"
                    + "later please|another time|some other time|i'?m busy|i am busy|leave it|never mind|nevermind|skip it|"
                    + "not in the mood|i don'?t want to|don'?t want to)(?: (?:jarvis|please|thanks|thank you|now))?$"
                    + "|^(?:வேண்டாம்|இப்போது வேண்டாம்|பிறகு|அப்புறம்|அப்புறம் பார்க்கலாம்)$");
    /** "what?", "repeat", "which word?", or "yes / okay" as if Jarvis had asked "ready?": ask again. */
    private static final Pattern REPEAT = Pattern.compile(
            "^(?:what|sorry|pardon|pardon me|come again|again|repeat|repeat that|repeat it|repeat the (?:question|word)|"
                    + "say (?:that|it) again|say the word again|which word|what word|what was the word|what's the word|"
                    + "whats the word|what was it|yes|yeah|ok|okay|sure|ready|go ahead|go on|alright|all right|i'?m ready)"
                    + "(?: (?:please|jarvis))?$|^(?:என்ன|மீண்டும்|மறுபடியும்|சரி|ஆம்)$");
    /** Negation words: "not willing", "without getting upset", "cannot be avoided". */
    private static final Set<String> NEGATORS = new HashSet<>(Arrays.asList(
            "not", "no", "never", "without", "cannot", "can't", "cant", "don't", "dont", "doesn't", "doesnt", "isn't",
            "isnt", "aren't", "arent", "won't", "wont", "didn't", "didnt", "wasn't", "wasnt", "nor", "hardly"));
    /** Small words a negation reaches over: "not to waste", "cannot be avoided", "without getting upset". */
    private static final Set<String> NEGATION_GAP = new HashSet<>(Arrays.asList(
            "be", "been", "being", "to", "very", "so", "too", "at", "all", "really", "quite", "getting", "get", "a", "an",
            "the", "much", "any", "even"));
    /** Prefixes that turn a word into its opposite: "unwilling", "dishonest", "impatient", "nonstop". */
    private static final String[] NEG_PREFIX = {"un", "in", "im", "dis", "non"};
    /** Marks a negated keyword in {@link #stems}: "!will" for "not willing". */
    private static final char NEG = '!';

    /**
     * {@code answer} is the reply in English (Tamil speech is translated first); {@code spoken} is
     * the reply as said (may be Tamil, may be null). {@code tamilMeaning} may be empty. An answer
     * that says the opposite of a keyword ("proud" for "not proud", "dishonest" for "honest") is wrong.
     */
    static Verdict judge(String answer, String spoken, String word, String meaning, String tamilMeaning) {
        String a = answer == null ? "" : answer.toLowerCase(Locale.ROOT).trim();
        List<String> m = stems(meaning, word);
        int[] score = score(stems(a, word), m);
        int hits = score[0];
        int need = m.size();
        if (score[1] > 0) return Verdict.WRONG; // says the opposite of the meaning
        if (hits == 0 && spoken != null && !spoken.isEmpty() && tamilMeaning != null && !tamilMeaning.isEmpty()) {
            List<String> t = stems(tamilMeaning, word);
            int tamilHits = hits(stems(spoken.toLowerCase(Locale.ROOT), word), t);
            if (tamilHits > 0) {
                hits = tamilHits;
                need = t.size();
            }
        }
        if (hits >= 2 || (hits > 0 && hits * 2 >= need)) return Verdict.RIGHT;
        if (hits == 1) return Verdict.CLOSE;
        if (DONT_KNOW.matcher(a).find() || (spoken != null && DONT_KNOW.matcher(spoken).find())) return Verdict.DONT_KNOW;
        return Verdict.WRONG;
    }

    /** "stop", "enough", "that's enough", "போதும்". */
    static boolean isStop(String reply) {
        return reply != null && STOP_QUIZ.matcher(reply.toLowerCase(Locale.ROOT).trim()).find();
    }

    /** "no", "not now", "maybe later": the user doesn't want the quiz right now. */
    static boolean isDecline(String reply) {
        return reply != null && DECLINE.matcher(reply.toLowerCase(Locale.ROOT).trim()).find();
    }

    /** "what?", "repeat the question", "okay": not an answer yet, so the question is asked again. */
    static boolean isRepeat(String reply) {
        return reply != null && REPEAT.matcher(reply.toLowerCase(Locale.ROOT).trim()).find();
    }

    /** "call Ravi", "what's the weather": not a guess, so it runs as a new command. */
    static boolean looksLikeCommand(String reply) {
        return reply != null && COMMAND.matcher(reply.toLowerCase(Locale.ROOT).trim()).find();
    }

    /** How many meaning keywords the answer covers. */
    static int hits(List<String> answer, List<String> meaning) {
        return score(answer, meaning)[0];
    }

    /** {keywords the answer covers, keywords it contradicts}. */
    private static int[] score(List<String> answer, List<String> meaning) {
        int hits = 0;
        int contra = 0;
        for (String m : meaning) {
            int best = 0;
            for (String a : answer) {
                int r = relation(a, m);
                if (r > 0) {
                    best = 1;
                    break;
                }
                if (r < 0) best = -1;
            }
            if (best > 0) hits++;
            else if (best < 0) contra++;
        }
        return new int[]{hits, contra};
    }

    /** 1 when the two keywords agree, -1 when one is the other's opposite, 0 when unrelated. */
    private static int relation(String a, String m) {
        boolean na = a.charAt(0) == NEG;
        boolean nm = m.charAt(0) == NEG;
        String x = na ? a.substring(1) : a;
        String y = nm ? m.substring(1) : m;
        if (!same(x, y)) return 0;
        boolean negA = na ^ negPrefixed(x, y);
        boolean negM = nm ^ negPrefixed(y, x);
        return negA == negM ? 1 : -1;
    }

    /** "unwill" for "will", "dishonest" for "honest". */
    private static boolean negPrefixed(String x, String y) {
        for (String p : NEG_PREFIX) {
            if (!x.startsWith(p) || y.startsWith(p) || x.length() - p.length() < 4) continue;
            String r = x.substring(p.length());
            if (r.equals(y) || (Math.min(r.length(), y.length()) >= 4 && (r.startsWith(y) || y.startsWith(r)))) return true;
        }
        return false;
    }

    private static boolean same(String a, String b) {
        if (a.equals(b)) return true;
        int min = Math.min(a.length(), b.length());
        if (min >= 4 && (a.startsWith(b) || b.startsWith(a))) return true;
        // "unwilling" / "willing", "carefully" / "careful"
        if (min >= 4 && (a.contains(b) || b.contains(a))) return true;
        // Tamil endings change the last letters: "அடக்கம்" / "அடக்கமான"
        if (!a.matches("[a-z']+") || !b.matches("[a-z']+")) {
            int p = 0;
            while (p < min && a.charAt(p) == b.charAt(p)) p++;
            return p >= Math.max(4, min - 2);
        }
        return false;
    }

    /**
     * Content words, lightly stemmed, without the quizzed word itself. A word right after a
     * negation is marked with a leading '!' ("not willing" gives "!will").
     */
    static List<String> stems(String text, String word) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        String self = word == null ? "" : stem(word.toLowerCase(Locale.ROOT));
        boolean negated = false;
        for (String raw : SPLIT.split(text.toLowerCase(Locale.ROOT))) {
            String w = raw.replaceAll("^'+|'+$", "");
            if (w.isEmpty()) continue;
            if (NEGATORS.contains(w)) {
                negated = true;
                continue;
            }
            if (STOP.contains(w)) {
                if (!NEGATION_GAP.contains(w)) negated = false; // "don't know" negates nothing we keep
                continue;
            }
            String s = stem(w);
            boolean neg = negated;
            negated = false;
            if (s.length() < 2 || (!self.isEmpty() && s.equals(self))) continue;
            if (neg) s = NEG + s;
            if (!out.contains(s)) out.add(s);
        }
        return out;
    }

    static String stem(String w) {
        if (!w.matches("[a-z']+")) return w; // Tamil and numbers as they are
        String[] endings = {"ing", "edly", "ed", "ly", "ies", "es", "s"};
        for (String e : endings) {
            if (w.length() - e.length() >= 4 && w.endsWith(e)) {
                return e.equals("ies") ? w.substring(0, w.length() - 3) + "y" : w.substring(0, w.length() - e.length());
            }
        }
        return w;
    }

    // ------------------------------------------------------------------ on-device model

    static final String AI_SYSTEM = "You are a kind English teacher checking a learner's spoken answer. "
            + "Reply with only YES or NO.";

    static String aiPrompt(String word, String meaning, String answer) {
        return "The word is \"" + word + "\". Its meaning is: " + meaning + ".\n"
                + "The learner said it means: \"" + answer + "\".\n"
                + "Is the learner's answer roughly right (same idea, even in different words)? Answer YES or NO.";
    }

    /** True for a yes, false for a no, null when the model said something else (or nothing). */
    static Boolean parseAi(String output) {
        if (output == null) return null;
        String o = output.trim().toLowerCase(Locale.ROOT).replaceAll("^[^a-z]+", "");
        if (o.startsWith("yes")) return Boolean.TRUE;
        if (o.startsWith("no")) return Boolean.FALSE;
        return null;
    }
}
