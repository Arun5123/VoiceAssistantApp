package com.example.voiceassistant.features.wishes;

import com.example.voiceassistant.features.briefing.BriefingCommands;
import com.example.voiceassistant.features.briefing.ContactDates;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure parsing for the wishes feature. Input is normalized English (lower case, no punctuation).
 * Questions about one person's date ("when is Ravi's birthday") stay with the briefing's birthday
 * feature; voice notes go to the voice-note feature.
 */
public final class WishCommands {
    private WishCommands() {}

    public enum Type { LIST, WISH, ALERTS_ON, ALERTS_OFF, ALERTS_STATUS }

    public static final class Parsed {
        public final Type type;
        /** ContactDates.BIRTHDAY or ANNIVERSARY; -1 for both (alerts). */
        public final int kind;
        /** The person (WISH), or null for "whoever celebrates today". */
        public final String name;
        public final int fromDay;
        public final int toDay;
        /** English range label for lists: "today", "this week"... */
        public final String range;
        /** "whatsapp", "whatsapp business", "telegram", "signal", "sms", or null. */
        public final String app;
        /** TRUE "in Tamil", FALSE "in English", null not said. */
        public final Boolean tamil;

        Parsed(Type type, int kind, String name, int fromDay, int toDay, String range, String app, Boolean tamil) {
            this.type = type;
            this.kind = kind;
            this.name = name;
            this.fromDay = fromDay;
            this.toDay = toDay;
            this.range = range;
            this.app = app;
            this.tamil = tamil;
        }

        @Override
        public String toString() {
            return type + (name == null ? "" : ":" + name) + (app == null ? "" : "@" + app) + (tamil == null ? "" : tamil ? "/ta" : "/en");
        }
    }

    private static final Pattern VOICE = Pattern.compile("\\b(?:voice (?:note|notes|message|messages|msg|clip)|audio (?:note|message|clip))\\b");
    private static final Pattern DATE_WORD = Pattern.compile("\\b(?:birthdays?|bdays?|anniversar(?:y|ies))\\b");
    private static final Pattern ALERT_THING = Pattern.compile(
            "\\b(?:birthday|anniversary) (?:alerts?|reminders?|wishes|announcements?|notifications?)\\b");
    private static final Pattern ALERTS_OFF = Pattern.compile(
            "\\b(?:turn off|switch off|disable|stop|mute|cancel)\\b"
                    + "|\\b(?:stop|don't|dont|do not|no more) (?:telling|tell|reminding|remind) me (?:about )?(?:the )?(?:birthdays|anniversaries)\\b");
    private static final Pattern ALERTS_ON = Pattern.compile(
            "\\b(?:turn on|switch on|enable|start|resume)\\b"
                    + "|\\btell me (?:about )?(?:the )?(?:birthdays|anniversaries)(?: and anniversaries)? every morning\\b");
    private static final Pattern ALERTS_STATUS = Pattern.compile("^(?:are|is) (?:the )?(?:morning )?(?:birthday|anniversary) (?:alerts?|reminders?|wishes) (?:on|off|enabled|working)$");
    private static final Pattern STOP_TELLING = Pattern.compile(
            "\\b(?:stop|don't|dont|do not|no more) (?:telling|tell|reminding|remind)(?:ing)? me (?:about )?(?:the )?(?:birthdays|anniversaries)\\b");
    private static final Pattern EVERY_MORNING = Pattern.compile(
            "^(?:please )?(?:tell|let) me (?:know )?(?:about )?(?:the )?(?:birthdays|anniversaries)(?: and anniversaries)? every (?:morning|day)$");

    private static final Pattern APP = Pattern.compile(
            "\\s+(?:on|via|through|using|by|over|in)\\s+(?:the\\s+)?(whatsapp business|whatsapp|telegram|signal|sms|text message)\\b");
    private static final Pattern LANG = Pattern.compile("\\s+(?:in|into)\\s+(tamil|english)\\b");

