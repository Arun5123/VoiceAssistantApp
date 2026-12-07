package com.example.voiceassistant.features.devkit;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Deploys, releases and code freezes the developer announced, each with heads-up alerts before it. Pure Java. */
public final class DevEvents {
    private DevEvents() {}

    public static final class Event {
        public final long id;
        public final String kind;
        public final String text;
        public final long at;
        /** Bit i set once alert i has been given (or was already past when the event was added). */
        public final int fired;

        public Event(long id, String kind, String text, long at, int fired) {
            this.id = id;
            this.kind = kind;
            this.text = WorkLog.clean(text);
            this.at = at;
            this.fired = fired;
        }

        public Event withFired(int mask) {
            return new Event(id, kind, text, at, mask);
        }
    }

    /** Minutes before the event for each alert. The first alert of a deploy is half an hour ahead, of a release the day before. */
    public static int[] leads(String kind) {
        switch (kind) {
            case "release": return new int[] {24 * 60, 60};
            case "freeze": return new int[] {60};
            default: return new int[] {30, 5};
        }
    }

    public static long alertAt(Event e, int i) {
        return e.at - leads(e.kind)[i] * 60_000L;
    }

    /** A new event, with alerts that are already in the past marked as given. */
    public static Event create(long id, String kind, String text, long at, long now) {
        int mask = 0;
        int[] leads = leads(kind);
        for (int i = 0; i < leads.length; i++) if (at - leads[i] * 60_000L <= now) mask |= 1 << i;
        return new Event(id, kind, text, at, mask);
    }

    public static String encode(List<Event> events) {
        StringBuilder sb = new StringBuilder();
        for (Event e : events) sb.append(e.id).append('\t').append(e.kind).append('\t').append(e.at).append('\t').append(e.fired).append('\t').append(e.text).append('\n');
        return sb.toString();
    }

    public static List<Event> decode(String text) {
        List<Event> out = new ArrayList<>();
        if (text == null) return out;
        for (String line : text.split("\n")) {
            String[] p = line.split("\t", 5);
            if (p.length < 5) continue;
            try {
                out.add(new Event(Long.parseLong(p[0]), p[1], p[4], Long.parseLong(p[2]), Integer.parseInt(p[3])));
            } catch (NumberFormatException ignored) {
                // skip a damaged line
            }
        }
        return out;
    }

    /** Earliest alert not yet given, in millis; -1 when none. */
    public static long nextAlert(List<Event> events) {
        long best = -1;
        for (Event e : events) {
            int[] leads = leads(e.kind);
            for (int i = 0; i < leads.length; i++) {
                if ((e.fired & (1 << i)) != 0) continue;
                long t = alertAt(e, i);
                if (best < 0 || t < best) best = t;
            }
        }
        return best;
    }

    /** An alert that is due: the event and the alert's index. */
    public static final class Due {
        public final Event event;
        public final int index;

        Due(Event event, int index) {
            this.event = event;
            this.index = index;
        }
    }

    /** Alerts due now (time reached, a minute of slack), skipping alerts of an event that has already started. */
    public static List<Due> due(List<Event> events, long now) {
        List<Due> out = new ArrayList<>();
        for (Event e : events) {
            int[] leads = leads(e.kind);
            for (int i = 0; i < leads.length; i++) {
                if ((e.fired & (1 << i)) == 0 && alertAt(e, i) <= now + 60_000L) out.add(new Due(e, i));
            }
        }
        return out;
    }

    /** Marks every alert due now as given (and, when the event time has passed, all its alerts). */
    public static List<Event> markGiven(List<Event> events, long now) {
        List<Event> out = new ArrayList<>();
        for (Event e : events) {
            int mask = e.fired;
            int[] leads = leads(e.kind);
            for (int i = 0; i < leads.length; i++) if (alertAt(e, i) <= now + 60_000L) mask |= 1 << i;
            out.add(e.withFired(mask));
        }
        return out;
    }

    /** Events that have not started yet (the last hour is kept for the list), soonest first. */
    public static List<Event> upcoming(List<Event> events, long now) {
        List<Event> out = new ArrayList<>();
        for (Event e : events) if (e.at > now - 3_600_000L) out.add(e);
        Collections.sort(out, (a, b) -> Long.compare(a.at, b.at));
        return out;
    }

    public static Say kindName(String kind) {
        switch (kind) {
            case "release": return new Say("release", "release");
            case "freeze": return new Say("code freeze", "code freeze");
            default: return new Say("deploy", "deploy");
        }
    }

