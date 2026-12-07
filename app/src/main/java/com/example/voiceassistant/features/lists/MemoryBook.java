package com.example.voiceassistant.features.lists;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.HashMap;

/** Remembered facts ("my locker number is 4521"), oldest first. Pure Java; persisted by MemoryStore. */
public final class MemoryBook {
    public static final int MAX_FACTS = 200;
    /** A remembered sentence, as the user said it (first person, English). */
    public static final class Fact {
        public final String text;
        public final long at;

        public Fact(String text, long at) {
            this.text = text;
            this.at = at;
        }
    }

    private final List<Fact> facts = new ArrayList<>();

    public List<Fact> all() {
        return facts;
    }

    public boolean isEmpty() {
        return facts.isEmpty();
    }

    /**
     * Stores the fact, replacing an older one about the same thing ("my car is parked ..." twice).
     * Returns the replaced fact's text, or null.
     */
    public String add(String text, long at) {
        String clean = cleanFact(text);
        if (clean.isEmpty()) return null;
        List<String> subject = TextSim.keywords(subject(clean));
        String replaced = null;
        for (int i = facts.size() - 1; i >= 0; i--) {
            Fact f = facts.get(i);
            boolean same = f.text.equalsIgnoreCase(clean)
                    || (!subject.isEmpty() && subject.equals(TextSim.keywords(subject(f.text))));
            if (same) {
                replaced = f.text;
                facts.remove(i);
            }
        }
        facts.add(new Fact(clean, at));
        while (facts.size() > MAX_FACTS) facts.remove(0);
        return replaced;
    }

    /** Index of the fact best answering the question, or -1 when none scores at least minScore. */
    public int best(String question, float minScore) {
        return best(question, minScore, 0f);
    }

    /**
     * Like {@link #best(String, float)}, but the question must also cover at least
     * {@code minSubject} of the fact's subject, so "what is my name" isn't answered with
     * "my wife's name is Priya" (subject "wife name", only half covered).
     */
    public int best(String question, float minScore, float minSubject) {
        List<String> q = TextSim.keywords(question);
        if (q.isEmpty()) return -1;
        int best = -1;
        float bestScore = 0f;
        for (int i = 0; i < facts.size(); i++) {
            List<String> fk = TextSim.keywords(facts.get(i).text);
            float s = TextSim.overlap(q, fk);
            if (s < minScore) continue;
            List<String> subj = TextSim.keywords(subject(facts.get(i).text));
            if (minSubject > 0f && !subj.isEmpty() && TextSim.overlap(subj, q) < minSubject) continue;
            // Tie-breaks: how much of the fact's subject the question covers, then recency.
            float total = s + 0.1f * TextSim.overlap(subj, q) + i * 1e-5f;
            if (total > bestScore) {
                bestScore = total;
                best = i;
            }
        }
        return best;
    }

    /** Facts mentioning any keyword of the topic, newest first. */
    public List<Fact> about(String topic) {
        List<String> q = TextSim.keywords(topic);
        List<Fact> out = new ArrayList<>();
        for (int i = facts.size() - 1; i >= 0; i--) {
            if (q.isEmpty() || TextSim.overlap(q, TextSim.keywords(facts.get(i).text)) > 0f) out.add(facts.get(i));
        }
        return out;
    }

    public Fact remove(int index) {
        return facts.remove(index);
    }

    public void clear() {
        facts.clear();
    }

    /** What the sentence is about: the words before the first "is/are/was" (or the "I parked" verb). */
    public static String subject(String fact) {
        String f = fact.toLowerCase(Locale.ROOT);
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("^(.+?)\\s+(?:is|are|was|were|=|equals|means|lives|stays|works)\\b").matcher(f);
        if (m.find()) return m.group(1);
        m = java.util.regex.Pattern.compile("^((?:i|we) (?:parked|kept|put|left|keep|hid|stored)(?: (?:my|the|our) [\\p{L}\\p{N}']+)?)\\b")
                .matcher(f);
        if (m.find()) return m.group(1);
        return f;
    }

    static String cleanFact(String text) {
        if (text == null) return "";
        return text.trim().replaceAll("\\s+", " ").replaceAll("[.!]+$", "");
    }

    private static final Map<String, String> SWAP = new HashMap<>();

    static {
        SWAP.put("i", "you");
        SWAP.put("me", "you");
        SWAP.put("my", "your");
        SWAP.put("mine", "yours");
        SWAP.put("myself", "yourself");
        SWAP.put("i'm", "you're");
        SWAP.put("im", "you're");
        SWAP.put("i've", "you've");
        SWAP.put("ive", "you've");
        SWAP.put("i'll", "you'll");
        SWAP.put("i'd", "you'd");
        SWAP.put("we", "you");
        SWAP.put("our", "your");
        SWAP.put("ours", "yours");
        SWAP.put("us", "you");
    }

    /** "my car is parked on level 2" -> "Your car is parked on level 2"; "I am" -> "You are". */
    public static String secondPerson(String fact) {
        String[] words = cleanFact(fact).split(" ");
        StringBuilder sb = new StringBuilder();
        String prev = "";
        for (String w : words) {
            String lw = w.toLowerCase(Locale.ROOT);
            String out;
            if (lw.equals("am") && (prev.equals("i") || prev.equals("you"))) out = "are";
            else if (lw.equals("was") && prev.equals("i")) out = "were";
            else out = SWAP.getOrDefault(lw, w);
            if (sb.length() > 0) sb.append(' ');
            sb.append(out);
            prev = lw;
        }
        String s = sb.toString();
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
