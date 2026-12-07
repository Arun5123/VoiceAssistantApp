package com.example.voiceassistant.features.digest;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The daily-digest phrases. Every phrase names the digest ("my digest", "daily digest"), so
 * "give me a digest of my WhatsApp" stays with the WhatsApp feature and "brief me" with the
 * briefing. Pure Java.
 */
public final class DigestCommands {
    private DigestCommands() {}

    public enum Type { SET, CHANGE, OFF, NOW, STATUS }

    /** What was asked; hour/minute are -1 when no time was said. */
    public static final class Command {
        public final Type type;
        public final int hour;
        public final int minute;

        Command(Type type, int[] time) {
            this.type = type;
            this.hour = time == null ? -1 : time[0];
            this.minute = time == null ? -1 : time[1];
        }

        public boolean hasTime() {
            return hour >= 0;
        }
    }

    /** "daily digest", "my digest", "the digest", "evening digest" — the noun, not "digest food". */
    private static final Pattern DIGEST = Pattern.compile(
            "\\b(?:daily|morning|evening|night|nightly|my|the|a|personal|day's|days|today's|todays|jarvis) digest\\b|^digest\\b");
    /** Another feature's digest: an app's messages, the news, email. */
    private static final Pattern OTHER = Pattern.compile(
            "\\b(?:whatsapp|telegram|instagram|gmail|e-?mails?|mails?|outlook|inbox|sms|texts|news|teams|slack|signal|chats?|group)\\b"
                    + "|\\bdigest (?:of|for) (?!me\\b|today\\b|the day\\b|tomorrow\\b|\\d|\\w+ (?:am|pm|o.clock)\\b)");
    private static final Pattern OFF = Pattern.compile(
            "\\b(?:stop|cancel|turn off|switch off|disable|pause|no more|don't (?:give|send)|dont (?:give|send)|remove|delete)\\b");
    private static final Pattern ON_SUFFIX_OFF = Pattern.compile("\\bdigest off$");
    private static final Pattern CHANGE = Pattern.compile(
            "\\b(?:change|move|shift|reschedule|update|set|make|push|bring)\\b.*\\bdigest\\b.*\\b(?:time|to|for|at)\\b"
                    + "|\\b(?:change|move|shift|reschedule|update)\\b.*\\bdigest\\b"
                    + "|\\bdigest time\\b");
    private static final Pattern STATUS = Pattern.compile(
            "^(?:when|what time)\\b.*\\bdigest\\b|\\bis (?:my|the) (?:daily )?digest (?:on|set|scheduled)\\b");
    private static final Pattern SET = Pattern.compile(
            "\\b(?:give|send|read|tell|set|schedule|start|turn on|switch on|enable|want|i'd like|i would like|every day|daily|each day)\\b");
    private static final Pattern NOW = Pattern.compile(
            "\\bdigest (?:now|right now|please|today)\\b|^(?:give me |read me |tell me |read |play |start |run |what's |whats |what is )?"
                    + "(?:my |the |a |today's |todays )?(?:daily )?digest(?: now| please| for today| for me)?$");

    public static Command parse(String command) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (!DIGEST.matcher(c).find() || OTHER.matcher(c).find()) return null;
        int[] time = DigestTime.parse(c);
        if (OFF.matcher(c).find() || ON_SUFFIX_OFF.matcher(c).find()) return new Command(Type.OFF, null);
        if (STATUS.matcher(c).find()) return new Command(Type.STATUS, null);
        if (CHANGE.matcher(c).find()) return new Command(time != null ? Type.SET : Type.CHANGE, time);
        if (time != null && SET.matcher(c).find()) return new Command(Type.SET, time);
        if (time != null && c.matches(".*\\bdigest (?:at|for|every day at|daily at) .*")) return new Command(Type.SET, time);
        if (NOW.matcher(c).find()) return new Command(Type.NOW, null);
        if (c.matches(".*\\b(?:turn on|switch on|enable|start|set up|setup) (?:my |the |a )?(?:daily )?digest.*")) {
            return new Command(Type.CHANGE, null); // on, but when?
        }
        return null;
    }
}
