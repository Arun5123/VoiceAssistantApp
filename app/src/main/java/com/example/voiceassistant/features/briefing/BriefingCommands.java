package com.example.voiceassistant.features.briefing;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure command parsing for the briefing, birthday and rain-alert features. Input is normalized English. */
public final class BriefingCommands {
    // ------------------------------------------------------------------ briefing

    private static final Pattern BRIEFING = Pattern.compile(
            "\\b(?:brief me|briefing|daily brief|morning brief|my brief|day briefing)\\b"
                    + "|\\b(?:what's|whats|what is|how's|hows|how is) my day(?: today)?(?: going to be| gonna be| looking| look)?(?: like)?(?: today)?$"
                    + "|\\bwhat does my day(?: today)? look like\\b"
                    + "|\\bhow does my day(?: today)? look\\b"
                    + "|^(?:tell me about |summari[sz]e |start )?my day(?: today)?$"
                    + "|\\bsummary of my day\\b|\\bmy day summary\\b"
                    + "|^what do i have (?:on |planned |lined up )?(?:for )?today$");
    /** "brief me on cricket" is a news/topic request, not the daily briefing. */
    private static final Pattern BRIEF_ON_TOPIC = Pattern.compile("\\bbrief(?:ing)? (?:me )?(?:on|about) (?!my day|today)|\\bnews brief");

    public static boolean isBriefing(String c) {
        return c != null && BRIEFING.matcher(c).find() && !BRIEF_ON_TOPIC.matcher(c).find();
    }

    // ------------------------------------------------------------------ rain alerts

    public enum RainToggle { ON, OFF, STATUS }

    private static final Pattern RAIN_ALERT = Pattern.compile(
            "\\brain(?:fall)? (?:alerts?|warnings?|notifications?|alarms?|reminders?|forecast alerts?)\\b");
    /**
     * "alert me if it is going to rain", "tell me every morning if it will rain". A bare "tell me if it will rain
     * today" is a forecast question, so tell/remind need a standing-order word.
     */
    private static final Pattern RAIN_ASK = Pattern.compile(
            "\\b(?:alert|warn|notify) me (?:every (?:morning|day) )?(?:if|when|whenever|before) (?:it'?s? )?(?:going to |will |is going to )?rain"
                    + "|\\b(?:tell|remind) me (?:every (?:morning|day) (?:if|when|whenever)|daily (?:if|when)|whenever) (?:it'?s? )?(?:going to |will |is going to )?rain");
    private static final Pattern OFF = Pattern.compile(
            "\\b(?:off|disable|deactivate|stop|cancel|remove|no more|don't|dont|do not)\\b");
    /** A bare "on" only at the end ("rain alerts on"): "any rain warning on tuesday" is a weather question. */
    private static final Pattern ON = Pattern.compile(
            "\\b(?:enable|activate|start|set up|setup|set|switch on|turn on|put on|keep|want)\\b"
                    + "|\\b(?:alerts?|warnings?|notifications?|alarms?|reminders?) on$");
    private static final Pattern STATUS = Pattern.compile(
            "^(?:are|is) (?:the |my )?rain(?:fall)? (?:alerts?|warnings?|notifications?|alarms?|reminders?) "
                    + "(?:on|off|enabled|disabled|active|working|set)\\b|\\bstatus\\b|^check (?:my |the )?rain alerts?$"
                    + "|^(?:do i have|have i got|did i set|did i turn on) (?:the |my )?rain");

    /** ON / OFF / STATUS for rain-alert commands, null for anything else (e.g. "is there a rain warning today"). */
    public static RainToggle rainToggle(String c) {
        if (c == null) return null;
        boolean alert = RAIN_ALERT.matcher(c).find();
        boolean ask = RAIN_ASK.matcher(c).find();
        if (!alert && !ask) return null;
        if (STATUS.matcher(c).find()) return RainToggle.STATUS;
        if (OFF.matcher(c).find()) return RainToggle.OFF;
        if (ask || ON.matcher(c).find()) return RainToggle.ON;
        // Just "rain alerts" asks about the setting; longer phrases are weather questions for the web.
        return c.trim().split("\\s+").length <= 3 ? RainToggle.STATUS : null;
    }

