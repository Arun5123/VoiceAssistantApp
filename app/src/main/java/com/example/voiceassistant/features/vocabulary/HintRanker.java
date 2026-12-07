package com.example.voiceassistant.features.vocabulary;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Collects candidate phrases for the speech recogniser from many sources, cleans them, drops
 * duplicates ("Ravi", "ravi", "Ravi." are one phrase, keeping the best weight) and returns the
 * best ones. Pure Java so the ranking is unit-tested without Android.
 */
final class HintRanker {
    /** How many phrases the recogniser gets. */
    static final int MAX = 200;

    // Weights per source: higher comes first. Ties keep the order phrases were added.
    static final int CUSTOM = 100;
    static final int WAKE_WORD = 95;
    static final int OWNER = 90;
    static final int NICKNAME = 80;
    static final int FAVOURITE = 70;
    static final int LIST = 60;
    static final int PLACE = 60;
    static final int CONTACT = 50;
    static final int APP = 40;
    /** A first name ranks a little below the full name it came from. */
    static final int FIRST_NAME_PENALTY = 5;
    /** Most extra weight a contact gets for being called often. */
    static final int MAX_CALL_BONUS = 20;

    private static final int MAX_CHARS = 40;
    private static final int MAX_WORDS = 5;
    /** Emoji, symbols and brackets become spaces; letters (any script), marks, digits and ' . - & stay. */
    private static final Pattern JUNK = Pattern.compile("[^\\p{L}\\p{M}\\p{N}'.&\\- ]+|[\\uFE00-\\uFE0F\\u20E3]+");
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern EDGE = Pattern.compile("^[\\s'.&\\-]+|[\\s'.&\\-]+$");
    private static final Pattern LETTER = Pattern.compile("\\p{L}");
    private static final Pattern DIGIT = Pattern.compile("\\p{N}");
    /** Titles in front of a contact name. */
    private static final java.util.Set<String> TITLES = new java.util.HashSet<>(java.util.Arrays.asList(
            "dr", "mr", "mrs", "ms", "miss", "mx", "prof", "smt", "er", "adv", "capt", "col", "rev", "sir", "madam"));

    private static final class Candidate {
        final String text;
        final int order;
        int weight;

        Candidate(String text, int weight, int order) {
            this.text = text;
            this.weight = weight;
            this.order = order;
        }
    }

    private final Map<String, Candidate> byKey = new LinkedHashMap<>();
    private int added;

    /** Adds a phrase; false when it was junk (too long, no letters, a number or an email). */
    boolean add(String phrase, int weight) {
        String text = clean(phrase);
        if (text == null) return false;
        String key = key(text);
        Candidate existing = byKey.get(key);
        if (existing == null) {
            byKey.put(key, new Candidate(text, weight, added++));
        } else if (weight > existing.weight) {
            existing.weight = weight;
        }
        return true;
    }

    /** Adds a contact's full name and, a little lower, the first real name in it ("K. Arun Kumar" gives "Arun"). */
    void addPerson(String name, int weight) {
        if (!add(name, weight)) return;
        String first = firstName(clean(name));
        if (first != null) add(first, weight - FIRST_NAME_PENALTY);
    }

    /** Extra weight for a contact called {@code calls} times recently. */
    static int callBonus(int calls) {
        return Math.max(0, Math.min(MAX_CALL_BONUS, calls * 2));
    }

    int size() {
        return byKey.size();
    }

    /** The best {@code max} phrases: highest weight first, then in the order they were added. */
    List<String> top(int max) {
        List<Candidate> all = new ArrayList<>(byKey.values());
        Collections.sort(all, (a, b) -> a.weight != b.weight ? Integer.compare(b.weight, a.weight) : Integer.compare(a.order, b.order));
        List<String> out = new ArrayList<>();
        for (Candidate c : all) {
            if (out.size() >= max) break;
            out.add(c.text);
        }
        return out;
    }

    /** The phrase tidied for the recogniser, or null when it isn't worth giving. */
    static String clean(String phrase) {
        if (phrase == null) return null;
        if (phrase.contains("@") || phrase.contains("://")) return null;
        String s = JUNK.matcher(phrase).replaceAll(" ");
        s = SPACES.matcher(s).replaceAll(" ");
        s = EDGE.matcher(s).replaceAll("");
        if (s.length() < 2 || s.length() > MAX_CHARS) return null;
        if (!LETTER.matcher(s).find()) return null;
        if (s.split(" ").length > MAX_WORDS) return null;
        // "9876543210 Office" or "+91 98765": mostly a number, not something anyone says.
        int digits = 0;
        for (int i = 0; i < s.length(); i++) if (Character.isDigit(s.charAt(i))) digits++;
        if (digits > 4 && digits * 2 >= s.length() - countSpaces(s)) return null;
        return s;
    }

    /** The comparison key: case, dots and dashes don't matter. */
    static String key(String text) {
        String k = text.toLowerCase(Locale.ROOT).replace('.', ' ').replace('-', ' ');
        return SPACES.matcher(k).replaceAll(" ").trim();
    }

    /** The first word that isn't an initial or a number, when the name has more than one word. */
    static String firstName(String cleaned) {
        if (cleaned == null) return null;
        String[] words = cleaned.split(" ");
        if (words.length < 2) return null;
        for (String w : words) {
            String bare = w.replace(".", "");
            if (bare.length() < 2 || DIGIT.matcher(bare).find()) continue;
            if (bare.length() == 2 && bare.equals(bare.toUpperCase(Locale.ROOT)) && !bare.equals(bare.toLowerCase(Locale.ROOT))) continue; // "KR"
            if (TITLES.contains(bare.toLowerCase(Locale.ROOT))) continue; // "Dr. Ravi" gives "Ravi", not "Dr"
            return bare;
        }
        return null;
    }

    private static int countSpaces(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == ' ') n++;
        return n;
    }
}
