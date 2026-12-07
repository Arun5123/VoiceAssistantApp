package com.example.voiceassistant.features.understand;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Slot-aware matching of a sentence against the known templates. Words are compared by concept (near-synonyms and plural
 * forms meet), numbers and times are lifted out into their slots first, and what is left over after the known words fill the
 * name / company / thing slots. The score is the F1 of matched against expected words, so a short template cannot swallow a
 * long unrelated sentence, and a long sentence cannot borrow a short template.
 */
final class IntentMatcher {
    private IntentMatcher() {}

    /** At or above this a read-only match runs at once. */
    static final double RUN = 0.86;
    /** At or above this the match is offered as "Did you mean ...?". */
    static final double ASK = 0.72;

    static final class Match {
        final Template template;
        final double score;
        final String command;
        /** What each open part of the template was filled with (name, company, time ...). */
        final Map<String, String> values;

        Match(Template template, double score, String command, Map<String, String> values) {
            this.template = template;
            this.score = score;
            this.command = command;
            this.values = values;
        }
    }

    private static final Set<String> TIME_UNITS = new HashSet<>(java.util.Arrays.asList(
            "am", "pm", "minute", "minutes", "min", "mins", "hour", "hours", "hr", "hrs", "second", "seconds", "sec", "secs", "day", "days", "week", "weeks", "month", "months"));

    private static final Map<String, Integer> CAPACITY = new LinkedHashMap<>();

    static {
        CAPACITY.put("name", 3);
        CAPACITY.put("co", 3);
        CAPACITY.put("thing", 5);
        CAPACITY.put("place", 4);
        CAPACITY.put("text", 18);
    }

    /** Candidates for a sentence, best first; {@code usable} says whether a filled command is something the app can really answer. */
    static List<Match> match(String sentence, Predicate<Template> usable, Predicate<String> knownCompany) {
        List<String> words = Lexicon.words(sentence);
        List<Match> out = new ArrayList<>();
        if (words.isEmpty() || words.size() > 30) return out;
        for (Template t : Templates.ALL) {
            Match best = null;
            for (Template.Variant v : t.variants) {
                Match m = score(t, v, words, knownCompany);
                if (m != null && (best == null || m.score > best.score)) best = m;
            }
            if (best != null && (usable == null || usable.test(t))) out.add(best);
        }
        out.sort((a, b) -> Double.compare(b.score, a.score));
        return out;
    }

