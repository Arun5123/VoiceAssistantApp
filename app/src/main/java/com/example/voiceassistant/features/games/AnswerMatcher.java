package com.example.voiceassistant.features.games;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a spoken quiz answer into an option index: a letter ("B", "option c", "bee"), a position
 * ("2", "the second one", Tamil "இரண்டு"), or the option text itself ("Mars").
 */
public final class AnswerMatcher {
    private AnswerMatcher() {}

    private static final String[][] LETTERS = {
            {"a", "ay", "eh", "ae", "ஏ", "எ"},
            {"b", "be", "bee", "bi", "பி"},
            {"c", "see", "sea", "si", "cee", "சி"},
            {"d", "dee", "de", "the d", "டி"},
    };
    private static final String[][] POSITIONS = {
            {"1", "one", "first", "ஒன்று", "ஒன்னு", "முதல்", "முதலாவது"},
            {"2", "two", "second", "இரண்டு", "ரெண்டு", "இரண்டாவது"},
            {"3", "three", "third", "மூன்று", "மூணு", "மூன்றாவது"},
            {"4", "four", "fourth", "நான்கு", "நாலு", "நான்காவது"},
    };
    /** "option b", "answer is c", "letter d", "number 2": an explicit choice beats everything. */
    private static final Pattern EXPLICIT = Pattern.compile(
            "\\b(?:option|options|answer is|answer|letter|number|choice|choose|pick|it's|its|it is|i say|i think it's|"
                    + "i'll go with|go with|my answer is)\\s+([a-d1-4]|one|two|three|four|first|second|third|fourth|"
                    + "ay|bee|be|see|sea|dee)\\b");
    private static final Pattern FILLER = Pattern.compile(
            "\\b(?:option|options|answer|is|it's|its|it|the|i|think|say|my|letter|number|choice|go|with|i'll|"
                    + "one|please|sir|ok|okay|maybe|probably|guess|final|lock|that|தான்|பதில்|விடை|ஆப்ஷன்)\\b");

    /**
     * @param reply    the reply as routed (English, lower-case)
     * @param original the reply as spoken (may be Tamil); may be null
     * @return 0..3, or -1 when it isn't a recognisable answer
     */
    public static int match(String reply, String original, String[] options) {
        int idx = matchOne(norm(reply), options);
        if (idx < 0 && original != null) idx = matchOne(norm(original), options);
        return idx;
    }

    /** Words that only decorate an answer ("option b", "I think it's Paris", "the second one"). */
    private static final Set<String> ANSWER_DECORATION = new HashSet<>(Arrays.asList(
            "option", "options", "answer", "is", "it's", "its", "it", "the", "i", "think", "say", "my", "letter",
            "number", "choice", "choose", "pick", "go", "with", "i'll", "please", "sir", "ok", "okay", "maybe",
            "probably", "guess", "final", "lock", "that", "of", "for", "a", "an",
            "தான்", "பதில்", "விடை", "ஆப்ஷன்", "ஆம்", "சரி"));

    /**
     * True only when the reply is an answer to this question and nothing else: a letter or a position ("b", "the second
     * one"), the option itself with only decoration around it ("I think it's Mars"), or a near miss on it. A sentence that
     * carries a command is never an answer, even when a word in it matches an option: "what's the gold rate today" must not
     * be graded against the option "Gold" (P27).
     */
    public static boolean isAnswerShaped(String reply, String[] options) {
        String n = norm(reply);
        if (n.isEmpty()) return false;
        int choice = matchOne(n, options);
        if (choice < 0) return false;
        if (looksLikeCommand(n)) return false;
        List<String> content = new ArrayList<>();
        for (String w : n.split("\\s+")) {
            if (w.isEmpty() || ANSWER_DECORATION.contains(w) || token(w) >= 0) continue;
            content.add(w);
        }
        // At most a short name or number: a longer sentence is a request, not a guess at an option.
        if (content.size() > 4) return false;
        // A letter or a position alone ("b", "the second one", "option three") already decided the choice.
        if (content.isEmpty()) return true;
        String option = norm(options[choice]);
        Integer number = SpokenNumbers.first(option);
        if (number != null) {
            // A number answer ("2", "two hundred and six"): every content word must belong to that number.
            if (!SpokenNumbers.all(n).contains(number)) return false;
            for (String w : content) {
                if (w.equals("and")) continue;
                if (SpokenNumbers.first(w) == null) return false;
            }
            return true;
        }
        for (String w : content) {
            if (option.contains(w)) continue;
            // One word that is a near miss on the option ("aryabhatta" for "Aryabhata") is still the answer.
            if (content.size() == 1 && similarity(w, option) >= 0.8) continue;
            return false;
        }
        return true;
    }

