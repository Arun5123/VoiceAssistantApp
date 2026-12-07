package com.example.voiceassistant.features.comms;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Understands the comms phrasings (call log, OTP, contact numbers, driving/busy mode). Input is the
 * normalised English command. Every pattern is anchored to the whole sentence so general questions
 * ("what is an otp", "call Ravi") fall through to the other commands.
 */
final class CommsCommand {
    enum Kind {
        WHO_CALLED, MISSED_CALLS, CALL_LOG, CALL_BACK_MISSED, LAST_TALK, CALL_COUNT,
        OTP, OTP_REPEAT,
        CONTACT_NUMBER, SAVE_CONTACT,
        DRIVING_ON, BUSY_ON, MODE_OFF, MODE_OFF_SOFT, MODE_STATUS, MODE_SUMMARY
    }

    final Kind kind;
    /** Person for LAST_TALK / CALL_COUNT / CONTACT_NUMBER / SAVE_CONTACT. */
    final String name;
    /** Phone number for SAVE_CONTACT. */
    final String number;
    /** BUSY_ON: what the user is doing ("meeting", "class", "call", "busy"). */
    final String reason;
    /** BUSY_ON / DRIVING_ON: the time phrase after until/till/for ("4 pm", "2 hours"), or "". */
    final String until;

    private CommsCommand(Kind kind, String name, String number, String reason, String until) {
        this.kind = kind;
        this.name = name;
        this.number = number;
        this.reason = reason;
        this.until = until;
    }

    private static CommsCommand of(Kind kind) {
        return new CommsCommand(kind, "", "", "", "");
    }

    private static Pattern p(String regex) {
        return Pattern.compile("^" + regex + "$");
    }

    // ---- call log ----
    private static final Pattern WHO_CALLED = p("(?:who|who all|who else|which people) (?:has |have |had )?(?:called|rang|phoned)"
            + "(?: me)?(?: today| this morning| so far| so far today)?|did (?:anyone|anybody|someone) (?:call|ring|phone)(?: me)?(?: today)?"
            + "|(?:any|were there any|did i get any|did i have any|have i got any) calls(?: today)?");
    private static final Pattern MISSED = p("(?:(?:any|do i have any|did i have any|are there any|have i got any|i have any|show(?: me)?|read(?: me)?"
            + "|check|tell me|what are|list)(?: my| the)? )?(?:new |recent )?missed calls?(?: today)?(?: list)?"
            + "|did i miss any (?:calls?|phone calls?)(?: today)?|whose calls? did i miss(?: today)?|who did i miss(?: today)?");
    private static final Pattern CALL_LOG = p("(?:(?:read|show|check|tell me|go through)(?: me)? )?(?:my |the )?(?:call log|call logs|call history"
            + "|recent calls|call list|last few calls)|who (?:did i|have i) (?:call|called) (?:today|recently)");
    private static final Pattern CALL_BACK = p("(?:call|ring|dial|phone) back (?:the |my )?(?:last |latest |most recent )?(?:missed )?(?:call|caller|number)"
            + "|(?:call|ring|dial|phone) (?:the |my )?(?:last|latest|most recent) (?:missed )?(?:call|caller|number)(?: back)?"
            + "|(?:call|ring|dial|phone) (?:the |my )?missed call(?: back)?|return (?:the |my )?(?:last )?missed call"
            + "|(?:call|ring) back (?:whoever|who) (?:just )?(?:called|missed)(?: me)?");
    private static final Pattern LAST_TALK_I = p("when did i (?:last )?(?:talk|speak|spoke|talked|speak last) (?:to|with) (.+?)(?: last| last time)?");
    private static final Pattern LAST_CALL_I = p("when did i (?:last )?(?:call|phone|ring) (.+?)(?: last| last time)?");
    private static final Pattern LAST_CALL_THEY = p("when did (.+?) (?:last )?(?:call|phone|ring)(?: me)?(?: last| last time)?");
    private static final Pattern LAST_CALL_WAS = p("when was (?:my |the )?last (?:call|conversation|phone call) (?:with|from|to) (.+)");
    private static final Pattern COUNT_THEY = p("how many (?:times|calls) (?:did|has|have) (.+?) (?:call|called|phone|phoned|ring|rang)(?: me)?(?: today)?");
    private static final Pattern COUNT_FROM = p("how many (?:missed )?calls (?:did i get |have i got |do i have |did i have )?from (.+?)(?: today)?");

