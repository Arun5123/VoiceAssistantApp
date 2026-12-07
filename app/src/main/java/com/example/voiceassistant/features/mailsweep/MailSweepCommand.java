package com.example.voiceassistant.features.mailsweep;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * What starts the mail sweep. Only the whole-inbox phrases: "check my email", "check my emails", "check my mail", "read my emails",
 * "check Gmail and Outlook", "any new email", "do I have any new mail", "sweep my inbox". Anything narrower stays with its owner: a
 * sender or date ("emails from Ravi", "emails from yesterday", "my latest email"), one app ("check my Gmail", "go through my Gmail"),
 * an account ("my office mail"), replying or sending, "read that email".
 */
final class MailSweepCommand {
    private MailSweepCommand() {}

    private static final String PREFIX = "(?:(?:jarvis|please|can you|could you|will you|would you|now|ok|okay|hey|just|kindly|i want you to"
            + "|go ahead and)\\s+)*";
    private static final String TAIL = "(?:\\s+(?:please|now|for me|right now|again|once more|and (?:read|tell) (?:them|me)(?: to me)?"
            + "|and read them out))*";
    private static final String VERB = "(?:check|read|sweep|scan|refresh|look at|go over|see)";
    private static final String MAIL = "(?:e ?mails?|mails?|mailbox|inbox(?:es)?)";
    private static final String QUAL = "(?:(?:my|the|all my|all|both my|both|new|unread|incoming)\\s+)*";
    private static final String BOTH_APPS = "(?:gmail and outlook|outlook and gmail|gmail outlook|gmail then outlook)";

    private static final Pattern CHECK = Pattern.compile("^" + PREFIX + VERB + "\\s+" + QUAL + MAIL
            + "(?:\\s+(?:in|on|from)\\s+(?:both|all)(?:\\s+(?:of\\s+)?(?:my|the))?\\s+(?:apps|accounts|mail apps|inboxes))?" + TAIL + "$");
    private static final Pattern BOTH = Pattern.compile("^" + PREFIX + VERB + "\\s+" + QUAL + BOTH_APPS
            + "(?:\\s+(?:e ?mails?|mails?|inbox(?:es)?|accounts|apps))?" + TAIL + "$");
    private static final Pattern ANY = Pattern.compile("^" + PREFIX + "(?:any|do i have any|do i have a|have i got any|have i got a|did i get any|did i get a"
            + "|is there any|are there any|is there a|got any)\\s+(?:new\\s+|unread\\s+)?" + MAIL + "(?:\\s+(?:for me|waiting|now|right now|yet))*$");
    private static final Pattern NEW_MAIL = Pattern.compile("^" + PREFIX + "(?:what(?:'s| is)? new in my|anything new in my)\\s+"
            + MAIL + TAIL + "$");

    static boolean matches(String command) {
        if (command == null) return false;
        String s = normalize(command);
        // "check my inbox" / "read my inbox" stay the built-in's (RoutingTest); "sweep my inbox" is the sweep's.
        if (s.matches("^" + PREFIX + "(?:check|read|see) (?:my |the )?inbox(?:es)?" + TAIL + "$")) return false;
        return CHECK.matcher(s).matches() || BOTH.matcher(s).matches() || ANY.matcher(s).matches() || NEW_MAIL.matcher(s).matches();
    }

    /** Lower case, no punctuation, one spelling per app ("g mail" -> "gmail"). */
    static String normalize(String command) {
        return command.toLowerCase(Locale.ROOT).replaceAll("[?!,.&]", " ")
                .replaceAll("\\bg mail\\b", "gmail").replaceAll("\\bout look\\b", "outlook")
                .replaceAll("\\be-mails?\\b", "email").replaceAll("\\s+", " ").trim();
    }
}
