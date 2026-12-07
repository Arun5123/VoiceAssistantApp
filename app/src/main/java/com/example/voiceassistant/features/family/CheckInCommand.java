package com.example.voiceassistant.features.family;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The family check-in commands. Pure Java. Input is the router's English command (lower case, no
 * punctuation); apostrophes are dropped first ("haven't" and "havent" read the same).
 */
final class CheckInCommand {
    enum Kind { ADD, REMOVE, LIST, LATELY }

    final Kind kind;
    final String person;
    final int days;
    final boolean callsOnly;

    private CheckInCommand(Kind kind, String person, int days, boolean callsOnly) {
        this.kind = kind;
        this.person = person == null ? "" : person.trim();
        this.days = days;
        this.callsOnly = callsOnly;
    }

    private static Pattern p(String regex) {
        return Pattern.compile("^(?:hey jarvis |jarvis |ok |okay |please |can you |could you )*" + regex + "(?: please| jarvis)?$");
    }

    private static final String NOT = "(?:havent|have not|dont|do not|didnt|did not|hadnt)";
    private static final String CALLED = "(?:call|called|phone|phoned|ring|rung|rang|talk to|talked to|talk with|talked with|speak to|"
            + "spoken to|spoke to|speak with|spoken with|contact|contacted|hear from|heard from)";
    private static final String PERSON = "(?:my )?([\\p{L}\\p{M}][\\p{L}\\p{M}\\p{N} .]{0,40}?)";
    private static final String NUM = "(?:\\d{1,3}|a|an|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|fourteen|fifteen|twenty|thirty"
            + "|a couple of|couple of|a few|few)";
    private static final String SPAN = "(?:" + NUM + " (?:days?|weeks?|months?)|a fortnight|fortnight|a while)";
    private static final String EVERY = "(?:every (?:" + NUM + " )?(?:day|days|week|weeks|month|months|fortnight)|every other day|"
            + "daily|weekly|monthly|once a (?:week|month|fortnight)|twice a week|every (?:couple of|few) days)";
    private static final String PERIOD = "((?:in|for|within|after|over|more than|longer than)? ?(?:the )?(?:last |past )?" + SPAN + "|" + EVERY + ")";

    private static final Pattern ADD_IF = p("(?:remind|tell|alert|warn|nudge|ping) me (?:if|when|whenever) i " + NOT + " " + CALLED + " "
            + PERSON + " " + PERIOD);
    private static final Pattern ADD_MESSAGE = p("(?:message|text|remind) " + PERSON + " if i " + NOT + " " + CALLED
            + " (?:her|him|them|[\\p{L}\\p{M} ]{1,30}?) " + PERIOD);
    private static final Pattern ADD_EVERY = p("(?:remind me to |i want to |help me |i should |i need to )?(?:check in|keep in touch|stay in touch|check up)"
            + " (?:with|on) " + PERSON + " " + PERIOD);
    private static final Pattern ADD_MAKE_SURE = p("(?:make sure|remind me if|check that) i (?:call|check in with|talk to|speak to|speak with) "
            + PERSON + " (?:at least )?" + PERIOD);

    private static final Pattern REMOVE = p("(?:stop|cancel|remove|delete|turn off|no more|dont) (?:the )?(?:check ?ins?|checking in|check in reminders?|"
            + "family reminders?|call reminders?|reminders? to call|reminding me to (?:call|check in with)) (?:with |for |on |about |of )?" + PERSON
            + "|(?:stop|dont) (?:checking in|check in|reminding me about) (?:with |on |about )?" + PERSON);
    private static final Pattern LIST = p("(?:who|which people|whom) (?:am i|are you|do i|do you) (?:checking in|keeping in touch|tracking|check in)(?: with| on)?"
            + "(?: for me)?|(?:list|show|read|tell me|what are)(?: me)? (?:all )?(?:my |the )?(?:family )?check ?ins?(?: reminders?)?"
            + "|(?:my )?(?:family )?check ?in (?:list|reminders)|my (?:family )?check ?ins");
    private static final Pattern LATELY = p("who (?:" + NOT + " i|have i not|did i not) (?:called|call|phoned|spoken to|spoke to|talked to|talk to|rung)"
            + " (?:lately|recently|in a while|for a while|in a long time|for a long time|this week|this month)"
            + "|who should i (?:call|ring|phone|check in with)(?: today| now| this week)?|who do i need to (?:call|check in with)"
            + "|(?:is there )?anyone i (?:" + NOT + "|have not) (?:called|spoken to|talked to) (?:lately|recently|in a while|for a while)");