    private static String clock(long at, ZoneId zone) {
        return Convert.clock(Instant.ofEpochMilli(at).atZone(zone));
    }

    private static String label(Event e) {
        return e.text.isEmpty() ? "" : " (" + e.text + ")";
    }

    /** What is said when an alert fires. */
    public static Say alertSay(Event e, int index, long now, ZoneId zone) {
        long mins = Math.max(0, Math.round((e.at - now) / 60000.0));
        Say k = kindName(e.kind);
        String when;
        String whenTa;
        if (mins >= 24 * 60 - 30) {
            when = "tomorrow at " + clock(e.at, zone);
            whenTa = "நாளை " + clock(e.at, zone) + "-க்கு";
        } else if (mins >= 120) {
            when = "in about " + Math.round(mins / 60.0) + " hours, at " + clock(e.at, zone);
            whenTa = "சுமார் " + Math.round(mins / 60.0) + " மணி நேரத்தில், " + clock(e.at, zone) + "-க்கு";
        } else if (mins <= 1) {
            when = "now";
            whenTa = "இப்போது";
        } else {
            when = "in " + mins + " minutes, at " + clock(e.at, zone);
            whenTa = mins + " நிமிடத்தில், " + clock(e.at, zone) + "-க்கு";
        }
        String extra = e.kind.equals("deploy") && index == 0 ? " Time to check your build and the rollback plan." : "";
        String extraTa = e.kind.equals("deploy") && index == 0 ? " build மற்றும் rollback திட்டத்தைச் சரிபாருங்கள்." : "";
        return new Say("Heads up: the " + k.en + label(e) + " is " + when + "." + extra, "நினைவூட்டல்: " + k.ta + label(e) + " " + whenTa + "." + extraTa);
    }

    public static Say added(Event e, ZoneId zone, LocalDate today, boolean defaultTime) {
        Say k = kindName(e.kind);
        LocalDate d = Instant.ofEpochMilli(e.at).atZone(zone).toLocalDate();
        Say day = DevDates.say(d, today);
        String en = "Noted: " + k.en + label(e) + " " + day.en + " at " + clock(e.at, zone) + ".";
        String ta = "குறித்துக்கொண்டேன்: " + k.ta + label(e) + " " + day.ta + " " + clock(e.at, zone) + "-க்கு.";
        int[] leads = leads(e.kind);
        List<String> en2 = new ArrayList<>();
        List<String> ta2 = new ArrayList<>();
        for (int lead : leads) {
            en2.add(lead >= 1440 ? "a day before" : lead >= 60 ? lead / 60 + (lead == 60 ? " hour before" : " hours before") : lead + " minutes before");
            ta2.add(lead >= 1440 ? "ஒரு நாள் முன்" : lead >= 60 ? lead / 60 + " மணி நேரம் முன்" : lead + " நிமிடம் முன்");
        }
        en += " I'll remind you " + WorkLog.join(en2, false) + ".";
        ta += " " + WorkLog.join(ta2, true) + " நினைவூட்டுவேன்.";
        if (defaultTime) {
            en += " You didn't say a time, so I used " + clock(e.at, zone) + ".";
            ta += " நேரம் சொல்லவில்லை, அதனால் " + clock(e.at, zone) + " எடுத்துக்கொண்டேன்.";
        }
        return new Say(en, ta);
    }

    public static Say list(List<Event> events, long now, ZoneId zone) {
        List<Event> up = upcoming(events, now);
        if (up.isEmpty()) return new Say("No deploys, releases or code freezes are noted. Say, for example, deploy at 4 pm, to add one.", "deploy, release அல்லது code freeze எதுவும் குறிக்கப்படவில்லை. சேர்க்க, எ.கா. \"deploy at 4 pm\" என்று சொல்லுங்கள்.");
        LocalDate today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        List<String> en = new ArrayList<>();
        List<String> ta = new ArrayList<>();
        for (int i = 0; i < Math.min(4, up.size()); i++) {
            Event e = up.get(i);
            Say d = DevDates.say(Instant.ofEpochMilli(e.at).atZone(zone).toLocalDate(), today);
            en.add(kindName(e.kind).en + label(e) + " " + d.en + " at " + clock(e.at, zone));
            ta.add(kindName(e.kind).ta + label(e) + " " + d.ta + " " + clock(e.at, zone));
        }
        return new Say("Coming up: " + WorkLog.join(en, false) + ".", "வரவிருப்பவை: " + WorkLog.join(ta, true) + ".");
    }

    public static ZonedDateTime when(Event e, ZoneId zone) {
        return Instant.ofEpochMilli(e.at).atZone(zone);
    }
}