    // ---- OTP ----
    private static final String OTP_WORD = "(?:otp|o t p|otp code|one time password|one time code|verification code"
            + "|security code|login code|sms code|code)";
    private static final Pattern OTP_REPEAT = p("(?:repeat|say|read|tell me)(?: me)? (?:the |that |my )?" + OTP_WORD + "(?: again| once more)"
            + "|repeat (?:the |that |my )?" + OTP_WORD + "|what was (?:the |that |my )" + OTP_WORD + "(?: again)?");
    private static final Pattern OTP = p("(?:what'?s|whats|what is|read|tell|tell me|say|give me|check|get|find|show(?: me)?)(?: me)?"
            + " (?:my |the )?(?:new |latest |last |recent )?" + OTP_WORD
            + "(?: i got| i received| i just got| that came| that just came| number| message)?(?: now| just now| please)?"
            + "|(?:did i get|have i got|do i have|is there|any)(?: an| a| any| new)? (?:otp|verification code|one time password)(?: yet)?"
            + "|(?:my |the )?otp(?: please)?");

    // ---- contacts ----
    private static final Pattern NUMBER_OF_POSS = p("(?:what'?s|whats|what is|tell me|give me|read|read out|say|find|get)(?: me)?"
            + " (.+?)(?:'s|s'|') (?:phone |mobile |cell |contact )?(?:number|no)");
    private static final Pattern NUMBER_OF_PLAIN = p("(?:what'?s|whats|what is|tell me|give me|read|find|get)(?: me)?"
            + " (?:the )?(?:phone |mobile |cell |contact )?number (?:of|for) (.+)");
    private static final String NUM = "(\\+?\\d[\\d -]{4,18}\\d)";
    private static final Pattern SAVE_NAMED = p("(?:save|add|create|store)(?: a| the)?(?: new)? (?:contact|number)(?: for| named| called| as| of)?"
            + " (.+?)(?: with)?(?: phone| mobile)?(?: number)?(?: is| as)? " + NUM);
    private static final Pattern SAVE_POSS = p("(?:save|add|store) (.+?)(?:'s|s'|') (?:phone |mobile )?number(?: as| is)? " + NUM);
    private static final Pattern SAVE_NUMBER_AS = p("(?:save|add|store) (?:the )?(?:number |contact )?" + NUM + " (?:as|for|under)(?: a)?(?: new)?(?: contact)? (.+)");

    // ---- driving / busy mode ----
    private static final String UNTIL = "(?: (?:until|till|untill|upto|up to|for|for the next) (.+))?";
    private static final Pattern DRIVING_ON = p("(?:i'?m|i am|im) (?:driving|on the road|going to drive|about to drive|driving now|in the car)"
            + "(?: now| right now)?" + UNTIL
            + "|(?:turn on |switch on |start |enable |activate |put on |set |go into |use )?(?:the )?(?:driving|drive|car) mode(?: on)?" + UNTIL);
    private static final Pattern BUSY_ON = p("(?:i'?m|i am|im) (?:(?:going )?(?:in|into) (?:a |the )?(meeting|class|call)|(busy))(?: now| right now)?" + UNTIL
            + "|(?:turn on |switch on |start |enable |activate |put on |set |go into |use )?(?:the )?(busy|meeting) mode(?: on)?" + UNTIL);
    private static final Pattern MODE_OFF = p("(?:turn off|switch off|stop|end|disable|deactivate|exit|cancel|quit) (?:the )?(?:driving|drive|car|busy|meeting) mode"
            + "|(?:the )?(?:driving|drive|car|busy|meeting) mode off|(?:i'?m|i am|im) (?:done driving|not driving|no longer driving|no longer busy|not busy)(?: now| anymore)?"
            + "|(?:i'?ve|i have) stopped driving");
    // Only meaningful while a mode is on; otherwise left to small talk and other features.
    private static final Pattern MODE_OFF_SOFT = p("(?:i'?m|i am|im) (?:back|free|free now|home|out of the meeting|done with the meeting|done)(?: now)?"
            + "|(?:i'?ve|i have) (?:reached|arrived|parked)|(?:the )?meeting (?:is )?(?:over|done|finished)");
    private static final Pattern MODE_STATUS = p("(?:is|am i in) (?:the )?(?:driving|busy|meeting) mode(?: still)?(?: on| active)?|is (?:the )?(?:driving|busy|meeting) mode still on");
    private static final Pattern MODE_SUMMARY = p("who (?:messaged|texted|wrote to|contacted) me (?:while|when) i was (?:driving|busy|in (?:the |a )?meeting|away)");

