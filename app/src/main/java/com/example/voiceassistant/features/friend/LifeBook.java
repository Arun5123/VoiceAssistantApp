package com.example.voiceassistant.features.friend;

import com.example.voiceassistant.utils.JarvisClock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The user's coming-up list: add, find what to ask about now, forget. Pure; stored as lines. */
final class LifeBook {
    static final int MAX = 30;
    /** The evening tick (follow-ups): before the 9 PM diary check-in. */
    static final int EVENING_HOUR = 19, EVENING_MINUTE = 10;
    /** An ongoing worry (someone in hospital) is asked about at most this many times. */
    static final int MAX_ASKS_SICK = 3;
    static final int MAX_ASKS = 1;

    private final List<LifeEvent> events = new ArrayList<>();

    List<LifeEvent> all() {
        return events;
    }

    /** Adds the event unless the same thing is already kept (same kind, person and date); returns the kept one. */
    LifeEvent add(LifeEvent e) {
        for (LifeEvent old : events) {
            if (old.kind == e.kind && old.person.equals(e.person) && (old.date.equals(e.date) || e.kind == LifeEvent.Kind.SICK)) return old;
        }
        events.add(e);
        while (events.size() > MAX) events.remove(0);
        return e;
    }

    /** The next thing to ask about: its time has come and it hasn't been asked too often. Earliest first. */
    LifeEvent due(long now) {
        LifeEvent best = null;
        for (LifeEvent e : events) {
            int max = e.kind == LifeEvent.Kind.SICK ? MAX_ASKS_SICK : MAX_ASKS;
            if (e.asks >= max || e.followAt > now) continue;
            if (best == null || e.followAt < best.followAt) best = e;
        }
        return best;
    }

    /** Things happening today that still deserve a "good luck". */
    List<LifeEvent> luckToday(LocalDate today) {
        List<LifeEvent> out = new ArrayList<>();
        for (LifeEvent e : events) {
            if (!e.lucked && e.date.equals(today.toString()) && LifeEvents.wantsLuck(e.kind)) out.add(e);
        }
        return out;
    }

    /** Marks it asked; ongoing worries come back in two days, the rest are done. */
    void asked(LifeEvent e, long now) {
        e.asks++;
        if (e.kind == LifeEvent.Kind.SICK) e.followAt = now + 2L * 86_400_000L;
    }

    /** Things still to come in the next {@code days}, soonest first (ongoing ones last). */
    List<LifeEvent> upcoming(LocalDate today, int days) {
        List<LifeEvent> out = new ArrayList<>();
        for (LifeEvent e : events) {
            if (e.date.isEmpty()) {
                if (e.kind == LifeEvent.Kind.SICK && e.asks < MAX_ASKS_SICK) out.add(e);
                continue;
            }
            LocalDate d = LocalDate.parse(e.date);
            if (!d.isBefore(today) && !d.isAfter(today.plusDays(days))) out.add(e);
        }
        out.sort((a, b) -> a.date.compareTo(b.date));
        return out;
    }

    private static final java.util.Set<String> FILLER = new java.util.HashSet<>(java.util.Arrays.asList("my", "the", "our", "a", "an", "about", "all", "any",
            "of", "on", "in", "at", "for", "to", "tomorrow", "today", "tonight", "yesterday", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday",
            "sunday", "next", "this", "coming", "week", "weekend", "morning", "evening", "from", "starting", "your", "thing", "stuff", "that", "it"));

    /** The words that identify an event in what the user said: "the release tomorrow" -> [release]. */
    static java.util.List<String> keyWords(String phrase) {
        java.util.List<String> out = new java.util.ArrayList<>();
        String p = phrase == null ? "" : phrase.toLowerCase(Locale.ROOT).replaceAll("[^a-z' -]", " ");
        for (String t : p.split("[\\s-]+")) {
            t = t.replaceAll("'s$", "");
            if (t.isEmpty() || FILLER.contains(t)) continue;
            out.add(t.length() > 3 ? t.replaceAll("(?:es|s)$", "") : t);
        }
        return out;
    }

    /**
     * Forgets the events the words are about ("interview", "the release tomorrow", "my mother", "gym"): an event goes when
     * every key word of the phrase is in what Jarvis kept (its text, kind or person). An empty phrase forgets everything.
     */
    int forget(String phrase) {
        String raw = phrase == null ? "" : phrase.toLowerCase(Locale.ROOT).trim();
        java.util.List<String> words = keyWords(raw);
        if (raw.isEmpty()) {
            int all = events.size();
            events.clear();
            return all;
        }
        if (words.isEmpty()) return 0;
        int n = 0;
        for (int i = events.size() - 1; i >= 0; i--) {
            LifeEvent e = events.get(i);
            String hay = (e.en + " " + e.kind.name() + " " + e.person).toLowerCase(Locale.ROOT).replace('_', ' ')
                    + (e.kind == LifeEvent.Kind.SICK ? " hospital sick ill health" : "") + (e.kind == LifeEvent.Kind.START ? " starting" : "");
            boolean all = true;
            for (String w : words) {
                if (!hay.contains(w)) {
                    all = false;
                    break;
                }
            }
            if (all) {
                events.remove(i);
                n++;
            }
        }
        return n;
    }

    /** Drops what is long over: asked, or a fortnight past its date. */
    void prune(long now) {
        long cut = now - 14L * 86_400_000L;
        events.removeIf(e -> e.followAt < cut);
    }

    /** The first ongoing sickness of this person (for "she is better now"), or null. */
    LifeEvent sick(String person) {
        for (LifeEvent e : events) if (e.kind == LifeEvent.Kind.SICK && (person == null || e.person.equals(person))) return e;
        return null;
    }

    String encode() {
        StringBuilder sb = new StringBuilder();
        for (LifeEvent e : events) sb.append(e.encode()).append('\n');
        return sb.toString();
    }

    static LifeBook decode(String text) {
        LifeBook b = new LifeBook();
        if (text == null) return b;
        for (String line : text.split("\n")) {
            if (line.isEmpty()) continue;
            LifeEvent e = LifeEvent.decode(line);
            if (e != null) b.events.add(e);
        }
        return b;
    }

    /** 19:10 on the given day: when a follow-up for that day is due (the evening tick). */
    static long eveningOf(LocalDate day) {
        return day.atTime(EVENING_HOUR, EVENING_MINUTE).atZone(JarvisClock.IST).toInstant().toEpochMilli();
    }
}
