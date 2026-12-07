package com.example.voiceassistant.features.flight;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The flight recorder's voice commands. Every phrase is a whole sentence about Jarvis itself, so a question about something
 * else ("what went wrong with the Titanic", "log 500 for lunch", "log work: fixed the bug") passes by. Pure.
 */
public final class FlightCommands {
    private FlightCommands() {}

    public enum Kind { WHAT_WENT_WRONG, FLAG_WRONG, FLAG_ANNOYING, NOTE, WEEKLY, WIPE, DEBUG_ON, DEBUG_OFF }

    public static final class Command {
        public final Kind kind;
        /** The note's words (NOTE only). */
        public final String text;

        Command(Kind kind, String text) {
            this.kind = kind;
            this.text = text;
        }
    }

    private static final Pattern WHAT_WENT_WRONG = Pattern.compile(
            "^(?:so )?(?:what|what's|whats|what has|what all) (?:went|has gone|have gone|gone|go) wrong(?: (?:today|so far(?: today)?|with you today))?$"
                    + "|^(?:were there |did you have |any )(?:any )?(?:errors|problems|failures|mistakes)(?: today)?$"
                    + "|^what (?:mistakes|errors) did you make(?: today)?$"
                    + "|^(?:how many|what) (?:errors|mistakes|problems) (?:today|did you make today)$"
                    + "|^(?:read|tell me|show) (?:me )?(?:your |the )?(?:error|problem) (?:log|report)(?: for today)?$"
                    + "|^இன்று (?:என்ன|ஏதாவது) (?:தவறு|பிழை|பிரச்சனை)(?:கள்)? (?:நடந்தது|ஆனது|ஏற்பட்டது)\\??$"
                    + "|^(?:inniki|innaikku|indru) (?:enna )?(?:thappu|thappa|problem) (?:aachu|achu|nadanthuchu|nadanthathu)$");

    private static final Pattern WRONG = Pattern.compile(
            "^(?:no,? )?(?:that|that's|thats|this|it|it's|its|your answer|the answer)(?: was| is)?(?: a)?(?: completely| totally| all)? (?:wrong|incorrect|not right|not correct)(?: answer)?$"
                    + "|^(?:wrong|incorrect) answer$|^you got (?:that|it) wrong$|^that reply was wrong$"
                    + "|^(?:அது|இது) (?:தவறு|தப்பு|சரியில்லை)$|^(?:adhu|athu|idhu) (?:thappu|thavaru|sari illa|sariyilla)$");

    private static final Pattern ANNOYING = Pattern.compile(
            "^(?:that|that's|thats|this|it|it's|its|you|you're|youre)(?: was| is| are| were)?(?: so| very| really)? (?:annoying|irritating)$"
                    + "|^that (?:annoyed|irritated) me$"
                    + "|^(?:அது|இது) (?:எரிச்சல்|எரிச்சலாக இருந்தது|எரிச்சலா இருந்தது)$|^(?:adhu|athu) (?:erichala|erichal)(?: irundhuchu)?$");

    /** "log for jarvis: ...", "log a problem: ...", "jarvis log: ...", "note for jarvis ...". */
    private static final Pattern NOTE_EXPLICIT = Pattern.compile(
            "^(?:jarvis,? )?(?:log|note|report)(?: a| an| this| the)? (?:problem|issue|bug|complaint|feedback)(?: for jarvis| about jarvis| for you)?[:,]?\\s+(.+)$"
                    + "|^(?:log|note|add)(?: this)? (?:for|to) (?:jarvis|your log|the jarvis log)[:,]?\\s+(.+)$"
                    + "|^jarvis,? log[:,]?\\s+(.+)$");
    /**
     * "log: it didn't hear me at market open" (the wake word already cut off): a bare "log" only when what follows is a
     * complaint about Jarvis, so "log 500 for lunch" and "log work: ..." stay with their owners.
     */
    private static final Pattern NOTE_BARE = Pattern.compile("^log[:,]?\\s+(.+)$");
    private static final Pattern ABOUT_JARVIS = Pattern.compile(
            "\\b(?:you|jarvis|it|the app|the assistant)\\b.*\\b(?:didn't|didnt|did not|couldn't|couldnt|could not|wasn't|wasnt|won't|wont|"
                    + "doesn't|doesnt|failed|missed|stopped|crashed|misheard|ignored|wrong|slow|late|too long|hear|heard|understand|answer|reply|respond)\\b");
    private static final Pattern NOT_A_NOTE = Pattern.compile("^(?:work|trade|my |a trade|expense|spend|time|hours|water|weight|mood|\\d)");