    private static int matchOne(String s, String[] options) {
        if (s.isEmpty()) return -1;
        boolean numericOptions = allNumeric(options);

        // 1. Explicit "option b" / "answer 2".
        Matcher ex = EXPLICIT.matcher(s);
        if (ex.find() && !(numericOptions && isOptionValue(ex.group(1), options))) {
            int i = token(ex.group(1));
            if (i >= 0) return i;
        }
        // 2. Option text, when exactly one option is named.
        int byText = -1;
        for (int i = 0; i < options.length; i++) {
            if (namesOption(s, options[i], numericOptions)) {
                if (byText >= 0) { byText = -2; break; }
                byText = i;
            }
        }
        if (byText == -2 && !numericOptions) {
            // Two options share a word ("Karikala Chola" / "Rajaraja Chola"): only a full name decides.
            byText = -1;
            for (int i = 0; i < options.length; i++) {
                if (containsWords(s, norm(options[i]))) {
                    if (byText >= 0) { byText = -2; break; }
                    byText = i;
                }
            }
        }
        if (byText >= 0) return byText;
        // 3. A bare letter or position: "b", "c please", "the second one", "இரண்டு".
        String rest = FILLER.matcher(" " + s + " ").replaceAll(" ")
                .replaceAll("(?:தான்|பதில்|விடை|ஆப்ஷன்)", " ").trim();
        if (rest.isEmpty() && s.matches(".*\\bone\\b.*")) rest = "one";
        rest = rest.replaceAll("\\s+", " ");
        if (!rest.contains(" ") && !numericOptions) {
            int i = token(rest);
            if (i >= 0) return i;
        }
        if (!rest.contains(" ") && numericOptions && rest.matches("[a-d]|ay|bee|be|see|sea|dee|ஏ|பி|சி|டி")) {
            return token(rest);
        }
        // 4. A near miss on the option text ("aryabhatta" for "Aryabhata").
        if (byText == -1) {
            double best = 0;
            int bestIdx = -1;
            for (int i = 0; i < options.length; i++) {
                double sim = similarity(rest.isEmpty() ? s : rest, norm(options[i]));
                if (sim > best) { best = sim; bestIdx = i; }
            }
            if (best >= 0.8) return bestIdx;
        }
        return -1;
    }

    private static boolean namesOption(String s, String option, boolean numeric) {
        String o = norm(option);
        if (o.isEmpty()) return false;
        if (numeric) {
            // "two hundred and six" / "206"
            Integer want = SpokenNumbers.first(o);
            for (int n : SpokenNumbers.all(s)) if (want != null && n == want) return true;
            return false;
        }
        if (containsWords(s, o)) return true;
        // "Nehru" for "Jawaharlal Nehru", "Bell" for "Alexander Graham Bell": a distinctive last word.
        String[] words = o.split(" ");
        String last = words[words.length - 1];
        if (words.length > 1 && last.length() >= 4 && !last.matches("temple|chola|city|river|desert|tahr|wall|whale|kural|first|second|third|fourth|shark")
                && containsWords(s, last)) return true;
        // Number words for spelled options ("Eight" vs "8").
        Integer n = SpokenNumbers.first(o);
        if (n != null && o.matches("[a-z]+")) {
            for (int m : SpokenNumbers.all(s)) if (m == n) return true;
        }
        return false;
    }

    private static boolean containsWords(String s, String phrase) {
        if (TextIs.ascii(phrase)) {
            return Pattern.compile("(?:^|\\s)" + Pattern.quote(phrase) + "(?:$|\\s)").matcher(s).find();
        }
        return s.contains(phrase);   // Tamil adds suffixes ("சென்னைதான்")
    }

    private static boolean isOptionValue(String t, String[] options) {
        for (String o : options) if (o.trim().equals(t)) return true;
        return false;
    }

    private static boolean allNumeric(String[] options) {
        for (String o : options) if (!o.trim().matches("\\d+")) return false;
        return true;
    }

    private static int token(String t) {
        for (int i = 0; i < 4; i++) {
            for (String l : LETTERS[i]) if (l.equals(t)) return i;
            for (String p : POSITIONS[i]) if (p.equals(t)) return i;
        }
        return -1;
    }

    static String norm(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT).replaceAll("[\\p{Punct}&&[^']]", " ").replaceAll("\\s+", " ").trim();
    }

    /** 1 - edit distance / longer length. */
    static double similarity(String a, String b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] t = prev; prev = cur; cur = t;
        }
        return 1.0 - (double) prev[b.length()] / Math.max(a.length(), b.length());
    }

    /** Keeps this class free of Android utils. */
    static final class TextIs {
        static boolean ascii(String s) {
            for (int i = 0; i < s.length(); i++) if (s.charAt(i) > 127) return false;
            return true;
        }
    }

    /** Whether the reply is a request to leave the game. */
    public static boolean isStop(String reply) {
        String s = norm(reply);
        return s.matches(".*\\b(?:stop|quit|exit|end|enough|cancel|finish|no more)\\b.*")
                || s.matches(".*(?:நிறுத்து|போதும்|முடி).*");
    }

    private static final Pattern COMMAND = Pattern.compile(
            "^(?:open|launch|call|dial|send|message|text|set|turn|switch|remind|search|google|navigate|play some|"
                    + "what time|what's the time|what is the time|what's the weather|what is the weather|weather|"
                    + "volume|increase|decrease|read my|check my|show me|take a|make a|note down|wake me)\\b");

    /** A short reply that is clearly a new command ("call amma", "what time is it"), not a game answer. */
    public static boolean looksLikeCommand(String reply) {
        return COMMAND.matcher(norm(reply)).find();
    }

    /** "skip", "pass", "I don't know", "next question". */
    public static boolean isSkip(String reply) {
        String s = norm(reply);
        return s.matches("^(?:skip|pass|next|next question|skip it|skip this|skip this one|i don't know|i dont know|"
                + "don't know|dont know|no idea|not sure|i'm not sure|i have no idea|give up|i give up)$")
                || s.matches(".*(?:தெரியாது|அடுத்த கேள்வி).*");
    }

    /** "repeat", "say that again", "what was the question". */
    public static boolean isRepeat(String reply) {
        String s = norm(reply);
        return s.matches(".*\\b(?:repeat|again|say that again|what was the question|read the options|options again|"
                + "pardon|come again)\\b.*") || s.matches(".*(?:மீண்டும்|திரும்ப).*");
    }
}