    // ------------------------------------------------------------------ birthdays

    public enum BirthdayType { LIST, PERSON, WISH }

    public static final class BirthdayQuery {
        public final BirthdayType type;
        public final int kind;
        /** Person named (PERSON, optionally WISH), else null. */
        public final String name;
        public final int fromDay;
        public final int toDay;
        /** English range label: "today", "this week", ... */
        public final String range;

        BirthdayQuery(BirthdayType type, int kind, String name, int fromDay, int toDay, String range) {
            this.type = type;
            this.kind = kind;
            this.name = name;
            this.fromDay = fromDay;
            this.toDay = toDay;
            this.range = range;
        }
    }

    private static final Pattern DATE_WORD = Pattern.compile(
            "\\b(?:birthdays?|birth days?|bdays?|b'days?|anniversar(?:y|ies)|date of birth)\\b");
    private static final Pattern ANNIV = Pattern.compile("\\banniversar(?:y|ies)\\b");
    /** Things to leave to reminders, calendar, messaging, music and the web. */
    private static final Pattern NOT_MINE = Pattern.compile(
            "\\b(?:remind|reminder|alarm|calendar|add|save|set|song|sing|play|gift|gifts|cake|quote|quotes|poem|card|"
                    + "ideas?|party|celebrate|message|msg|sms|email|mail|whatsapp|telegram|call|history|famous|celebrity|my birthday|your birthday|"
                    + "note|notes|write|remember|notifications?|timer|delete|clear|remove|change|update|edit|wake)\\b");
    private static final Pattern WISH = Pattern.compile(
            "^(?:please )?(?:send |give )?(?:a |my )?(?:birthday|anniversary) wish(?:es)?(?: (?:to|for) (.+))?$"
                    + "|^(?:please )?send (.+?) (?:a |my )?(?:birthday|anniversary) wish(?:es)?$"
                    + "|^(?:please )?wish (.+?) (?:a )?happy (?:birthday|anniversary)$"
                    + "|^(?:please )?send (?:a |my )?(?:birthday|anniversary) wish(?:es)? (?:to|for) (.+)$");
    private static final Pattern PERSON = Pattern.compile(
            "^(?:when is|when's|whens|what is|what's|whats|tell me|do you know|which day is|what day is|what date is)\\s+"
                    + "(?:the\\s+)?(?:date of\\s+)?(.+?)(?:'s|s'|')?\\s+(?:birthday|birth day|bday|wedding anniversary|anniversary|date of birth)(?: date)?$"
                    + "|^(?:when is|when's|whens|what is|what's|whats)\\s+(?:the\\s+)?(?:birthday|anniversary|wedding anniversary) of (.+)$"
                    + "|^([a-z][a-z .]*?)(?:'s|s')\\s+(?:birthday|anniversary)(?: date)?$");
    private static final Pattern LIST_HINT = Pattern.compile(
            "\\b(?:whose|who|who's|any|anyone|anyone's|anybody|anybody's|someone|someone's|somebody|upcoming|coming up|"
                    + "next|birthdays|anniversaries|list|is there|are there|today|tomorrow|week|month|contacts|soon)\\b");
    private static final Set<String> NOT_NAMES = new HashSet<>(Arrays.asList(
            "next", "upcoming", "coming", "any", "anyone", "anybody", "someone", "somebody", "whose", "today", "todays",
            "today's", "tomorrow", "tomorrows", "tomorrow's", "this week", "this month", "my", "your", "his", "her",
            "their", "our", "the", "a", "an", "it", "next week", "the next", "this", "that"));