    private static final String[] FILLER_START = {"hey jarvis ", "ok jarvis ", "jarvis ", "please ", "can you ", "could you ", "would you ",
            "will you ", "kindly "};

    /** The command, or null when this isn't a comms phrasing. */
    static CommsCommand parse(String command) {
        if (command == null) return null;
        String c = clean(command);
        if (c.isEmpty()) return null;
        Matcher m;

        if (MODE_SUMMARY.matcher(c).matches()) return of(Kind.MODE_SUMMARY);
        if (MODE_STATUS.matcher(c).matches()) return of(Kind.MODE_STATUS);
        if (MODE_OFF.matcher(c).matches()) return of(Kind.MODE_OFF);
        if (MODE_OFF_SOFT.matcher(c).matches()) return of(Kind.MODE_OFF_SOFT);
        m = DRIVING_ON.matcher(c);
        if (m.matches()) {
            String until = m.group(1) != null ? m.group(1) : m.group(2);
            return new CommsCommand(Kind.DRIVING_ON, "", "", "driving", until == null ? "" : until.trim());
        }
        m = BUSY_ON.matcher(c);
        if (m.matches()) {
            String reason = first(m.group(1), m.group(2), m.group(4));
            String until = first(m.group(3), m.group(5));
            return new CommsCommand(Kind.BUSY_ON, "", "", reason.isEmpty() ? "busy" : reason, until);
        }

        if (CALL_BACK.matcher(c).matches()) return of(Kind.CALL_BACK_MISSED);
        if (MISSED.matcher(c).matches()) return of(Kind.MISSED_CALLS);
        if (WHO_CALLED.matcher(c).matches()) return of(Kind.WHO_CALLED);
        if (CALL_LOG.matcher(c).matches()) return of(Kind.CALL_LOG);
        for (Pattern pattern : new Pattern[]{LAST_TALK_I, LAST_CALL_I, LAST_CALL_THEY, LAST_CALL_WAS}) {
            m = pattern.matcher(c);
            if (m.matches()) {
                String name = cleanName(m.group(1));
                if (isPersonName(name)) return new CommsCommand(Kind.LAST_TALK, name, "", "", "");
            }
        }
        for (Pattern pattern : new Pattern[]{COUNT_THEY, COUNT_FROM}) {
            m = pattern.matcher(c);
            if (m.matches()) {
                String name = cleanName(m.group(1));
                if (isPersonName(name)) return new CommsCommand(Kind.CALL_COUNT, name, "", "", "");
            }
        }

        if (OTP_REPEAT.matcher(c).matches()) return of(Kind.OTP_REPEAT);
        if (OTP.matcher(c).matches()) {
            // A bare "what is code" / "get code" is too vague; it needs an OTP word or my/the.
            if (c.matches(".*\\b(otp|o t p|password|verification|security|login|sms)\\b.*") || c.matches(".*\\b(my|the) code\\b.*")) {
                return of(Kind.OTP);
            }
        }

        m = SAVE_NUMBER_AS.matcher(c);
        if (m.matches()) return save(m.group(2), m.group(1));
        m = SAVE_POSS.matcher(c);
        if (m.matches()) return save(m.group(1), m.group(2));
        m = SAVE_NAMED.matcher(c);
        if (m.matches()) return save(m.group(1), m.group(2));

        for (Pattern pattern : new Pattern[]{NUMBER_OF_POSS, NUMBER_OF_PLAIN}) {
            m = pattern.matcher(c);
            if (m.matches()) {
                String name = cleanName(m.group(1));
                if (isPersonName(name)) return new CommsCommand(Kind.CONTACT_NUMBER, name, "", "", "");
            }
        }
        return null;
    }

