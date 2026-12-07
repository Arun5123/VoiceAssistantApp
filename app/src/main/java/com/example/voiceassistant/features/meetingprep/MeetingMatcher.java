package com.example.voiceassistant.features.meetingprep;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Finds the recent messages and emails that belong to a meeting: sent by one of the attendees,
 * naming one, or mentioning the meeting's subject ("Budget review" -> "budget"). Pure Java.
 */
public final class MeetingMatcher {
    private MeetingMatcher() {}

    /** A calendar event about to start. */
    public static final class Meeting {
        public final long id;
        public final String title;
        public final long start;
        public final String location;
        /** Attendees' display names (the user left out), e.g. "Ravi Kumar". */
        public final List<String> attendees;

        public Meeting(long id, String title, long start, String location, List<String> attendees) {
            this.id = id;
            this.title = title == null ? "" : title.trim();
            this.start = start;
            this.location = location == null ? "" : location.trim();
            this.attendees = attendees == null ? new ArrayList<>() : attendees;
        }
    }

    /** One recent message, email notification or caller's reply. */
    public static final class Item {
        public final String app;     // "WhatsApp", "Gmail"
        public final String sender;
        public final String text;
        public final long time;
        public final boolean email;

        public Item(String app, String sender, String text, long time, boolean email) {
            this.app = app == null ? "" : app.trim();
            this.sender = sender == null ? "" : sender.trim();
            this.text = text == null ? "" : text.trim();
            this.time = time;
            this.email = email;
        }
    }

    /** A related item and how strongly it matched. */
    public static final class Hit {
        public final Item item;
        public final int score;
        /** The attendee it came from, or "" when it only matched the subject. */
        public final String person;

        Hit(Item item, int score, String person) {
            this.item = item;
            this.score = score;
            this.person = person;
        }
    }

    /** Words in titles that say nothing about the subject. */
    private static final Set<String> GENERIC = new HashSet<>(Arrays.asList(
            "meeting", "meet", "call", "sync", "catch", "catchup", "weekly", "daily", "monthly", "review", "discussion",
            "discuss", "team", "with", "update", "updates", "standup", "stand", "chat", "session", "the", "and", "for",
            "about", "project", "regarding", "re", "invite", "invitation", "online", "zoom", "teams", "google", "meet",
            "connect", "quick", "follow", "followup", "this", "that", "from", "our", "your", "plan", "planning", "status",
            "today", "tomorrow", "morning", "evening", "lunch", "work", "office", "time", "check", "new", "one", "all",
            "hands", "event", "reminder", "busy", "hold", "tentative", "slot", "call:", "via", "between"));
    private static final Pattern SPLIT = Pattern.compile("[^\\p{L}\\p{M}\\p{N}]+");

    /** Lower-case name words (3+ letters) of the attendees, without the owner's own name. */
    public static Set<String> nameWords(List<String> attendees, String ownerName) {
        Set<String> owner = words(ownerName);
        Set<String> out = new LinkedHashSet<>();
        for (String a : attendees) {
            for (String w : words(a)) {
                if (w.length() >= 3 && !owner.contains(w) && !GENERIC.contains(w)) out.add(w);
            }
        }
        return out;
    }

    /** The title's subject words (4+ letters, not generic, not an attendee's name). */
    public static Set<String> subjectWords(String title, Set<String> names) {
        Set<String> out = new LinkedHashSet<>();
        for (String w : words(title)) {
            if (w.length() >= 4 && !GENERIC.contains(w) && !names.contains(w) && !w.matches("\\d+")) out.add(w);
        }
        return out;
    }

    /**
     * The related items, best first (then newest), at most {@code max}; the user's own and
     * duplicate texts are left out.
     */
    public static List<Hit> related(Meeting m, List<Item> items, String ownerName, int max) {
        Set<String> names = nameWords(m.attendees, ownerName);
        // Names written in the title ("Call with Ravi") count as people too.
        Set<String> titleNames = new LinkedHashSet<>();
        Set<String> owner = words(ownerName);
        for (String w : words(m.title)) if (looksLikeName(m.title, w) && !owner.contains(w) && !GENERIC.contains(w)) titleNames.add(w);
        Set<String> people = new LinkedHashSet<>(names);
        people.addAll(titleNames);
        Set<String> subject = subjectWords(m.title, people);
        List<Hit> hits = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Item it : items) {
            if (it.text.isEmpty() || it.sender.equalsIgnoreCase("you") || it.sender.equalsIgnoreCase("jarvis")) continue;
            Set<String> from = words(it.sender);
            Set<String> said = words(it.text);
            int score = 0;
            String person = "";
            for (String p : people) {
                if (from.contains(p)) {
                    score += 3;
                    person = it.sender;
                    break;
                }
            }
            if (person.isEmpty()) {
                for (String p : people) {
                    if (said.contains(p)) {
                        score += 2;
                        break;
                    }
                }
            }
            int topical = 0;
            for (String s : subject) if (said.contains(s) || from.contains(s)) topical++;
            // A one-word subject ("Budget review" -> budget) matched in full is as good as two words.
            score += !subject.isEmpty() && topical == subject.size() ? 2 : Math.min(2, topical);
            if (score < 2) continue;
            String key = it.text.toLowerCase(Locale.ROOT);
            if (!seen.add(key)) continue;
            hits.add(new Hit(it, score, person));
        }
        hits.sort((a, b) -> a.score != b.score ? Integer.compare(b.score, a.score) : Long.compare(b.item.time, a.item.time));
        return hits.size() > max ? new ArrayList<>(hits.subList(0, max)) : hits;
    }

    /** A capitalised word in the title after "with" or "and" ("Lunch with Ravi and Priya"). */
    static boolean looksLikeName(String title, String lowerWord) {
        java.util.regex.Matcher m = Pattern.compile("\\b(?:with|and|&|w/)\\s+(\\p{Lu}[\\p{L}]+)").matcher(title == null ? "" : title);
        while (m.find()) if (m.group(1).toLowerCase(Locale.ROOT).equals(lowerWord)) return true;
        return false;
    }

    static Set<String> words(String text) {
        Set<String> out = new LinkedHashSet<>();
        if (text == null) return out;
        for (String w : SPLIT.split(text.toLowerCase(Locale.ROOT))) if (!w.isEmpty()) out.add(w);
        return out;
    }

    /** "ravi.kumar@x.com" -> "Ravi Kumar", for attendees without a display name. */
    public static String nameFromEmail(String email) {
        if (email == null) return "";
        int at = email.indexOf('@');
        String local = at > 0 ? email.substring(0, at) : email;
        StringBuilder sb = new StringBuilder();
        for (String w : local.split("[._\\-+]+")) {
            String letters = w.replaceAll("\\d", "");
            if (letters.length() < 2) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(letters.charAt(0))).append(letters.substring(1).toLowerCase(Locale.ROOT));
        }
        return sb.toString();
    }
}