    private static final Pattern WEEKLY = Pattern.compile(
            "^(?:give me |read me |read |tell me |say )?(?:the |my |your )?(?:weekly |this week's |this weeks )?(?:jarvis )?usage (?:report|summary)(?: for (?:this|the) week)?$"
                    + "|^(?:give me |read |tell me )?(?:the |your )?(?:weekly|this week's|this weeks) jarvis (?:report|summary)$"
                    + "|^how did you do this week$|^how (?:did|have) i use(?:d)? you this week$"
                    + "|^(?:which|what) features did i (?:use|not use|never use) (?:this|last) week$"
                    + "|^(?:which|what) features (?:do i|did i) (?:use|use most|never use)$"
                    + "|^இந்த வாரம் (?:நான் )?(?:என்ன|எந்த) (?:அம்சங்கள்|வசதிகள்)(?:ை)? பயன்படுத்தினேன்\\??$");

    private static final Pattern WIPE = Pattern.compile(
            "^(?:please )?(?:wipe|delete|erase|clear)(?: out)? (?:all )?(?:of )?(?:your |the |my |jarvis )?(?:jarvis )?"
                    + "(?:logs|flight (?:recorder|log)(?: data)?|usage (?:logs|data|history)|error logs|debug logs|recorder logs)$"
                    + "|^(?:அனைத்து |எல்லா )?(?:பதிவுகளையும்|லாக்குகளையும்) (?:அழி|நீக்கு)$");

    private static final Pattern DEBUG = Pattern.compile(
            "^(?:turn|switch) (on|off) (?:the )?debug (?:text|words|logging)$|^(start|stop|enable|disable) (?:the )?debug (?:text|words|logging)$"
                    + "|^(keep) my (?:exact )?words (?:in the log )?for (?:a day|24 hours|one day)$|^(stop) keeping my words$");

    /** The command, or null when the words are not one of the recorder's. */
    public static Command parse(String command) {
        if (command == null) return null;
        String c = command.toLowerCase(Locale.ROOT).replace('’', '\'').trim().replaceAll("[.!?]+$", "").replaceAll("\\s+", " ");
        if (c.isEmpty()) return null;
        if (WHAT_WENT_WRONG.matcher(c).matches()) return new Command(Kind.WHAT_WENT_WRONG, null);
        if (WRONG.matcher(c).matches()) return new Command(Kind.FLAG_WRONG, null);
        if (ANNOYING.matcher(c).matches()) return new Command(Kind.FLAG_ANNOYING, null);
        if (WEEKLY.matcher(c).matches()) return new Command(Kind.WEEKLY, null);
        if (WIPE.matcher(c).matches()) return new Command(Kind.WIPE, null);
        Matcher d = DEBUG.matcher(c);
        if (d.matches()) {
            String w = firstGroup(d);
            boolean on = "on".equals(w) || "start".equals(w) || "enable".equals(w) || "keep".equals(w);
            return new Command(on ? Kind.DEBUG_ON : Kind.DEBUG_OFF, null);
        }
        Matcher n = NOTE_EXPLICIT.matcher(c);
        if (n.matches()) {
            String text = firstGroup(n);
            if (text != null && !text.trim().isEmpty()) return new Command(Kind.NOTE, text.trim());
        }
        Matcher b = NOTE_BARE.matcher(c);
        if (b.matches()) {
            String text = b.group(1).trim();
            if (!NOT_A_NOTE.matcher(text).find() && ABOUT_JARVIS.matcher(text).find()) return new Command(Kind.NOTE, text);
        }
        return null;
    }

    private static String firstGroup(Matcher m) {
        for (int i = 1; i <= m.groupCount(); i++) if (m.group(i) != null) return m.group(i);
        return null;
    }
}
