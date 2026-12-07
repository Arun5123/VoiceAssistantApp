package com.example.voiceassistant.features.timetools;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure parsing and wording for the world clock: "what time is it in London", "time difference
 * between India and USA", "what time zone is Dubai in", "9 pm India time in London".
 */
public final class WorldClock {
    private WorldClock() {}

    public enum Kind { NOW, DIFFERENCE, ZONE, CONVERT }

    /** A place to resolve: a known zone, the phone's own zone (home) or free text to geocode. */
    public static final class Target {
        public final String label;
        /** IANA id, or null when it still has to be geocoded from {@link #query}. */
        public final String zone;
        public final String note;
        public final String query;
        public final boolean home;

        Target(String label, String zone, String note, String query, boolean home) {
            this.label = label;
            this.zone = zone;
            this.note = note;
            this.query = query;
            this.home = home;
        }

        static Target home() {
            return new Target(null, null, null, null, true);
        }

        public Target resolved(String label, String zone) {
            return new Target(label, zone, null, query, false);
        }

        public boolean needsLookup() {
            return !home && zone == null;
        }
    }

    public static final class Request {
        public final Kind kind;
        public final Target a;
        /** Second place for DIFFERENCE and CONVERT (the target); home when none was named. */
        public final Target b;
        public final int hour;
        public final int minute;

        Request(Kind kind, Target a, Target b, int hour, int minute) {
            this.kind = kind;
            this.a = a;
            this.b = b;
            this.hour = hour;
            this.minute = minute;
        }

        public Request with(Target a, Target b) {
            return new Request(kind, a, b, hour, minute);
        }
    }

    // Other commands that merely mention a place and a time ("remind me at 5 London time").
    private static final Pattern EXCLUDE = Pattern.compile("\\b(?:remind|reminder|alarm|wake me|timer|schedule|"
            + "meeting|appointment|calendar|event|note|message|send|call|weather|rain|forecast|temperature|"
            + "train|flight|bus|match|movie|show|news|open|play|remember|write|save|add|msg|sms|whatsapp|telegram|"
            + "email|mail|text|search|google)\\b");
    private static final Pattern DIFF = Pattern.compile("\\b(?:time difference|time gap|time zone difference|"
            + "timezone difference|difference in time|hours? ahead|hours? behind|how far ahead|how far behind)\\b");
    private static final Pattern BETWEEN = Pattern.compile("\\bbetween (.+?) and (.+?)$");
    private static final Pattern ZONE_Q = Pattern.compile("\\b(?:time ?zone)\\b");
    private static final Pattern NOW_Q = Pattern.compile("(?:what time is it|what's the time|whats the time|"
            + "what is the time|what time|current time|local time|time now|time right now|tell me the time|"
            + "the time|^time)(?: is it| it is| now| right now| currently| there)* (?:in|at|for) (.+)$");
    private static final Pattern PLACE_TIME = Pattern.compile("^(?:what(?:'s| is) (?:the )?|whats (?:the )?|"
            + "tell me (?:the )?|current |the )?(.+?) time(?: now| right now| please)?$");
    private static final Pattern CONVERT_HINT = Pattern.compile("\\b(?:time|convert|what's|whats|what is|when)\\b");
    // Words that show "time in X" is not a place ("time in the morning", "time in my life").
    private static final Pattern NOT_PLACE = Pattern.compile("\\b(?:morning|afternoon|evening|night|my|your|"
            + "his|her|our|their|this|that|which|when|world|history|life|school|college|office|class|days?|"
            + "weeks?|months?|years?|minutes?|hours?|seconds?|future|past|space|game|order|advance|hand|you|me|him|"
            + "them|it|everyone|everybody|lunch|dinner|breakfast|bed|sleep|work|prayer|namaz|pooja|puja|it's|its|"
            + "songs?|film|video|story|book|episode|lyrics|poem|picture|photo)\\b|\\d");

