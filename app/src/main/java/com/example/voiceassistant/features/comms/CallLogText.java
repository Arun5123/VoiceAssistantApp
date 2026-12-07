package com.example.voiceassistant.features.comms;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/** Turns call-log rows into short spoken answers. Pure Java; rows come from {@link CallLogReader}. */
final class CallLogText {
    private CallLogText() {}

    // android.provider.CallLog.Calls type constants, copied so this class stays pure Java.
    static final int INCOMING = 1, OUTGOING = 2, MISSED = 3, VOICEMAIL = 4, REJECTED = 5, BLOCKED = 6;

    static final class Entry {
        final String name;
        final String number;
        final int type;
        final long date;
        final long durationSec;

        Entry(String name, String number, int type, long date, long durationSec) {
            this.name = name == null ? "" : name.trim();
            this.number = number == null ? "" : number.trim();
            this.type = type;
            this.date = date;
            this.durationSec = durationSec;
        }

        boolean isMissed() {
            return type == MISSED;
        }

        /** Someone rang the user (answered, missed or declined). */
        boolean isInbound() {
            return type == INCOMING || type == MISSED || type == REJECTED;
        }

        boolean talked() {
            return (type == INCOMING || type == OUTGOING) && durationSec > 0;
        }
    }

    /** The saved name, else "a number ending in 3 2 1 0", else "a private number". */
    static String who(Entry e, boolean tamil) {
        if (!e.name.isEmpty()) return e.name;
        if (PhoneDigits.digitsOnly(e.number).length() >= 4) {
            return tamil ? PhoneDigits.ending(e.number) + " என்று முடியும் எண்" : "a number ending in " + PhoneDigits.ending(e.number);
        }
        return tamil ? "தனிப்பட்ட எண்" : "a private number";
    }

    private static String personKey(Entry e) {
        return e.name.isEmpty() ? "#" + PhoneDigits.key(e.number) : e.name.toLowerCase(Locale.ROOT);
    }

    /** Groups entries by caller, keeping order of first appearance (newest first when input is). */
    private static Map<String, List<Entry>> byPerson(List<Entry> entries) {
        Map<String, List<Entry>> map = new LinkedHashMap<>();
        for (Entry e : entries) map.computeIfAbsent(personKey(e), k -> new ArrayList<>()).add(e);
        return map;
    }

    /** "Who called me today": everyone who rang since midnight, with how many were missed. */
    static String whoCalledToday(List<Entry> newestFirst, long now, TimeZone tz, boolean tamil) {
        long midnight = TimeWords.startOfDay(now, tz);
        List<Entry> today = new ArrayList<>();
        for (Entry e : newestFirst) if (e.isInbound() && e.date >= midnight && e.date <= now) today.add(e);
        if (today.isEmpty()) return tamil ? "இன்று யாரும் உங்களை அழைக்கவில்லை." : "Nobody has called you today.";
        Map<String, List<Entry>> people = byPerson(today);
        List<String> parts = new ArrayList<>();
        int missed = 0;
        for (List<Entry> calls : people.values()) {
            Entry first = calls.get(0);
            String part = who(first, tamil);
            if (calls.size() > 1) part += tamil ? " " + TimeWords.times(calls.size(), true) : " " + TimeWords.times(calls.size(), false);
            else part += tamil ? " (" + TimeWords.clock(first.date, tz, true) + ")" : " at " + TimeWords.clock(first.date, tz, false);
            parts.add(part);
            for (Entry e : calls) if (e.isMissed()) missed++;
        }
        String list = TimeWords.join(limit(parts, 6, tamil), tamil);
        String missedNote = missed == 0 ? "" : tamil ? " அதில் " + missed + " அழைப்பை நீங்கள் எடுக்கவில்லை."
                : missed == 1 ? " You missed one of those calls." : " You missed " + missed + " of those calls.";
        if (tamil) return "இன்று " + people.size() + " பேர் அழைத்தார்கள்: " + list + "." + missedNote;
        return (people.size() == 1 ? "One person called you today: " : people.size() + " people called you today: ") + list + "." + missedNote;
    }

    /** Missed calls in the last 24 hours, grouped by caller. */
    static String missedCalls(List<Entry> newestFirst, long now, TimeZone tz, boolean tamil) {
        List<Entry> missed = new ArrayList<>();
        for (Entry e : newestFirst) if (e.isMissed() && now - e.date <= 86_400_000L && e.date <= now) missed.add(e);
        if (missed.isEmpty()) return tamil ? "கடந்த 24 மணி நேரத்தில் தவறிய அழைப்புகள் இல்லை." : "No missed calls in the last 24 hours.";
        Map<String, List<Entry>> people = byPerson(missed);
        List<String> parts = new ArrayList<>();
        for (List<Entry> calls : people.values()) {
            Entry last = calls.get(0);
            String when = TimeWords.when(last.date, now, tz, tamil);
            if (tamil) {
                parts.add(who(last, true) + (calls.size() > 1 ? " " + TimeWords.times(calls.size(), true) + ", கடைசியாக " : " ") + when);
            } else {
                parts.add(who(last, false) + (calls.size() > 1 ? " " + TimeWords.times(calls.size(), false) + ", last " : " ") + when);
            }
        }
        String list = TimeWords.join(limit(parts, 5, tamil), tamil);
        if (tamil) return missed.size() + " தவறிய அழைப்புகள்: " + list + ".";
        return (missed.size() == 1 ? "You have one missed call, from " : "You have " + missed.size() + " missed calls: ") + list + ".";
    }