    /** "draft a birthday wish for Ravi", "write an anniversary message to Amma", "send a birthday message to Ravi". */
    private static final Pattern DRAFT = Pattern.compile(
            "^(?:please |can you |could you |help me )*(?:draft|write|compose|prepare|make|send|give|create)(?: me)?"
                    + " (?:a |an |my )?(?:personal |nice |warm |sweet |lovely |good )?(?:happy )?(birthday|anniversary)"
                    + " (?:wish|wishes|message|msg|greeting|greetings|note|text)(?: (?:to|for) (.+))?$");
    /** "send Ravi a birthday message", "text Amma a birthday wish", "wish Ravi happy birthday". */
    private static final Pattern TO_PERSON = Pattern.compile(
            "^(?:please )?(?:send|text|message|wish|draft|write) (.+?) (?:a |an |my )?(?:very )?(?:happy )?(birthday|anniversary)"
                    + "(?: wish| wishes| message| msg| greeting| greetings)?$");

    private static final Set<String> NOT_NAMES = new HashSet<>(Arrays.asList(
            "", "me", "my", "a", "an", "the", "him", "her", "them", "someone", "somebody", "anyone", "today", "everyone",
            "all", "it", "this", "that", "whose", "who"));

    /** The parsed command, or null when it isn't the wishes feature's. */
    public static Parsed parse(String command) {
        if (command == null) return null;
        String c = command.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
        if (c.isEmpty() || VOICE.matcher(c).find()) return null;

        if (ALERT_THING.matcher(c).find() || STOP_TELLING.matcher(c).find() || EVERY_MORNING.matcher(c).find()) {
            if (ALERTS_STATUS.matcher(c).find()) return new Parsed(Type.ALERTS_STATUS, -1, null, 0, 0, null, null, null);
            if (STOP_TELLING.matcher(c).find() || (ALERT_THING.matcher(c).find() && ALERTS_OFF.matcher(c).find())) {
                return new Parsed(Type.ALERTS_OFF, -1, null, 0, 0, null, null, null);
            }
            if (EVERY_MORNING.matcher(c).find() || ALERTS_ON.matcher(c).find()) {
                return new Parsed(Type.ALERTS_ON, -1, null, 0, 0, null, null, null);
            }
        }
        if (!DATE_WORD.matcher(c).find()) return null;

        String app = null;
        Matcher a = APP.matcher(c);
        if (a.find()) {
            app = a.group(1).equals("text message") ? "sms" : a.group(1);
            c = (c.substring(0, a.start()) + c.substring(a.end())).trim();
        }
        Boolean tamil = null;
        Matcher l = LANG.matcher(c);
        if (l.find()) {
            tamil = l.group(1).equals("tamil");
            c = (c.substring(0, l.start()) + c.substring(l.end())).trim();
        }

        Matcher d = DRAFT.matcher(c);
        if (d.find()) {
            return new Parsed(Type.WISH, kind(d.group(1)), cleanName(d.group(2)), 0, 0, "today", app, tamil);
        }
        Matcher p = TO_PERSON.matcher(c);
        if (p.find()) {
            String name = cleanName(p.group(1));
            if (name != null) return new Parsed(Type.WISH, kind(p.group(2)), name, 0, 0, "today", app, tamil);
        }
        BriefingCommands.BirthdayQuery q = BriefingCommands.birthdayQuery(c);
        if (q == null) return null;
        switch (q.type) {
            case WISH:
                return new Parsed(Type.WISH, q.kind, cleanName(q.name), 0, 0, "today", app, tamil);
            case LIST:
                // A plain list question with an app or language named isn't a list ("birthdays on whatsapp").
                if (app != null) return null;
                return new Parsed(Type.LIST, q.kind, null, q.fromDay, q.toDay, q.range, null, tamil);
            default:
                return null; // one person's date: the briefing's birthday feature answers (with a web fallback)
        }
    }

    private static int kind(String word) {
        return "anniversary".equals(word) ? ContactDates.ANNIVERSARY : ContactDates.BIRTHDAY;
    }

    /** "my friend ravi" -> "ravi"; null when it isn't a name. */
    public static String cleanName(String raw) {
        if (raw == null) return null;
        String n = raw.toLowerCase(Locale.ROOT)
                .replaceAll("\\b(?:my friend|contact|mr|mrs|ms|dr|please|today|now|for me)\\b\\.?", " ")
                .replaceAll("^(?:to|for)\\s+", "")
                .replaceAll("(?:'s|s')$", "")
                .replaceAll("\\s+", " ").trim();
        // "my amma" keeps "amma" (nicknames resolve without "my"), "my wife" -> "wife".
        n = n.replaceAll("^my\\s+", "");
        if (NOT_NAMES.contains(n) || n.split(" ").length > 4) return null;
        return n;
    }
}