    public static Request parse(String command) {
        if (command == null) return null;
        String c = command.toLowerCase(Locale.ROOT).trim();
        if (c.isEmpty() || EXCLUDE.matcher(c).find()) return null;

        if (DIFF.matcher(c).find()) return parseDifference(c);
        if (ZONE_Q.matcher(c).find()) {
            Target t = firstPlace(c, "(?:of|is|for|in) (.+?)(?: in| located in| use| follow| on)?$");
            return t == null || t.home ? null : new Request(Kind.ZONE, t, null, 0, 0);
        }

        ClockText.Found clock = ClockText.find(c);
        if (clock != null) return parseConvert(c, clock);

        Matcher m = NOW_Q.matcher(c);
        if (m.find()) {
            String phrase = PlaceZones.clean(m.group(1));
            Target t = known(phrase);
            if (t != null) return t.home ? null : new Request(Kind.NOW, t, null, 0, 0);
            boolean asked = c.startsWith("what") || c.startsWith("current") || c.startsWith("local")
                    || c.startsWith("time") || c.startsWith("tell") || c.startsWith("the time");
            if (asked && plausiblePlace(phrase)) {
                return new Request(Kind.NOW, unknown(phrase), null, 0, 0);
            }
            return null;
        }
        Matcher p = PLACE_TIME.matcher(c);
        if (p.find()) {
            Target t = known(PlaceZones.clean(p.group(1)));
            if (t == null) t = known(p.group(1).trim() + " time");
            if (t != null && !t.home) return new Request(Kind.NOW, t, null, 0, 0);
        }
        return null;
    }

    private static Request parseDifference(String c) {
        Matcher b = BETWEEN.matcher(c);
        if (b.find()) {
            Target x = anyPlace(b.group(1));
            Target y = anyPlace(b.group(2));
            if (x == null || y == null) return null;
            return new Request(Kind.DIFFERENCE, x, y, 0, 0);
        }
        List<PlaceZones.Found> found = PlaceZones.findAll(c);
        if (found.size() >= 2) {
            return new Request(Kind.DIFFERENCE, fromFound(c, found.get(0)), fromFound(c, found.get(1)), 0, 0);
        }
        Target t = found.size() == 1 ? fromFound(c, found.get(0))
                : firstPlace(c, "(?:with|and|from|to|of|in|is) (.+?)(?: and here| and india| from here| from india)?$");
        if (t == null || t.home) return null;
        return new Request(Kind.DIFFERENCE, t, Target.home(), 0, 0);
    }

    private static Request parseConvert(String c, ClockText.Found clock) {
        if (!CONVERT_HINT.matcher(c).find()) return null;
        List<PlaceZones.Found> found = PlaceZones.findAll(c);
        boolean here = Pattern.compile("\\b(?:here|home|my time|our time|local time)\\b").matcher(c).find();
        if (found.isEmpty()) return null;
        // The place written right after the clock time ("9 pm london time", "9 pm in london") is the source.
        PlaceZones.Found source = null;
        for (PlaceZones.Found f : found) {
            String between = c.substring(clock.end, Math.max(clock.end, f.start)).trim();
            if (f.start >= clock.end && (between.isEmpty() || between.matches("(?:in|at|of)"))) {
                source = f;
                break;
            }
        }
        if (source == null) {
            Matcher from = Pattern.compile("\\bfrom (?:the )?").matcher(c);
            if (from.find()) {
                for (PlaceZones.Found f : found) if (f.start == from.end()) source = f;
            }
        }
        // "when it's 9 pm in india": the source sits after the clock; the target is the other place.
        PlaceZones.Found target = null;
        for (PlaceZones.Found f : found) if (f != source) { target = f; break; }
        Target src;
        Target dst;
        if (source != null && target != null) {
            src = fromFound(c, source);
            dst = fromFound(c, target);
        } else if (source != null) {
            src = fromFound(c, source);
            dst = Target.home();
        } else {
            // Only one place and it isn't next to the time: "when it is 9 am here what time is it in tokyo".
            src = Target.home();
            dst = fromFound(c, target);
            if (!here && !c.contains("when") && !c.contains("if")) {
                // "what is 9 am in tokyo" - most likely asking about Tokyo's 9 am in local time.
                src = dst;
                dst = Target.home();
            }
        }
        if (src.home && dst.home) return null;
        return new Request(Kind.CONVERT, src, dst, clock.hour, clock.minute);
    }

