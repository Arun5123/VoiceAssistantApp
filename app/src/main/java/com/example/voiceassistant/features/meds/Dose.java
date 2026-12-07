package com.example.voiceassistant.features.meds;

import java.util.Locale;

/**
 * One daily dose: a medicine at a time of day ("BP tablet at 8 AM"). A medicine taken twice a day
 * is two doses with the same name. {@code since} is when it was added, so days before it don't
 * count as missed.
 */
final class Dose {
    final int id;
    final String name;
    final int hour;
    final int minute;
    final long since;

    Dose(int id, String name, int hour, int minute, long since) {
        this.id = id;
        this.name = name;
        this.hour = hour;
        this.minute = minute;
        this.since = since;
    }

    /** Minutes after midnight, for sorting. */
    int clock() {
        return hour * 60 + minute;
    }

    /** "BP tablet", "vitamin D", "vitamin D3": short words and words with digits in capitals. */
    String display() {
        return display(name);
    }

    static String display(String name) {
        StringBuilder sb = new StringBuilder();
        for (String w : name.trim().split("\\s+")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            boolean upper = w.length() <= 2 && !w.matches("(?i)of|to|in|on|at|my|an|a") || w.matches(".*\\d.*");
            sb.append(upper ? w.toUpperCase(Locale.ROOT) : w);
        }
        return sb.toString();
    }

    String speak(boolean tamil) {
        return tamil ? MedsTime.speakTa(hour, minute) : MedsTime.speak(hour, minute);
    }
}
