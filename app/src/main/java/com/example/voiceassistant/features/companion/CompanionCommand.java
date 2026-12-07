package com.example.voiceassistant.features.companion;

import com.example.voiceassistant.features.companion.store.Source;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the owner can say to the companion. Every phrase is anchored (the whole sentence). Phrases the WhatsApp round-up, the inbox
 * walk-through, "what did I miss" and the digest already own are NOT matched here ("any new WhatsApp messages", "go through my
 * WhatsApp", "catch me up"); the general ones ("what's new", "any new messages") belong to the companion only while companion mode is on.
 */
public final class CompanionCommand {
    private CompanionCommand() {}

    public enum Kind { MODE_ON, MODE_OFF, STATUS, REPORT, READ_THEM, ADD_PROMO, NOT_PROMO, SHOW_PROMO, SAVE_ON, SAVE_OFF, FORGET_ALL, FORGET_OLDER, KEEP_DAYS, WA_DELETE_ON, WA_DELETE_OFF, WA_DELETE_STATUS }

    public static final class Cmd {
        public final Kind kind;
        /** Which sources; empty = all. */
        public final Set<Source> sources;
        public final CompanionReport.Scope scope;
        public final boolean full;
        /** The sender or chat named in a promotional label; null = "this", the last one read. */
        public final String name;
        /** The phrase is general ("what's new"): the companion takes it only while its mode is on. */
        public final boolean general;
        /** For {@link Kind#FORGET_OLDER} and {@link Kind#KEEP_DAYS}: the number of days in the phrase; 0 otherwise. */
        public final int ageDays;

        Cmd(Kind kind, Set<Source> sources, CompanionReport.Scope scope, boolean full, String name, boolean general) {
            this(kind, sources, scope, full, name, general, 0);
        }

        Cmd(Kind kind, Set<Source> sources, CompanionReport.Scope scope, boolean full, String name, boolean general, int ageDays) {
            this.kind = kind;
            this.sources = sources;
            this.scope = scope;
            this.full = full;
            this.name = name;
            this.general = general;
            this.ageDays = ageDays;
        }

        static Cmd of(Kind k) {
            return new Cmd(k, EnumSet.noneOf(Source.class), CompanionReport.Scope.NEW, false, null, false);
        }

        /** A command that carries a number of days: older than N, or keep them for N. */
        static Cmd days(Kind kind, int days) {
            return new Cmd(kind, EnumSet.noneOf(Source.class), CompanionReport.Scope.NEW, false, null, false, days);
        }
    }

    private static final String SRC = "(?:whatsapp(?: business)?|gmail|sms|text messages?|texts|e-?mails?|mails?|outlook)";
    private static final String MSG = "(?:messages?|msgs?|texts?|e-?mails?|mails?)";
    private static final String TAIL = "(?: please)?";

    private static Pattern p(String regex) {
        return Pattern.compile(regex);
    }

    private static final Pattern ON = p("^(?:please )?(?:(?:turn|switch|put) (?:on|in) |start |enable |activate |begin )(?:the |my )?companion(?: mode)?" + TAIL
            + "$|^(?:please )?(?:turn|switch|put) (?:the |my )?companion(?: mode)? on" + TAIL + "$|^companion(?: mode)? on$");
    private static final Pattern OFF = p("^(?:please )?(?:(?:turn|switch|put) off |stop |disable |deactivate |end |quit |exit )(?:the |my )?companion(?: mode)?" + TAIL
            + "$|^(?:please )?(?:turn|switch|put) (?:the |my )?companion(?: mode)? off" + TAIL + "$|^companion(?: mode)? off$");
    private static final Pattern STATUS = p("^(?:is |whats |what is )(?:the |my )?companion(?: mode)? (?:on|off|enabled|active|running|status)$"
            + "|^companion (?:mode )?status$|^is companion mode on$");
    private static final Pattern REPORT = p("^(?:(?:give|show|read|tell|get) (?:me )?)?(?:a |my |the )?((?:full )?)companion ((?:full )?)(?:report|summary|update|digest)" + TAIL + "$");
    private static final Pattern FULL_REPORT = p("^(?:(?:give|show|read|tell|get) (?:me )?)?(?:a |my |the )?full report" + TAIL + "$");
    private static final Pattern GENERAL = p("^(?:so )?(?:whats|what is) new(?: for me| today| now| lately)?$|^anything new$|^any new (?:messages|msgs)(?: for me)?$"
            + "|^do i have any new (?:messages|msgs)$");
    private static final Pattern SRC_NEW = p("^(?:check|show|read|tell|give|get)(?: me)?(?: my| the)? (" + SRC + ") (?:new|unread) " + MSG + "(?: today| now)?" + TAIL + "$");
    private static final Pattern SRC_CAME = p("^what (?:came|come|has come|arrived|has arrived|did i get|did i receive|have i got|have i received)"
            + "(?: in| on| from| via| through)* (?:my )?(" + SRC + ")(?: (today|so far|now|lately))?$");
    /** No plain e-mail words here: "read my emails from today" stays the built-in e-mail reader's. */
    private static final String SRC_TODAY_SRC = "(?:gmail|sms|text messages?|texts|outlook)";
    private static final Pattern SRC_TODAY = p("^(?:(?:show|read|check|give|tell)(?: me)? )?(?:my |the |all )?(" + SRC_TODAY_SRC + ")(?: " + MSG + ")? (?:from )?(?:today|so far today)" + TAIL + "$");
    private static final Pattern SRC_WHATS_NEW = p("^(?:whats|what is) new (?:on|in) (?:my )?(" + SRC_TODAY_SRC + ")$"); // "what's new in my email" is the mail sweep's
    private static final Pattern READ_THEM = p("^(?:(?:ok|okay|yes|yeah|please) )?(?:read|say) (?:them|those|these|them all|them out|all of them|the rest)(?: out)?(?: aloud)?" + TAIL + "$");

    private static final String THIS = "(?:this|that|it|this one|that one|this sender|that sender|this chat|this message|that message|this mail|this email|the last one|him|her)";
    private static final String PROMO_WORD = "(?:promotional|promotion|promotions|promos?|ads|spam)";
    private static final String PROMO_TARGET = "(?:the |my |a |an )?" + PROMO_WORD + "(?: messages?| list| ones| folder| category| senders?)?";
    private static final Pattern ADD_PROMO = p("^(?:please |jarvis )?(?:add|put|mark|label|tag|move|file|set|classify|count|treat|save) (.+?) (?:to|as|in|into|under|on) " + PROMO_TARGET + TAIL + "$");
    private static final Pattern IS_PROMO = p("^(.+?) (?:is|are|messages are|mails are|texts are) (?:just |only |all )?" + PROMO_WORD + TAIL + "$");
    private static final Pattern NOT_PROMO_A = p("^(?:please |jarvis )?(?:mark|label|tag|set|treat|count) (.+?) as (?:not|non)[ -]?" + PROMO_WORD + TAIL + "$");
    private static final Pattern NOT_PROMO_B = p("^(?:please |jarvis )?(?:remove|take|delete|drop|clear) (.+?) from " + PROMO_TARGET + TAIL + "$");
    private static final Pattern NOT_PROMO_C = p("^(.+?) (?:is not|isnt|are not|arent|is no longer) (?:a |an )?" + PROMO_WORD + TAIL + "$");
    private static final Pattern SHOW_PROMO = p("^(?:please )?(?:(?:show|read|list|play|open|check|give|tell|go through|what are|whats|what is)(?: me)?(?: out)? |what do i have in )"
            + "(?:all )?(?:of )?(?:my |the |our )?(?:saved |stored )?(?:promotional|promotions?|promos?)(?: messages?| ones| mails?| emails?| texts?| list| folder)?(?: so far| today)?" + TAIL + "$"
            + "|^(?:what|which) promotional (?:messages|ones) (?:do i have|have i got|came|came in)(?: today)?$"
            + "|^(?:delete|clear|remove|clean up|get rid of|wipe)(?: out)?(?: all)?(?: of)?(?: my| the)? (?:promotional|promotions?|promos?)(?: messages?| ones| mails?| texts?)?" + TAIL + "$");
    private static final Pattern SAVE_OFF = p("^(?:please )?(?:stop|quit) (?:saving|recording|keeping|storing) (?:my |all )?(?:incoming )?(?:messages|notifications)(?: on (?:the|this) phone)?" + TAIL + "$"
            + "|^(?:turn|switch) off (?:saving|recording) (?:of )?(?:my )?(?:incoming )?messages$");
    private static final Pattern SAVE_ON = p("^(?:please )?(?:start|begin|resume|keep) (?:saving|recording|keeping|storing) (?:my |all )?(?:incoming )?(?:messages|notifications)(?: on (?:the|this) phone)?" + TAIL + "$"
            + "|^(?:turn|switch) on (?:saving|recording) (?:of )?(?:my )?(?:incoming )?messages$");
    private static final Pattern FORGET_ALL = p("^(?:please )?(?:delete|erase|wipe|clear|forget|remove) (?:all )?(?:of )?(?:my |the )?(?:saved|stored|recorded|companion) (?:messages|history|record|records|notifications)" + TAIL + "$");
    /** E7: "delete everything older than a week" (the age words are read by {@link #daysIn}). */
    private static final String OLD_NOUN = "(?:everything|all|of|my|the|saved|stored|companion|messages?|notifications?|history|records?)";
    private static final Pattern FORGET_OLDER = p("^(?:please )?(?:delete|erase|wipe|clear|forget|remove|get rid of|clean up)(?: out)? "
            + OLD_NOUN + "(?: " + OLD_NOUN + ")*"
            + "(?: that (?:is|are)| which (?:is|are))? older than (.+?)(?: ago)?$");
    /** E7 / D4: "keep my messages for two weeks" (the days are read by {@link #daysIn}). */
    private static final Pattern KEEP_FOR = p("^(?:please )?(?:keep|hold|save|store|retain) (?:my |the |all |of )?"
            + "(?:saved |stored |incoming |companion )?(?:messages?|notifications?|history|records?)(?: for)? (.+)$");

    /** Batch 15 (D6): the WhatsApp delete switch. Off by default until it passes a phone test. */
    private static final String WA_DEL = "(?:the )?(?:whatsapp(?: business)? (?:delete|deleting|deletion)|deleting (?:on|in) whatsapp|delete (?:on|in) whatsapp)(?: feature| option)?";
    private static final Pattern WA_DELETE_ON = p("^(?:please )?(?:turn on|switch on|enable|allow|start) " + WA_DEL + TAIL + "$|^" + WA_DEL + " on$");
    private static final Pattern WA_DELETE_OFF = p("^(?:please )?(?:turn off|switch off|disable|stop|block) " + WA_DEL + TAIL + "$|^" + WA_DEL + " off$");
    private static final Pattern WA_DELETE_STATUS = p("^(?:is|whats|what is) " + WA_DEL + " (?:on|off|enabled|allowed|switched on|turned on|status)$");

    /** Lower case, apostrophes dropped, punctuation to spaces, one spelling for the app names. */
    static String normalize(String command) {
        if (command == null) return "";
        String s = command.toLowerCase(Locale.ROOT).replaceAll("['’`]", "").replaceAll("[?!,.;:\"]", " ");
        s = " " + s + " ";
        s = s.replaceAll("\\b(?:whats app|wats ?app|whatsap|whatsapps)\\b", "whatsapp").replaceAll("\\bwhatsapp (?:biz|for business)\\b", "whatsapp business")
                .replaceAll("\\bg mail\\b", "gmail").replaceAll("\\be mails?\\b", "email");
        return s.replaceAll("\\s+", " ").trim();
    }

    /** The command, or null when the sentence is not the companion's. {@code sessionOpen}: a report or reading was started a moment ago. */
    public static Cmd parse(String command, boolean sessionOpen) {
        String s = normalize(command);
        if (s.isEmpty()) return null;
        if (ON.matcher(s).matches()) return Cmd.of(Kind.MODE_ON);
        if (OFF.matcher(s).matches()) return Cmd.of(Kind.MODE_OFF);
        if (STATUS.matcher(s).matches()) return Cmd.of(Kind.STATUS);
        Matcher older = FORGET_OLDER.matcher(s);
        if (older.matches()) {
            Integer days = daysIn(older.group(1));
            if (days != null) return Cmd.days(Kind.FORGET_OLDER, days);
        }
        if (SAVE_OFF.matcher(s).matches()) return Cmd.of(Kind.SAVE_OFF);
        if (SAVE_ON.matcher(s).matches()) return Cmd.of(Kind.SAVE_ON);
        Matcher keepFor = KEEP_FOR.matcher(s);
        if (keepFor.matches()) {
            Integer days = daysIn(keepFor.group(1));
            if (days != null) return Cmd.days(Kind.KEEP_DAYS, days);
        }
        if (FORGET_ALL.matcher(s).matches()) return Cmd.of(Kind.FORGET_ALL);
        if (WA_DELETE_ON.matcher(s).matches()) return Cmd.of(Kind.WA_DELETE_ON);
        if (WA_DELETE_OFF.matcher(s).matches()) return Cmd.of(Kind.WA_DELETE_OFF);
        if (WA_DELETE_STATUS.matcher(s).matches()) return Cmd.of(Kind.WA_DELETE_STATUS);
        Matcher m = REPORT.matcher(s);
        if (m.matches()) return report(EnumSet.noneOf(Source.class), CompanionReport.Scope.NEW, !m.group(1).isEmpty() || !m.group(2).isEmpty(), false);
        if (FULL_REPORT.matcher(s).matches()) return report(EnumSet.noneOf(Source.class), CompanionReport.Scope.NEW, true, true);
        if (GENERAL.matcher(s).matches()) return report(EnumSet.noneOf(Source.class), s.contains("today") ? CompanionReport.Scope.TODAY : CompanionReport.Scope.NEW, false, true);
        m = SRC_NEW.matcher(s);
        if (m.matches()) return report(sources(m.group(1)), s.endsWith("today") ? CompanionReport.Scope.TODAY : CompanionReport.Scope.NEW, false, false);
        m = SRC_CAME.matcher(s);
        if (m.matches()) return report(sources(m.group(1)), CompanionReport.Scope.TODAY, false, false);
        m = SRC_TODAY.matcher(s);
        if (m.matches()) return report(sources(m.group(1)), CompanionReport.Scope.TODAY, false, false);
        m = SRC_WHATS_NEW.matcher(s);
        if (m.matches()) return report(sources(m.group(1)), CompanionReport.Scope.NEW, false, false);
        if (sessionOpen && READ_THEM.matcher(s).matches()) return Cmd.of(Kind.READ_THEM);
        if (SHOW_PROMO.matcher(s).matches()) return Cmd.of(Kind.SHOW_PROMO);
        // "not" forms first: "Flipkart is not promotional" must not read as "Flipkart is promotional".
        m = NOT_PROMO_A.matcher(s);
        if (m.matches()) return label(Kind.NOT_PROMO, m.group(1));
        m = NOT_PROMO_B.matcher(s);
        if (m.matches()) return label(Kind.NOT_PROMO, m.group(1));
        m = NOT_PROMO_C.matcher(s);
        if (m.matches()) return label(Kind.NOT_PROMO, m.group(1));
        m = ADD_PROMO.matcher(s);
        if (m.matches()) return label(Kind.ADD_PROMO, m.group(1));
        m = IS_PROMO.matcher(s);
        if (m.matches()) return label(Kind.ADD_PROMO, m.group(1));
        return null;
    }

    private static Cmd report(Set<Source> sources, CompanionReport.Scope scope, boolean full, boolean general) {
        return new Cmd(Kind.REPORT, sources, scope, full, null, general);
    }

    private static final Pattern QUESTION_WORDS = Pattern.compile("^(?:what|which|who|how|any|is|are|do|does|why|when|where|can|could|will)\\b.*");

    private static Cmd label(Kind kind, String raw) {
        String name = raw.trim();
        if (name.isEmpty() || QUESTION_WORDS.matcher(name).matches() || name.split(" ").length > 5) return null;
        name = name.replaceAll("^(?:the |all |my |these |those )", "").replaceAll(" (?:messages?|mails?|emails?|texts?|chats?|group)$", "").trim();
        boolean thisOne = name.isEmpty() || name.matches(THIS);
        return new Cmd(kind, EnumSet.noneOf(Source.class), CompanionReport.Scope.NEW, false, thisOne ? null : name, false);
    }

    /** The days in an age phrase: "a week" 7, "10 days" 10, "two months" 60, "a fortnight" 14; null when it can't be read. */
    static Integer daysIn(String words) {
        String w = normalize(words).replaceFirst("^(?:the |last |next )+", "").trim();
        Matcher m = Pattern.compile("^(a|an|one|two|three|four|five|six|seven|eight|nine|ten|\\d+) ?(day|week|fortnight|month|year)s?$").matcher(w);
        if (!m.matches()) {
            Matcher alone = Pattern.compile("^(day|week|fortnight|month|year)$").matcher(w);
            if (!alone.matches()) return null;
            return unitDays(alone.group(1), 1);
        }
        String n = m.group(1);
        int count = n.matches("\\d+") ? Integer.parseInt(n) : smallNumber(n);
        if (count <= 0) return null;
        return unitDays(m.group(2), count);
    }

    private static int smallNumber(String w) {
        switch (w) {
            case "two": return 2;
            case "three": return 3;
            case "four": return 4;
            case "five": return 5;
            case "six": return 6;
            case "seven": return 7;
            case "eight": return 8;
            case "nine": return 9;
            case "ten": return 10;
            default: return 1; // a, an, one
        }
    }

    private static Integer unitDays(String unit, int count) {
        switch (unit) {
            case "week": return count * 7;
            case "fortnight": return count * 14;
            case "month": return count * 30;
            case "year": return count * 365;
            default: return count;
        }
    }

    /** The sources a phrase names ("whatsapp business", "gmail", "sms", "email"). */
    static Set<Source> sources(String word) {
        Set<Source> out = EnumSet.noneOf(Source.class);
        if (word.startsWith("whatsapp business")) out.add(Source.WHATSAPP_BUSINESS);
        else if (word.startsWith("whatsapp")) {
            out.add(Source.WHATSAPP);
            out.add(Source.WHATSAPP_BUSINESS);
        } else if (word.startsWith("gmail")) out.add(Source.GMAIL);
        else if (word.startsWith("outlook")) out.add(Source.OTHER_MAIL);
        else if (word.startsWith("sms") || word.startsWith("text")) out.add(Source.SMS);
        else if (word.startsWith("email") || word.startsWith("mail")) {
            out.add(Source.GMAIL);
            out.add(Source.OTHER_MAIL);
        }
        return out;
    }

    // ------------------------------------------------------------------ answers inside the conversation

    private static final Pattern MORE = p("^(?:(?:yes|yeah|ok|okay|sure|please) )*(?:next(?: one| ones| messages?)?|more|continue|go on|keep going|read(?: them| more| the rest| on)?|carry on|go ahead)" + TAIL + "$");

    /** "next", "more", "continue", "read them" while the messages are being read out. */
    public static boolean isMore(String reply) {
        return reply != null && MORE.matcher(normalize(reply)).matches();
    }
}