    private static Target firstPlace(String c, String tailRegex) {
        List<PlaceZones.Found> found = PlaceZones.findAll(c);
        if (!found.isEmpty()) return fromFound(c, found.get(0));
        Matcher m = Pattern.compile(tailRegex).matcher(c);
        if (!m.find()) return null;
        String phrase = PlaceZones.clean(m.group(1));
        return plausiblePlace(phrase) ? unknown(phrase) : null;
    }

    private static Target anyPlace(String phrase) {
        String p = PlaceZones.clean(phrase);
        Target t = known(p);
        if (t != null) return t;
        return plausiblePlace(p) ? unknown(p) : null;
    }

    static boolean plausiblePlace(String phrase) {
        if (phrase == null || phrase.isEmpty()) return false;
        int words = phrase.split("\\s+").length;
        return words <= 4 && !NOT_PLACE.matcher(phrase).find();
    }

    private static Target known(String phrase) {
        if (phrase.matches("here|home|my place|my city|india time|local")) return Target.home();
        PlaceZones.Place p = PlaceZones.lookup(phrase);
        return p == null ? null : new Target(label(phrase, p), p.zone, p.note, phrase, false);
    }

    private static Target fromFound(String c, PlaceZones.Found f) {
        String alias = c.substring(f.start, f.end);
        return new Target(label(alias, f.place), f.place.zone, f.place.note, alias, false);
    }

    private static Target unknown(String phrase) {
        return new Target(titleCase(phrase), null, null, phrase, false);
    }

    /** Says the city the user named ("Texas"), but the proper name for abbreviations ("uk" -> "London"). */
    static String label(String alias, PlaceZones.Place p) {
        String a = alias.trim();
        if (a.length() <= 3 || a.contains(".") || a.equalsIgnoreCase(p.name)
                || a.matches(".*\\b(?:time|eastern|pacific|central|mountain|coast|states|america|united)\\b.*")) {
            return p.name;
        }
        return titleCase(a);
    }

    /** Same place name ignoring case and accents ("sao paulo" = "São Paulo"). */
    public static boolean sameName(String said, String found) {
        if (said == null || found == null || found.isEmpty()) return false;
        return fold(said).equals(fold(found));
    }