    public static BirthdayQuery birthdayQuery(String c) {
        if (c == null || !DATE_WORD.matcher(c).find()) return null;
        int kind = ANNIV.matcher(c).find() ? ContactDates.ANNIVERSARY : ContactDates.BIRTHDAY;

        Matcher w = WISH.matcher(c);
        if (w.find()) {
            String name = firstGroup(w);
            return new BirthdayQuery(BirthdayType.WISH, kind, cleanName(name), 0, 0, "today");
        }
        if (NOT_MINE.matcher(c).find()) return null;

        Matcher p = PERSON.matcher(c);
        if (p.find()) {
            String name = cleanName(firstGroup(p));
            if (name != null) return new BirthdayQuery(BirthdayType.PERSON, kind, name, 0, 0, "");
        }
        if (!LIST_HINT.matcher(c).find()) return null;

        if (has(c, "today|tonight")) return list(kind, 0, 0, "today");
        if (has(c, "tomorrow")) return list(kind, 1, 1, "tomorrow");
        if (has(c, "next week")) return list(kind, 7, 13, "next week");
        if (has(c, "this week|week|7 days|seven days")) return list(kind, 0, 6, "this week");
        if (has(c, "next month")) return list(kind, 30, 60, "next month");
        if (has(c, "this month|month|30 days")) return list(kind, 0, 30, "this month");
        if (has(c, "upcoming|coming up|next|soon")) return list(kind, 0, 30, "coming up");
        if (has(c, "whose|who|who's|is it")) return list(kind, 0, 0, "today");
        return list(kind, 0, 6, "this week");
    }

    private static BirthdayQuery list(int kind, int from, int to, String range) {
        return new BirthdayQuery(BirthdayType.LIST, kind, null, from, to, range);
    }

    private static boolean has(String c, String alternatives) {
        return Pattern.compile("\\b(?:" + alternatives + ")\\b").matcher(c).find();
    }

    private static String firstGroup(Matcher m) {
        for (int i = 1; i <= m.groupCount(); i++) {
            if (m.group(i) != null) return m.group(i);
        }
        return null;
    }

    /** Strips filler; null when it isn't a person's name ("next", "my", ...). */
    static String cleanName(String raw) {
        if (raw == null) return null;
        String n = raw.toLowerCase(Locale.ROOT)
                .replaceAll("\\b(?:my friend|my|contact|mr|mrs|ms|dr|sir|madam|please|on whatsapp|today)\\b\\.?", " ")
                .replaceAll("(?:'s|s')$", "")
                .replaceAll("\\s+", " ").trim();
        if (n.isEmpty() || NOT_NAMES.contains(n) || n.split(" ").length > 4) return null;
        return n;
    }

    /** Range label in the reply language. */
    public static String rangeLabel(String range, boolean tamil) {
        if (!tamil) return range;
        switch (range) {
            case "today": return "இன்று";
            case "tomorrow": return "நாளை";
            case "this week": return "இந்த வாரம்";
            case "next week": return "அடுத்த வாரம்";
            case "this month": return "இந்த மாதம்";
            case "next month": return "அடுத்த மாதம்";
            default: return "வரும் நாட்களில்";
        }
    }

    /** Index of the name the user picked ("Ravi", "the second one"), or -1. */
    public static int pickName(String reply, List<String> names) {
        if (reply == null) return -1;
        String r = reply.toLowerCase(Locale.ROOT);
        String[] ordinals = {"first", "second", "third", "fourth", "fifth"};
        for (int i = 0; i < names.size(); i++) {
            String full = names.get(i).toLowerCase(Locale.ROOT);
            String first = ContactDates.firstName(names.get(i)).toLowerCase(Locale.ROOT);
            if (r.contains(full) || (!first.isEmpty() && Pattern.compile("\\b" + Pattern.quote(first) + "\\b").matcher(r).find())) {
                return i;
            }
        }
        for (int i = 0; i < Math.min(ordinals.length, names.size()); i++) {
            if (Pattern.compile("\\b" + ordinals[i] + "\\b").matcher(r).find()) return i;
        }
        return -1;
    }

    private BriefingCommands() {}
}