    static CheckInCommand parse(String command) {
        if (command == null) return null;
        String c = norm(command);
        if (c.isEmpty()) return null;
        if (LATELY.matcher(c).matches()) return new CheckInCommand(Kind.LATELY, "", 0, false);
        if (LIST.matcher(c).matches()) return new CheckInCommand(Kind.LIST, "", 0, false);
        Matcher m = REMOVE.matcher(c);
        if (m.matches()) return new CheckInCommand(Kind.REMOVE, group(m), 0, false);
        for (Pattern pat : new Pattern[]{ADD_IF, ADD_MESSAGE, ADD_MAKE_SURE, ADD_EVERY}) {
            m = pat.matcher(c);
            if (!m.matches()) continue;
            int days = days(m.group(2));
            String person = m.group(1).trim();
            if (days <= 0 || person.isEmpty() || isPronoun(person)) return null;
            boolean callsOnly = pat != ADD_EVERY;
            return new CheckInCommand(Kind.ADD, person, days, callsOnly);
        }
        return null;
    }

    private static boolean isPronoun(String s) {
        return s.matches("(?:her|him|them|someone|anyone|people|everyone|it|that)");
    }

    private static String group(Matcher m) {
        for (int g = 1; g <= m.groupCount(); g++) if (m.group(g) != null && !m.group(g).trim().isEmpty()) return m.group(g).trim();
        return "";
    }

    /** "3 days" -> 3, "a week" -> 7, "every other day" -> 2, "a while" -> 7; 0 when not a period. */
    static int days(String period) {
        if (period == null) return 0;
        String p = period.toLowerCase(Locale.ROOT).replaceAll("^(?:in|for|within|after|over|more than|longer than) ", "")
                .replaceAll("^(?:the )?(?:last |past )?", "").trim();
        if (p.equals("daily") || p.equals("every day")) return 1;
        if (p.equals("every other day")) return 2;
        if (p.equals("twice a week")) return 3;
        if (p.equals("weekly") || p.equals("once a week") || p.equals("a while")) return 7;
        if (p.contains("fortnight")) return 14;
        if (p.equals("monthly") || p.equals("once a month")) return 30;
        p = p.replaceAll("^every ", "");
        Matcher m = Pattern.compile("^(.+?) ?(days?|weeks?|months?)$").matcher(p);
        int n;
        String unit;
        if (m.matches()) {
            n = number(m.group(1));
            unit = m.group(2);
        } else if (p.matches("days?|weeks?|months?")) {
            n = 1;
            unit = p;
        } else {
            return 0;
        }
        if (n <= 0) return 0;
        if (unit.startsWith("week")) return n * 7;
        if (unit.startsWith("month")) return n * 30;
        return n;
    }

    private static int number(String w) {
        String s = w.trim();
        if (s.matches("\\d{1,3}")) return Integer.parseInt(s);
        switch (s) {
            case "a": case "an": case "one": return 1;
            case "two": case "a couple of": case "couple of": return 2;
            case "three": case "a few": case "few": return 3;
            case "four": return 4;
            case "five": return 5;
            case "six": return 6;
            case "seven": return 7;
            case "eight": return 8;
            case "nine": return 9;
            case "ten": return 10;
            case "eleven": return 11;
            case "twelve": return 12;
            case "fourteen": return 14;
            case "fifteen": return 15;
            case "twenty": return 20;
            case "thirty": return 30;
            default: return 0;
        }
    }

    static String norm(String s) {
        return s.toLowerCase(Locale.ROOT).replace("'", "").replace("’", "").replaceAll("[^\\p{L}\\p{M}\\p{N} ]+", " ")
                .replaceAll("\\s+", " ").trim();
    }
}