    private static String fold(String s) {
        return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    static String titleCase(String s) {
        StringBuilder sb = new StringBuilder();
        for (String w : s.trim().split("\\s+")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ answers

    /** Name for the phone's own zone: "India" for Asia/Kolkata, otherwise the zone's city. */
    public static String homeLabel(ZoneId home) {
        if (home.getId().equals("Asia/Kolkata") || home.getId().equals("Asia/Calcutta")) return "India";
        String id = home.getId();
        return id.contains("/") ? id.substring(id.lastIndexOf('/') + 1).replace('_', ' ') : id;
    }

    private static String name(Target t, ZoneId home) {
        return t.home ? homeLabel(home) : t.label;
    }

    private static ZoneId zone(Target t, ZoneId home) {
        return t.home ? home : ZoneId.of(t.zone);
    }

    /** Minutes that b's clock is ahead of a's at the instant. */
    public static int offsetMinutes(ZoneId a, ZoneId b, Instant at) {
        return (b.getRules().getOffset(at).getTotalSeconds() - a.getRules().getOffset(at).getTotalSeconds()) / 60;
    }

    /** "5 hours 30 minutes behind India" / " ahead of" / "the same time as". */
    static Phrase relation(String place, int aheadMinutes, String other) {
        if (aheadMinutes == 0) {
            return new Phrase(place + " நேரமும் " + other + " நேரமும் ஒன்றே.",
                    place + " has the same time as " + other + ".");
        }
        String en = SpokenDates.hoursMinutesEn(aheadMinutes);
        String ta = SpokenDates.hoursMinutesTa(aheadMinutes);
        return aheadMinutes > 0
                ? new Phrase(place + ", " + other + "-ஐ விட " + ta + " முன்னால் உள்ளது.",
                        place + " is " + en + " ahead of " + other + ".")
                : new Phrase(place + ", " + other + "-ஐ விட " + ta + " பின்னால் உள்ளது.",
                        place + " is " + en + " behind " + other + ".");
    }

    public static Phrase answer(Request r, Instant now, ZoneId home) {
        switch (r.kind) {
            case DIFFERENCE: {
                ZoneId za = zone(r.a, home), zb = zone(r.b, home);
                Phrase rel = relation(name(r.a, home), offsetMinutes(zb, za, now), name(r.b, home));
                return withNotes(rel, r);
            }
            case ZONE: {
                ZoneId z = zone(r.a, home);
                String off = utcOffset(z, now);
                return new Phrase(r.a.label + " " + z.getId() + " நேர மண்டலத்தில் உள்ளது, அதாவது " + off + ".",
                        r.a.label + " is in the " + z.getId().replace('_', ' ') + " time zone, which is " + off
                                + " right now.");
            }
            case CONVERT: {
                ZoneId from = zone(r.a, home), to = zone(r.b, home);
                LocalDate dayThere = ZonedDateTime.ofInstant(now, from).toLocalDate();
                ZonedDateTime src = ZonedDateTime.of(dayThere, LocalTime.of(r.hour, r.minute), from);
                ZonedDateTime dst = src.withZoneSameInstant(to);
                long dayShift = ChronoUnit.DAYS.between(src.toLocalDate(), dst.toLocalDate());
                String shiftEn = dayShift > 0 ? " the next day" : dayShift < 0 ? " the previous day" : "";
                String shiftTa = dayShift > 0 ? " (மறுநாள்)" : dayShift < 0 ? " (முந்தைய நாள்)" : "";
                String a = name(r.a, home), b = name(r.b, home);
                return withNotes(new Phrase(
                        a + " நேரப்படி " + SpokenDates.clockTa(src.toLocalTime()) + " என்றால், " + b
                                + " நேரப்படி " + SpokenDates.clockTa(dst.toLocalTime()) + shiftTa + ".",
                        SpokenDates.clockEn(src.toLocalTime()) + " in " + a + " is "
                                + SpokenDates.clockEn(dst.toLocalTime()) + shiftEn + " in " + b + "."), r);
            }
            case NOW:
            default: {
                ZoneId z = zone(r.a, home);
                ZonedDateTime there = ZonedDateTime.ofInstant(now, z);
                ZonedDateTime local = ZonedDateTime.ofInstant(now, home);
                long dayShift = ChronoUnit.DAYS.between(local.toLocalDate(), there.toLocalDate());
                String dayEn = dayShift == 0 ? "" : " on " + SpokenDates.dayEn(there.getDayOfWeek());
                String dayTa = dayShift == 0 ? "" : " " + SpokenDates.dayTa(there.getDayOfWeek());
                String place = r.a.label;
                String en = "It's " + SpokenDates.clockEn(there.toLocalTime()) + dayEn + " in " + place + ".";
                String ta = place + " நேரப்படி இப்போது" + dayTa + " " + SpokenDates.clockTa(there.toLocalTime())
                        + ".";
                int ahead = offsetMinutes(home, z, now);
                if (ahead != 0) {
                    Phrase rel = relation("That", ahead, homeLabel(home));
                    String relEn = rel.english.replaceFirst("^That is", "That's");
                    String relTa = "இது " + homeLabel(home) + "-ஐ விட " + SpokenDates.hoursMinutesTa(ahead)
                            + (ahead > 0 ? " முன்னால்." : " பின்னால்.");
                    en += " " + relEn;
                    ta += " " + relTa;
                }
                return withNotes(new Phrase(ta, en), r);
            }
        }
    }

    private static Phrase withNotes(Phrase p, Request r) {
        String note = r.a != null && r.a.note != null ? r.a.note : r.b != null && r.b.note != null ? r.b.note : null;
        if (note == null) return p;
        return new Phrase(p.tamil + " (" + note + ")", p.english + " (I used " + note + ".)");
    }

    /** "UTC plus 5 hours 30 minutes". */
    static String utcOffset(ZoneId z, Instant at) {
        int minutes = z.getRules().getOffset(at).getTotalSeconds() / 60;
        if (minutes == 0) return "UTC";
        return "UTC " + (minutes > 0 ? "plus " : "minus ") + SpokenDates.hoursMinutesEn(minutes);
    }
}