    /** The last few calls of any kind. */
    static String recent(List<Entry> newestFirst, int max, long now, TimeZone tz, boolean tamil) {
        if (newestFirst.isEmpty()) return tamil ? "உங்கள் அழைப்பு பதிவு காலியாக உள்ளது." : "Your call log is empty.";
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < Math.min(max, newestFirst.size()); i++) parts.add(describe(newestFirst.get(i), now, tz, tamil));
        String head = tamil ? "சமீபத்திய அழைப்புகள்: " : "Your last " + parts.size() + " calls: ";
        return head + String.join("; ", parts) + ".";
    }

    /** "missed call from Ravi today at 3:15 PM", "outgoing call to Amma yesterday at 9 AM, 4 minutes". */
    static String describe(Entry e, long now, TimeZone tz, boolean tamil) {
        String when = TimeWords.when(e.date, now, tz, tamil);
        String who = who(e, tamil);
        String len = e.durationSec > 0 ? ", " + TimeWords.duration(e.durationSec, tamil) : "";
        if (tamil) {
            switch (e.type) {
                case OUTGOING: return who + "-க்கு நீங்கள் அழைத்தீர்கள், " + when + len;
                case MISSED: return who + "-இடமிருந்து தவறிய அழைப்பு, " + when;
                case REJECTED: return who + "-இன் அழைப்பை நிராகரித்தீர்கள், " + when;
                case BLOCKED: return who + "-இன் அழைப்பு தடுக்கப்பட்டது, " + when;
                default: return who + " அழைத்தார், " + when + len;
            }
        }
        switch (e.type) {
            case OUTGOING: return "you called " + who + " " + when + len;
            case MISSED: return "missed call from " + who + " " + when;
            case REJECTED: return "declined call from " + who + " " + when;
            case BLOCKED: return "blocked call from " + who + " " + when;
            case VOICEMAIL: return "voicemail from " + who + " " + when;
            default: return who + " called you " + when + len;
        }
    }

    /** Newest missed call, or null. */
    static Entry lastMissed(List<Entry> newestFirst) {
        for (Entry e : newestFirst) if (e.isMissed()) return e;
        return null;
    }

    /** "When did I last talk to Ravi", from that person's entries (newest first). */
    static String lastTalk(String person, List<Entry> personNewestFirst, long now, TimeZone tz, boolean tamil) {
        Entry talked = null;
        for (Entry e : personNewestFirst) if (e.talked()) { talked = e; break; }
        if (talked == null) {
            if (personNewestFirst.isEmpty()) {
                return tamil ? "உங்கள் அழைப்பு பதிவில் " + person + " உடன் எந்த அழைப்பும் இல்லை."
                        : "I don't see any calls with " + person + " in your call log.";
            }
            Entry last = personNewestFirst.get(0);
            return tamil ? person + " உடன் பேசிய அழைப்பு பதிவில் இல்லை. கடைசி முயற்சி: " + describe(last, now, tz, true) + "."
                    : "Your call log has no answered call with " + person + ". The last attempt was a "
                    + describe(last, now, tz, false) + ".";
        }
        String when = TimeWords.when(talked.date, now, tz, tamil);
        String len = TimeWords.duration(talked.durationSec, tamil);
        if (tamil) {
            return "நீங்கள் கடைசியாக " + person + " உடன் " + when + " " + len + " பேசினீர்கள் ("
                    + (talked.type == OUTGOING ? "நீங்கள் அழைத்தீர்கள்" : "அவர் அழைத்தார்") + ").";
        }
        return "You last talked to " + person + " " + when + ", for " + len + " ("
                + (talked.type == OUTGOING ? "you called" : "they called you") + ").";
    }

    /** "How many times did Amma call today". */
    static String countToday(String person, List<Entry> personNewestFirst, long now, TimeZone tz, boolean tamil) {
        long midnight = TimeWords.startOfDay(now, tz);
        int calls = 0, missed = 0;
        for (Entry e : personNewestFirst) {
            if (e.isInbound() && e.date >= midnight && e.date <= now) {
                calls++;
                if (e.isMissed()) missed++;
            }
        }
        if (calls == 0) return tamil ? person + " இன்று உங்களை அழைக்கவில்லை." : person + " hasn't called you today.";
        String missedNote = missed == 0 ? "" : tamil ? " அதில் " + missed + " அழைப்பை எடுக்கவில்லை."
                : missed == calls ? (calls == 1 ? " You missed it." : " You missed all of them.")
                : " You missed " + missed + " of them.";
        if (tamil) return person + " இன்று " + TimeWords.times(calls, true) + " அழைத்தார்." + missedNote;
        return person + " called you " + TimeWords.times(calls, false) + " today." + missedNote;
    }

    /** Entries that belong to a person: same number (last 10 digits) or the same saved name. */
    static List<Entry> forPerson(List<Entry> newestFirst, List<String> numbers, String contactName) {
        List<Entry> out = new ArrayList<>();
        String nameLower = contactName == null ? "" : contactName.trim().toLowerCase(Locale.ROOT);
        for (Entry e : newestFirst) {
            boolean match = !nameLower.isEmpty() && e.name.toLowerCase(Locale.ROOT).equals(nameLower);
            if (!match && numbers != null) {
                for (String n : numbers) {
                    if (PhoneDigits.same(n, e.number)) { match = true; break; }
                }
            }
            if (match) out.add(e);
        }
        return out;
    }

    private static List<String> limit(List<String> parts, int max, boolean tamil) {
        if (parts.size() <= max) return parts;
        List<String> out = new ArrayList<>(parts.subList(0, max));
        int more = parts.size() - max;
        out.add(tamil ? "இன்னும் " + more + " பேர்" : more + " others");
        return out;
    }
}
