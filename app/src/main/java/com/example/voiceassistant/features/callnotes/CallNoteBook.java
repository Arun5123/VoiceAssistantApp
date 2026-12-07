package com.example.voiceassistant.features.callnotes;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Finding call notes by person and saying them. Pure Java. */
final class CallNoteBook {
    private CallNoteBook() {}

    /** How many notes one answer reads out. */
    static final int READ_MAX = 3;

    /**
     * Notes from calls with {@code spoken} ("ravi" finds "Ravi Kumar"; "Ravi Kumar" needs both
     * words), newest first. {@code alsoName} is the contact a nickname stands for ("amma" ->
     * "Lakshmi"), may be null.
     */
    static List<CallNote> find(List<CallNote> notes, String spoken, String alsoName) {
        List<CallNote> out = new ArrayList<>();
        for (CallNote n : notes) {
            if (matches(n, spoken) || (alsoName != null && matches(n, alsoName))) out.add(n);
        }
        Collections.reverse(out);
        return out;
    }

    static boolean matches(CallNote n, String spoken) {
        if (spoken == null) return false;
        String s = CallNoteParser.norm(spoken).replaceAll("^my ", "");
        if (s.isEmpty()) return false;
        String digits = s.replaceAll("[^0-9]", "");
        if (digits.length() >= 4 && n.number.replaceAll("[^0-9]", "").endsWith(digits)) return true;
        String name = " " + CallNoteParser.norm(n.name) + " ";
        if (name.trim().isEmpty()) return false;
        for (String w : s.split(" ")) {
            if (!name.contains(" " + w + " ")) return false;
        }
        return true;
    }

    /** Newest first. */
    static List<CallNote> newest(List<CallNote> notes, int max) {
        List<CallNote> out = new ArrayList<>();
        for (int i = notes.size() - 1; i >= 0 && out.size() < max; i--) out.add(notes.get(i));
        return out;
    }

    /** "Ravi" / "a number ending in 3 2 1 0" / "that caller". */
    static String who(String name, String number, boolean tamil) {
        if (name != null && !name.trim().isEmpty()) return firstName(name);
        String d = number == null ? "" : number.replaceAll("[^0-9]", "");
        if (d.length() >= 4) {
            String end = String.join(" ", d.substring(d.length() - 4).split(""));
            return tamil ? end + " என்று முடியும் எண்" : "the number ending in " + end;
        }
        return tamil ? "அந்த அழைப்பாளர்" : "that caller";
    }

    /** "Ravi Kumar" -> "Ravi"; a single-word or initial-led name stays whole ("R Kumar"). */
    static String firstName(String name) {
        String n = name.trim();
        String[] w = n.split("\\s+");
        if (w.length < 2 || w[0].length() <= 2) return n;
        return w[0];
    }

    /** "today", "yesterday", "on Monday" (this week), else "on 3 November". */
    static String when(long at, long now, TimeZone tz, boolean tamil) {
        long days = dayIndex(now, tz) - dayIndex(at, tz);
        if (days <= 0) return tamil ? "இன்று" : "today";
        if (days == 1) return tamil ? "நேற்று" : "yesterday";
        Calendar c = Calendar.getInstance(tz, Locale.ENGLISH);
        c.setTimeInMillis(at);
        if (days < 7) {
            String[] en = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};
            String[] ta = {"ஞாயிறு", "திங்கள்", "செவ்வாய்", "புதன்", "வியாழன்", "வெள்ளி", "சனி"};
            int d = c.get(Calendar.DAY_OF_WEEK) - 1;
            return tamil ? ta[d] + "க்கிழமை" : "on " + en[d];
        }
        String[] months = {"January", "February", "March", "April", "May", "June", "July", "August", "September",
                "October", "November", "December"};
        String date = c.get(Calendar.DAY_OF_MONTH) + " " + months[c.get(Calendar.MONTH)];
        return tamil ? date + " அன்று" : "on " + date;
    }

    private static long dayIndex(long ms, TimeZone tz) {
        return Math.floorDiv(ms + tz.getOffset(ms), 86_400_000L);
    }

    /** The spoken answer for notes about one person (newest first), or the "nothing" line. */
    static String sayFor(String person, List<CallNote> found, long now, TimeZone tz, boolean tamil) {
        String p = person == null || person.isEmpty() ? (tamil ? "அவர்" : "them") : cap(person);
        if (found.isEmpty()) {
            return tamil ? p + " உடனான அழைப்புகளில் குறிப்பு எதுவும் இல்லை."
                    : "I don't have any notes from calls with " + p + ".";
        }
        StringBuilder sb = new StringBuilder();
        int n = Math.min(READ_MAX, found.size());
        for (int i = 0; i < n; i++) {
            CallNote note = found.get(i);
            String when = when(note.at, now, tz, tamil);
            if (tamil) {
                sb.append(when).append(" ").append(p).append(" உடனான அழைப்பு: \"").append(note.text).append("\" ");
            } else {
                sb.append(i == 0 ? "From your call " : "And from the call ").append(when)
                        .append(i == 0 ? " with " + p : "").append(": \"").append(note.text).append("\" ");
            }
        }
        if (found.size() > n) {
            sb.append(tamil ? "இன்னும் " + (found.size() - n) + " பழைய குறிப்புகள் உள்ளன."
                    : "There " + (found.size() - n == 1 ? "is 1 older note." : "are " + (found.size() - n) + " older notes."));
        }
        return sb.toString().trim();
    }

    /** The newest notes from any call: "Today, Ravi: ... Yesterday, Amma: ...". */
    static String sayRecent(List<CallNote> newestFirst, long now, TimeZone tz, boolean tamil) {
        if (newestFirst.isEmpty()) {
            return tamil ? "அழைப்புக் குறிப்புகள் எதுவும் இல்லை. அழைப்புக்குப் பிறகு நான் கேட்கும்போது சொல்லுங்கள்."
                    : "You don't have any call notes yet. After a call, I'll ask if there's anything to remember.";
        }
        StringBuilder sb = new StringBuilder();
        for (CallNote n : newestFirst) {
            String w = when(n.at, now, tz, tamil);
            sb.append(cap(w)).append(", ").append(who(n.name, n.number, tamil)).append(": \"").append(n.text).append("\" ");
        }
        return sb.toString().trim();
    }

    static String cap(String s) {
        if (s == null || s.isEmpty()) return "";
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