    private static Match score(Template t, Template.Variant v, List<String> words, Predicate<String> knownCompany) {
        int n = words.size();
        boolean[] used = new boolean[n];
        Map<String, String> values = new LinkedHashMap<>();
        // ---- numbers and times first
        for (String slot : v.slots) {
            if (slot.equals("pct")) {
                int i = find(words, used, (w, k) -> Lexicon.isNumber(w) && k + 1 < n && words.get(k + 1).equals("percent"));
                if (i < 0) return null;
                values.put("pct", words.get(i));
                used[i] = true;
            } else if (slot.equals("yrs")) {
                int i = find(words, used, (w, k) -> Lexicon.isNumber(w) && k + 1 < n && words.get(k + 1).startsWith("year"));
                if (i < 0) return null;
                values.put("yrs", words.get(i));
                used[i] = true;
            } else if (slot.equals("time")) {
                int i = find(words, used, (w, k) -> Lexicon.isNumber(w) && k + 1 < n && TIME_UNITS.contains(words.get(k + 1)));
                if (i >= 0) {
                    values.put("time", words.get(i) + " " + words.get(i + 1));
                    used[i] = true;
                    used[i + 1] = true;
                } else {
                    i = find(words, used, (w, k) -> w.matches("\\d{1,2}(:\\d{2})?"));
                    if (i < 0) return null;
                    String part = "";
                    for (int k = i + 1; k < Math.min(n, i + 4); k++) {
                        String w = words.get(k);
                        if (w.equals("morning")) part = " am";
                        else if (w.equals("evening") || w.equals("night") || w.equals("afternoon")) part = " pm";
                    }
                    values.put("time", words.get(i) + part);
                    used[i] = true;
                }
            }
        }
        List<String> numeric = new ArrayList<>();
        for (String slot : v.slots) if (slot.equals("num") || slot.equals("amt")) numeric.add(slot);
        if (!numeric.isEmpty()) {
            List<Integer> rem = new ArrayList<>();
            for (int i = 0; i < n; i++) if (!used[i] && Lexicon.isNumber(words.get(i))) rem.add(i);
            if (rem.size() < numeric.size()) return null;
            for (int k = 0; k < numeric.size(); k++) {
                values.put(numeric.get(k), words.get(rem.get(k)));
                used[rem.get(k)] = true;
            }
        }
        // ---- known words
        double matched = 0;
        double strong = 0;
        double extra = 0;
        List<Integer> contentIdx = new ArrayList<>();
        List<String> concepts = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if (used[i] || Lexicon.weight(words.get(i)) <= 0) continue;
            contentIdx.add(i);
            concepts.add(Lexicon.concept(words.get(i)));
        }
        boolean hasTextSlot = false;
        for (String slot : v.slots) if (CAPACITY.containsKey(slot)) hasTextSlot = true;
        boolean[] taken = new boolean[concepts.size()];
        boolean[] matchedAt = new boolean[n];
        int[] firstStrong = {Integer.MAX_VALUE};
        for (Template.Tok tok : v.tokens) {
            int found = -1;
            for (int k = 0; k < concepts.size() && found < 0; k++) {
                if (!taken[k] && Lexicon.similar(tok.concept, concepts.get(k))) found = k;
            }
            if (found >= 0) {
                taken[found] = true;
                matchedAt[contentIdx.get(found)] = true;
                if (tok.weight >= 1.0 && contentIdx.get(found) < firstStrong[0]) firstStrong[0] = contentIdx.get(found);
                matched += tok.weight;
                if (tok.weight >= 1.0) strong += tok.weight;
            } else if (tok.required || (hasTextSlot && tok.weight >= 1.0)) {
                // With a free part in the request, every real word of the pattern must be there; otherwise the free part swallows anything.
                return null;
            }
        }
        // ---- what is left fills the text slots, in the order the variant names them
        List<String> textSlots = new ArrayList<>();
        for (String slot : v.slots) if (CAPACITY.containsKey(slot)) textSlots.add(slot);
        List<Integer> leftover = new ArrayList<>();
        for (int k = 0; k < concepts.size(); k++) if (!taken[k]) leftover.add(contentIdx.get(k));
        if (textSlots.isEmpty()) {
            for (int idx : leftover) extra += Lexicon.weight(words.get(idx));
        } else {
            if (leftover.size() < textSlots.size()) return null;
            // With two free parts ("message <who> <what>") the verb has to come first, or "check if this message is a scam" reads as a message to "check".
            if (textSlots.size() >= 2 && !v.text.startsWith("{") && leftover.get(0) < firstStrong[0]) return null;
            int from = 0;
            int prevEnd = -1;
            for (int s = 0; s < textSlots.size(); s++) {
                String slot = textSlots.get(s);
                boolean lastSlot = s == textSlots.size() - 1;
                int first = leftover.get(from);
                int last = lastSlot ? leftover.get(leftover.size() - 1) : first;
                int count = 0;
                for (int idx : leftover) if (idx >= first && idx <= last) count++;
                if (count > CAPACITY.get(slot)) return null;
                if (!slot.equals("text")) {
                    // A name, company or place is one unbroken run of plain words: no gaps of little words, no numbers.
                    for (int k = first; k <= last; k++) {
                        if (Lexicon.weight(words.get(k)) < 1.0) return null;
                        if (!slot.equals("thing") && (!leftover.contains(k) || Lexicon.isNumber(words.get(k)))) return null;
                    }
                }
                if (!slot.equals("text")) {
                    // The free part never contains the pattern's own words ("best way to spend the weekend" is not a thing spent on).
                    for (int k = first; k <= last; k++) {
                        String concept = Lexicon.concept(words.get(k));
                        for (Template.Tok tok : v.tokens) if (tok.weight >= 1.0 && tok.concept.equals(concept)) return null;
                    }
                }
                if (slot.equals("name") && first > 0 && words.get(first - 1).equals("of")) return null;
                int start = first;
                // "my wife", "the family": keep the determiner that sits just before the first word.
                if (start > 0 && !used[start - 1] && slot.equals("name")
                        && (words.get(start - 1).equals("my") || words.get(start - 1).equals("the"))) start--;
                if (slot.equals("text")) {
                    // Dictated words keep their little words ("i will be late"), without the joining "that".
                    while (start > prevEnd + 1 && !used[start - 1] && !matchedAt[start - 1] && Lexicon.weight(words.get(start - 1)) == 0) start--;
                    if (words.get(start).equals("that") && start < last) start++;
                }
                prevEnd = last;
                values.put(slot, String.join(" ", words.subList(start, last + 1)));
                from += count;
            }
            if (values.containsKey("co") && knownCompany != null && !knownCompany.test(values.get("co"))) return null;
        }
        double precision = matched + extra == 0 ? 0 : matched / (matched + extra);
        double recall = v.weight == 0 ? 0 : matched / v.weight;
        boolean hasNumber = false;
        for (String slot : v.slots) if (slot.equals("time") || slot.equals("num") || slot.equals("amt") || slot.equals("pct") || slot.equals("yrs")) hasNumber = true;
        // Question words and verbs of asking alone never anchor a match; a request with two free parts (who, what) needs one real word.
        double needed = hasNumber || textSlots.size() >= 2 ? 0.95 : 1.4;
        if (precision + recall == 0 || matched < needed || strong < 0.95) return null;
        double f1 = 2 * precision * recall / (precision + recall) * whFactor(words, v);
        String command = t.fill(values);
        if (command == null) return null;
        return new Match(t, f1, command, values);
    }

    private static final Map<String, String> WH = new LinkedHashMap<>();

    static {
        WH.put("what", "what");
        WH.put("which", "what");
        WH.put("how", "how");
        WH.put("when", "when");
        WH.put("where", "where");
        WH.put("who", "who");
        WH.put("whom", "who");
        WH.put("why", "why");
    }

    /** "what is the stock market" (a definition) is not "how is the market" (a status): a different question word costs score. */
    private static boolean howTo(List<String> words) {
        for (int i = 0; i + 1 < words.size(); i++) {
            if (words.get(i).equals("how") && java.util.Arrays.asList("to", "do", "can", "should", "would", "could", "does").contains(words.get(i + 1))) return true;
        }
        return false;
    }

    private static double whFactor(List<String> words, Template.Variant v) {
        // "how to spend money wisely" is a how-to question for the web, not "how much did I spend on ...".
        if (howTo(words) != howTo(Lexicon.words(v.text))) return 0.6;
        String in = null;
        for (String w : words) if (WH.containsKey(w)) { in = WH.get(w); break; }
        String of = null;
        for (String t : v.text.toLowerCase(java.util.Locale.ROOT).split("\\s+")) if (WH.containsKey(t)) { of = WH.get(t); break; }
        if (in != null && of != null) return in.equals(of) ? 1.0 : 0.8;
        if (in != null && !in.equals("how")) return 0.8;
        if (of != null) return 0.93;
        return 1.0;
    }

    private interface At {
        boolean test(String word, int index);
    }

    private static int find(List<String> words, boolean[] used, At at) {
        for (int i = 0; i < words.size(); i++) if (!used[i] && at.test(words.get(i), i)) return i;
        return -1;
    }
}