    private static CommsCommand save(String rawName, String rawNumber) {
        String name = cleanName(rawName);
        String digits = PhoneDigits.digitsOnly(rawNumber);
        if (!isPersonName(name) || digits.length() < 6 || digits.length() > 15) return null;
        String number = (rawNumber.trim().startsWith("+") ? "+" : "") + digits;
        return new CommsCommand(Kind.SAVE_CONTACT, name, number, "", "");
    }

    static String clean(String command) {
        String c = command.toLowerCase(java.util.Locale.ROOT).trim().replaceAll("\\s+", " ");
        boolean changed = true;
        while (changed) {
            changed = false;
            for (String f : FILLER_START) {
                if (c.startsWith(f)) {
                    c = c.substring(f.length()).trim();
                    changed = true;
                }
            }
        }
        c = c.replaceAll("(?: please| sir| jarvis| for me)+$", "").trim();
        return c;
    }

    private static String cleanName(String raw) {
        if (raw == null) return "";
        String n = raw.trim().replaceAll("^(?:to|with|from|for) ", "");
        n = n.replaceAll("(?:'s|s'|')$", "");
        return n.replaceAll("\\s+", " ").trim();
    }

    private static final java.util.Set<String> NOT_NAMES = new java.util.HashSet<>(java.util.Arrays.asList(
            "", "my", "me", "your", "you", "his", "her", "their", "our", "its", "it", "this", "that", "the", "a", "an",
            "jarvis", "emergency", "police", "ambulance", "fire", "fire service", "customer care", "toll free", "helpline",
            "lucky", "phone", "mobile", "contact", "someone", "anyone", "anybody", "somebody", "everyone", "they", "he", "she",
            "pi", "atomic", "pin", "account", "aadhaar", "aadhar", "pan", "imei", "serial", "model", "version", "otp",
            "missed", "last", "the last", "him", "them", "avogadro", "planck", "euler", "graham", "dunbar", "reynolds",
            "mach", "reynold", "golden", "magic", "prime", "today"));
    private static final java.util.Set<String> NOT_NAME_WORDS = new java.util.HashSet<>(java.util.Arrays.asList(
            "phone", "mobile", "cell", "number", "contact", "account", "customer", "care", "bank", "vehicle", "car",
            "flight", "train", "bus", "pnr", "tracking", "order", "office", "company", "hospital", "shop",
            // "what is the number of days until diwali" / "...of people in india" are questions, not contacts.
            "days", "weeks", "months", "years", "hours", "minutes", "seconds", "people", "times", "until", "till",
            "since", "in", "left", "countries", "states", "planets", "calories", "steps", "items", "words", "pages"));

    /** Rejects pronouns, service names and anything that is clearly not a person ("the bank", "my own"). */
    static boolean isPersonName(String name) {
        if (name == null) return false;
        String n = name.trim();
        if (NOT_NAMES.contains(n)) return false;
        if (n.startsWith("the ") || n.startsWith("a ") || n.startsWith("an ") || n.startsWith("your ")) return false;
        if (n.equals("my own") || n.startsWith("my own ")) return false;
        String[] words = n.split(" ");
        if (words.length > 4) return false;
        for (String w : words) if (NOT_NAME_WORDS.contains(w)) return false;
        if (n.matches(".*\\d.*")) return false;
        return n.matches("[\\p{L}' .]+");
    }

    private static String first(String... values) {
        for (String v : values) if (v != null && !v.trim().isEmpty()) return v.trim();
        return "";
    }
}
