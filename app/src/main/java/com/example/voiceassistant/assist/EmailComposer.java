package com.example.voiceassistant.assist;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Writes emails the way a personal assistant would: a proper subject, a greeting by first name, a
 * polished professional paragraph and the owner's signature. Pure Java (no Android), so every rule
 * is unit-tested. {@link EmailDraftFlow} holds the conversation; this class only shapes text.
 *
 * <p>What it understands in a command (already lower-cased, punctuation stripped, " dot " -> "."):
 * <ul>
 *   <li>"send an email to Ravi", "write a mail to Ravi Kumar", "email Ravi", "send Ravi an email";</li>
 *   <li>"... about the meeting", "... regarding the invoice", "... with subject budget review";</li>
 *   <li>"... saying I'll be late", "... that the files are ready", "... and tell him the meeting moved to 5",
 *       "... and ask him to send the report";</li>
 *   <li>spoken addresses: "ravi at gmail dot com", "r a v i 9 9 at the rate yahoo dot co dot in";</li>
 *   <li>"reply to this email", "reply to Ravi's email ...".</li>
 * </ul>
 * It never invents facts: polishing only fixes grammar, adds courtesy ("Could you please", "Thank you")
 * and reorders the user's own words.
 */
public final class EmailComposer {
    private EmailComposer() {}

    // ------------------------------------------------------------------ the draft

    /** An email being written. */
    public static final class Draft {
        /** Recipient's display name ("Ravi Kumar"), may be empty. */
        public String toName = "";
        /** Recipient's address, or empty for a reply made in the mail app's own thread. */
        public String toAddress = "";
        public String subject = "";
        /** The polished paragraph(s), without greeting or signature. */
        public String body = "";
        public boolean formal;
        public boolean reply;

        public String greeting() {
            return EmailComposer.greeting(toName.isEmpty() ? toAddress : toName, formal);
        }

        /** "Hi Ravi,\n\n<body>\n\n<signature>". */
        public String text(String signature) {
            return compose(greeting(), body, signature);
        }
    }

    /** What a compose command asked for; empty strings for the parts it didn't say. */
    public static final class Request {
        public String name = "";
        public String address = "";
        public String about = "";
        public String body = "";
        public boolean reply;
        /** "reply to this email": the one open on the screen. */
        public boolean onScreen;
        /** Mail app named in the command: "gmail", "outlook" or "". */
        public String app = "";
    }

    // ------------------------------------------------------------------ understanding the command

    private static final String MAIL = "(?:e ?-?mail|mail)";
    private static final Pattern VERB_FIRST = Pattern.compile("^(?:can you |could you |please |kindly |jarvis )*"
            + "(?:send|write|compose|draft|shoot|drop|create|prepare|type)\\s+(?:out\\s+)?(?:an?\\s+|the\\s+|one\\s+|new\\s+|quick\\s+|short\\s+|formal\\s+)*"
            + "(?:gmail\\s+|outlook\\s+)?" + MAIL + "(?:\\s+(?:in|on|via|through|using|from)\\s+(?:gmail|outlook))?\\b\\s*");
    /** "send ravi an email", "drop ravi a quick mail". */
    private static final Pattern NAME_FIRST = Pattern.compile("^(?:can you |could you |please |kindly )*"
            + "(?:send|write|drop|shoot)\\s+(?!me\\b|my\\b|the\\b|an?\\b|out\\b)(.{2,40}?)\\s+(?:an?\\s+)?(?:quick\\s+|short\\s+)?"
            + MAIL + "\\b\\s*");
    /** "email ravi ...", "mail to ravi ...", but not "email from ravi", "mail today", "email id of ravi". */
    private static final Pattern MAIL_FIRST = Pattern.compile("^(?:please )?" + MAIL
            + "\\s+(?!(?:from|me|my|today|yesterday|this|that|these|for|in|inbox|list|app|id|address|account|settings|"
            + "check|is|are|was|were|and|or|of|on|please|now|again|it)\\b)(?:to\\s+)?");
    private static final Pattern REPLY = Pattern.compile("^(?:please )?(?:reply|respond|answer|write back)\\s+(?:to\\s+)?"
            + "(?:(this|that|the|his|her|their|last|latest|my last)\\s+|([a-z][a-z .']{1,30}?)(?:'s|s)?\\s+)?(?:last\\s+|latest\\s+)?"
            + MAIL + "\\b(?:\\s+from\\s+([a-z][a-z .]{1,30}?))?(?=\\s+(?:saying|and say|to say|telling|that)\\b|$)\\s*");

    /** Body markers: what follows is the message. */
    private static final Pattern BODY_MARK = Pattern.compile("\\s(?:saying|that says|which says|to say|and say|"
            + "telling (?:him|her|them)(?: that)?|and tell (?:him|her|them)(?: that)?|tell (?:him|her|them)(?: that)?|"
            + "and let (?:him|her|them) know(?: that)?|letting (?:him|her|them) know(?: that)?|"
            + "with the message|with message|the message is|message)\\s");
    /** "and ask him to send the report": a request, "Could you please send the report?". */
    private static final Pattern ASK_MARK = Pattern.compile("\\s(?:and ask|asking|ask) (?:him|her|them) (?:to|if|whether)\\s");
    private static final Pattern THAT_MARK = Pattern.compile("\\sthat\\s");
    private static final Pattern TOPIC_MARK = Pattern.compile("\\s(?:about|regarding|re|on the subject of|on the topic of|"
            + "with (?:the )?subject(?: line)?|with (?:the )?title|subject(?: line)?|titled|with subject)\\s");

    /** True for a request to write or reply to an email (not to read the inbox). */
    public static boolean isComposeRequest(String command) {
        String c = command == null ? "" : command.trim().toLowerCase(Locale.ROOT);
        if (c.isEmpty()) return false;
        if (REPLY.matcher(c).find()) return true;
        if (VERB_FIRST.matcher(c).find()) return !c.matches(".*\\b" + MAIL + "s\\b.*") || c.matches("^(?:send|write|compose).*");
        Matcher n = NAME_FIRST.matcher(c);
        if (n.find()) return true;
        Matcher m = MAIL_FIRST.matcher(c);
        return m.find() && !c.matches("^" + MAIL + "s\\b.*") && m.end() < c.length();
    }

    public static Request parse(String command) {
        Request r = new Request();
        String c = command == null ? "" : command.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (c.matches(".*\\bgmail\\b.*") && !c.matches(".*@gmail.*|.*\\bat gmail.*|.*rate gmail.*")) r.app = "gmail";
        if (c.matches(".*\\boutlook\\b.*") && !c.matches(".*@outlook.*|.*\\bat outlook.*|.*rate outlook.*")) r.app = "outlook";
        String rest;
        String name = "";
        Matcher m;
        if ((m = REPLY.matcher(c)).find()) {
            r.reply = true;
            String who = m.group(2) != null ? m.group(2) : m.group(3);
            if (who != null && !who.trim().matches("(?:this|that|the|his|her|their|last|latest|my last|an?)")) {
                r.name = cleanName(who);
            }
            r.onScreen = r.name.isEmpty();
            rest = " " + c.substring(m.end());
            Matcher b = BODY_MARK.matcher(rest + " ");
            Matcher t = THAT_MARK.matcher(rest + " ");
            if (b.find()) r.body = (rest + " ").substring(b.end()).trim();
            else if (t.find()) r.body = (rest + " ").substring(t.end()).trim();
            r.body = stripBodyLead(r.body);
            return r;
        }
        if ((m = VERB_FIRST.matcher(c)).find()) {
            rest = c.substring(m.end());
            rest = rest.replaceFirst("^(?:to|for)\\s+", "");
        } else if ((m = NAME_FIRST.matcher(c)).find()) {
            name = m.group(1);
            rest = c.substring(m.end());
        } else if ((m = MAIL_FIRST.matcher(c)).find()) {
            rest = c.substring(m.end());
        } else {
            return r;
        }
        rest = " " + rest + " ";
        // Body first: "about" inside the message ("saying the call is about budgets") is part of it.
        int bodyAt = -1, bodyEnd = -1;
        boolean ask = false;
        Matcher b = BODY_MARK.matcher(rest);
        if (b.find()) {
            bodyAt = b.start();
            bodyEnd = b.end();
        }
        Matcher a = ASK_MARK.matcher(rest);
        if (a.find() && (bodyAt < 0 || a.start() < bodyAt)) {
            bodyAt = a.start();
            bodyEnd = a.end();
            ask = true;
        }
        Matcher topic = TOPIC_MARK.matcher(rest);
        boolean hasTopic = topic.find() && (bodyAt < 0 || topic.start() < bodyAt);
        if (bodyAt < 0) {
            // "email ravi that the files are ready": "that" starts the message unless a topic came first.
            Matcher t = THAT_MARK.matcher(rest);
            if (t.find() && (!hasTopic || t.start() < topic.start())) {
                bodyAt = t.start();
                bodyEnd = t.end();
                if (hasTopic && topic.start() > bodyAt) hasTopic = false;
            }
        }
        String head = bodyAt >= 0 ? rest.substring(0, bodyAt) : rest;
        if (bodyAt >= 0) {
            String body = rest.substring(bodyEnd).trim();
            r.body = ask ? asRequest(body) : stripBodyLead(body);
        }
        if (hasTopic) {
            r.about = head.substring(topic.end()).trim();
            head = head.substring(0, topic.start());
        }
        String who = (name.isEmpty() ? head : name).trim()
                .replaceFirst("\\s+(?:in|on|via|through|using|from)\\s+(?:gmail|outlook)$", "")
                .replaceFirst("^(?:to|for)\\s+", "").trim();
        String address = spokenAddress(who);
        if (address != null) {
            r.address = address;
        } else {
            r.name = cleanName(who);
        }
        return r;
    }

    /** "my boss" -> "boss", "mr ravi" -> "mr ravi" (kept for the greeting); drops a trailing "an email". */
    static String cleanName(String who) {
        String n = who == null ? "" : who.trim();
        n = n.replaceFirst("\\s+(?:an?\\s+)?" + MAIL + "$", "").replaceFirst("^(?:my|our)\\s+", "").trim();
        if (n.matches("(?:him|her|them|someone|somebody|it|me)")) return "";
        return n;
    }

    /** "that i'll be late" -> "i'll be late". */
    private static String stripBodyLead(String body) {
        return body == null ? "" : body.trim().replaceFirst("^(?:that|saying|say)\\s+", "").trim();
    }

    /** "him to send the report" -> "could you please send the report". "if he can come" -> "could you come". */
    static String asRequest(String text) {
        String t = text.trim();
        Matcher m = Pattern.compile("^(?:he|she|they) (?:can|could|will|would) (.+)$").matcher(t);
        if (m.matches()) return "could you " + m.group(1) + "?";
        return "could you please " + t;
    }

    // ------------------------------------------------------------------ spoken addresses

    private static final Pattern VALID = Pattern.compile("^[a-z0-9._%+-]+@[a-z0-9-]+(?:\\.[a-z0-9-]+)+$");
    private static final Pattern WRITTEN = Pattern.compile("[a-z0-9._%+-]+@[a-z0-9-]+(?:\\.[a-z0-9-]+)+");
    private static final Set<String> PROVIDERS = new HashSet<>(Arrays.asList("gmail", "yahoo", "outlook", "hotmail",
            "icloud", "rediffmail", "protonmail", "live", "ymail", "aol", "zoho"));
    private static final String[] DIGITS = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine"};

    /**
     * The address in "ravi at gmail dot com", "ravi dot kumar at the rate yahoo dot co dot in",
     * "r a v i 9 9 at gmail.com" or a written "ravi@gmail.com"; null when there isn't one.
     */
    public static String spokenAddress(String spoken) {
        if (spoken == null) return null;
        String s = " " + spoken.toLowerCase(Locale.ROOT).trim() + " ";
        Matcher w = WRITTEN.matcher(s.replaceAll("\\s*@\\s*", "@"));
        if (w.find()) return trimDots(w.group());
        s = s.replaceAll("^\\s*(?:it'?s|it is|the (?:e ?-?mail |mail )?(?:address|id) is|(?:e ?-?mail |mail )?(?:address|id) is|send it to|to)\\s+", " ");
        s = s.replaceAll("\\s(?:at the rate of|at the rate|at rate|at sign|at symbol|at)\\s", " @ ");
        int at = s.lastIndexOf(" @ ");
        if (at < 0) return null;
        String local = joinSpoken(s.substring(0, at));
        String domain = joinSpoken(s.substring(at + 3));
        if (local.isEmpty() || domain.isEmpty()) return null;
        if (!domain.contains(".") && PROVIDERS.contains(domain)) domain += ".com";
        String address = trimDots(local + "@" + domain);
        return VALID.matcher(address).matches() ? address : null;
    }

    private static String trimDots(String a) {
        return a.replaceAll("^\\.+|\\.+$", "");
    }

    /** "ravi dot kumar underscore 9 9" -> "ravi.kumar_99". */
    private static String joinSpoken(String part) {
        StringBuilder sb = new StringBuilder();
        for (String token : part.trim().split("\\s+")) {
            if (token.isEmpty()) continue;
            switch (token) {
                case "dot": case "point": case "period": sb.append('.'); break;
                case "underscore": sb.append('_'); break;
                case "dash": case "hyphen": case "minus": sb.append('-'); break;
                case "plus": sb.append('+'); break;
                case "capital": break;
                default:
                    int d = Arrays.asList(DIGITS).indexOf(token);
                    if (d >= 0) sb.append(d);
                    else if (token.equals("double") || token.equals("triple")) sb.append(token.equals("double") ? "\u0002" : "\u0003");
                    else sb.append(token.replaceAll("[^a-z0-9._%+-]", ""));
            }
        }
        // "double a" -> "aa", "triple 7" -> "777".
        String s = sb.toString();
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if ((ch == '\u0002' || ch == '\u0003') && i + 1 < s.length()) {
                out.append(s.charAt(i + 1));
                if (ch == '\u0003') out.append(s.charAt(i + 1));
            } else if (ch != '\u0002' && ch != '\u0003') {
                out.append(ch);
            }
        }
        return out.toString();
    }

    // ------------------------------------------------------------------ names and greetings

    private static final Set<String> GENERIC_MAILBOXES = new HashSet<>(Arrays.asList("info", "support", "hr", "admin",
            "noreply", "no", "sales", "contact", "team", "help", "office", "accounts", "account", "billing", "careers",
            "jobs", "mail", "hello", "enquiry", "enquiries", "service", "services", "customercare", "care", "feedback",
            "notifications", "notification", "alerts", "news", "newsletter", "donotreply", "reply", "mailer", "postmaster"));
    private static final Set<String> TITLES = new HashSet<>(Arrays.asList("dr", "mr", "mrs", "ms", "miss", "prof", "sir", "madam"));

    /**
     * The name to greet: "Ravi Kumar" -> "Ravi", "dr ravi kumar" -> "Dr. Kumar", "ravi.kumar99@gmail.com"
     * -> "Ravi", "support@x.com" -> "" (then the greeting is "Hello,").
     */
    public static String firstName(String nameOrAddress) {
        if (nameOrAddress == null) return "";
        String n = nameOrAddress.trim();
        if (n.contains("@")) {
            String local = n.substring(0, n.indexOf('@')).toLowerCase(Locale.ROOT);
            String first = local.split("[._\\-+0-9]+").length == 0 ? "" : local.split("[._\\-+0-9]+")[0];
            if (first.length() < 2 || GENERIC_MAILBOXES.contains(first) || GENERIC_MAILBOXES.contains(local.replaceAll("[^a-z]", ""))) {
                return "";
            }
            return capitalize(first);
        }
        n = n.replaceAll("[^\\p{L}\\p{N} .'-]", " ").trim();
        if (n.isEmpty() || n.equalsIgnoreCase("me")) return "";
        String[] parts = n.split("\\s+");
        String first = parts[0].replace(".", "").toLowerCase(Locale.ROOT);
        if (TITLES.contains(first) && parts.length > 1) {
            String title = first.equals("prof") ? "Prof." : first.equals("miss") ? "Miss" : capitalize(first) + ".";
            if (first.equals("sir") || first.equals("madam")) return capitalize(parts[parts.length - 1]);
            return title + " " + capitalize(parts[parts.length - 1]);
        }
        return capitalize(parts[0]);
    }

    /** "Hi Ravi," / "Dear Ravi," (formal) / "Hello," when the name isn't known. */
    public static String greeting(String nameOrAddress, boolean formal) {
        String first = firstName(nameOrAddress);
        if (first.isEmpty()) return formal ? "Dear Sir or Madam," : "Hello,";
        return (formal ? "Dear " : "Hi ") + first + ",";
    }

    /** Gmail's sender column ("me, Ravi 3", "Ravi Kumar, me") -> "Ravi Kumar"; "" when it's only "me". */
    public static String cleanSender(String senders) {
        if (senders == null) return "";
        for (String part : senders.split(",")) {
            String p = part.trim().replaceAll("\\s*\\(?\\d+\\)?$", "").replaceAll("^\"|\"$", "").trim();
            // "Ravi Kumar <ravi@x.com>" -> "Ravi Kumar".
            p = p.replaceAll("\\s*<[^>]*>$", "").trim();
            if (!p.isEmpty() && !p.equalsIgnoreCase("me") && !p.equalsIgnoreCase("draft")) return p;
        }
        return "";
    }

    static String capitalize(String w) {
        if (w == null || w.isEmpty()) return "";
        return Character.toUpperCase(w.charAt(0)) + w.substring(1).toLowerCase(Locale.ROOT);
    }

    // ------------------------------------------------------------------ subjects

    private static final Set<String> SMALL = new HashSet<>(Arrays.asList("a", "an", "the", "and", "but", "or", "for",
            "nor", "on", "at", "to", "by", "of", "in", "with", "from", "as", "per", "via"));
    private static final Set<String> TRAILING_JUNK = new HashSet<>(Arrays.asList("a", "an", "the", "and", "but", "or",
            "for", "to", "by", "of", "in", "with", "from", "as", "on", "at", "that", "so", "because", "is", "are", "my",
            "your", "our", "this", "very", "just", "please"));

    /** "the budget review" -> "Budget Review"; small words stay lower-case except first and last. Max 8 words. */
    public static String titleCase(String text) {
        String t = text == null ? "" : text.trim().replaceAll("[.!?,;:]+$", "").replaceAll("\\s+", " ");
        if (t.isEmpty()) return "";
        String[] words = t.split(" ");
        int n = Math.min(words.length, 8);
        while (n > 1 && TRAILING_JUNK.contains(words[n - 1].toLowerCase(Locale.ROOT))) n--;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            String w = words[i];
            String lower = w.toLowerCase(Locale.ROOT);
            if (i > 0) sb.append(' ');
            if (w.length() > 1 && w.equals(w.toUpperCase(Locale.ROOT)) && w.matches(".*[A-Z].*")) sb.append(w); // HR, PNR
            else if (i > 0 && i < n - 1 && SMALL.contains(lower)) sb.append(lower);
            else if (lower.equals("i")) sb.append("I");
            else if (lower.matches("i'.*")) sb.append("I").append(lower.substring(1));
            else sb.append(Character.toUpperCase(lower.charAt(0))).append(lower.substring(1));
        }
        return sb.toString();
    }

    private static final Pattern LATE_FOR = Pattern.compile("\\blate (?:for|to) (?:the |our |my |today's |tomorrow's )?([a-z]+(?: [a-z]+)?)");
    private static final Pattern THANKS_FOR = Pattern.compile("\\bthank(?:s| you) (?:so much |very much |a lot )?for (?:the |your )?([a-z]+(?: [a-z]+){0,2})");

    /**
     * The subject: the "about ..." topic when given ("the meeting" -> "Meeting"), else a short
     * title from the body ("I'll be late for the meeting" -> "Running Late for the Meeting").
     */
    public static String subjectFrom(String about, String body) {
        if (about != null && !about.trim().isEmpty()) {
            String a = about.trim().toLowerCase(Locale.ROOT).replaceFirst("^(?:the|a|an)\\s+", "");
            return titleCase(a);
        }
        String b = body == null ? "" : body.trim().toLowerCase(Locale.ROOT).replace('’', '\'');
        if (b.isEmpty()) return "Quick Note";
        Matcher m;
        if (b.matches(".*\\b(?:running late|be late|being late|will be late|i'll be late|am late|i'm late|delayed|running behind|"
                + "late today|late tomorrow|come late|coming late|reach late|reaching late)\\b.*")) {
            m = LATE_FOR.matcher(b);
            if (m.find() && !m.group(1).matches("(?:today|tomorrow|work)")) return titleCase("running late for the " + m.group(1));
            return "Running Late";
        }
        if (b.matches(".*\\b(?:sick|unwell|not well|not feeling well|fever|doctor's appointment)\\b.*")
                && b.matches(".*\\b(?:leave|off|come|coming|work|office|join|attend)\\b.*")) {
            return "Sick Leave";
        }
        if (b.matches(".*\\b(?:leave|day off|days off|time off|vacation|holiday)\\b.*")
                && b.matches(".*\\b(?:take|taking|need|want|apply|applying|request|requesting|on leave|be on|will be|grant|approve)\\b.*")) {
            return "Leave Request";
        }
        if (b.matches(".*\\b(?:reschedule|rescheduling|postpone|postponed|move the meeting|push the meeting|meeting is moved|"
                + "meeting has been moved|meeting moved)\\b.*")) {
            return "Meeting Rescheduled";
        }
        if ((m = THANKS_FOR.matcher(b)).find()) return titleCase("thank you for the " + m.group(1)).replace("for the Your", "for Your");
        if (b.matches("^(?:thanks|thank you)\\b.*")) return "Thank You";
        if (b.matches("^(?:sorry|i'm sorry|i am sorry|apologies|my apologies)\\b.*")) return "Apologies";
        // First clause, without lead-ins, courtesy words and the speaker.
        String clause = b.split("[.!?;,]|\\s(?:and|because|so|but|since|as)\\s")[0].trim();
        String before;
        do {
            before = clause;
            clause = clause.replaceFirst("^(?:hi|hello|hey|dear|please|kindly|just|also|i wanted to let you know that|"
                    + "i want to let you know that|just to let you know|to let you know|let you know that|i wanted to|"
                    + "i want to|i would like to|i'd like to|i need to|could you please|can you please|could you|can you|"
                    + "would you|would you please|will you|we wanted to|we would like to|i have|i've|i am|i'm|we have|"
                    + "we've|we are|we're|the|a|an|that)\\s+", "").trim();
        } while (!clause.equals(before));
        clause = clause.replaceFirst("^(\\w+) (?:me|us) ", "$1 ");
        String title = titleCase(clause);
        return title.isEmpty() ? "Quick Note" : title;
    }

    private static final Pattern RE_PREFIX = Pattern.compile("^\\s*(?:(?:re|aw|sv|antw)\\s*(?:\\[\\d+\\]|\\(\\d+\\))?\\s*:\\s*)+",
            Pattern.CASE_INSENSITIVE);

    /** "Budget" -> "Re: Budget", "RE: Re: Budget" -> "Re: Budget" (never "Re: Re:"). */
    public static String replySubject(String original) {
        String s = original == null ? "" : RE_PREFIX.matcher(original.trim()).replaceFirst("").trim();
        return "Re: " + (s.isEmpty() ? "Your Email" : s);
    }

    // ------------------------------------------------------------------ the body

    private static final Pattern REQUEST_START = Pattern.compile("^(?:please |kindly )?(send|share|check|review|call|confirm|forward|"
            + "update|approve|sign|let me know|tell me|give|bring|reply|look into|look at|arrange|book|schedule|prepare|"
            + "finish|complete|submit|pay|transfer|inform|remind|help|join|come|meet)\\b(.*)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern UPDATE_START = Pattern.compile("^(?:i will|i'll|i am|i'm|i have|i've|i won't|i will not|"
            + "i can't|i cannot|i may|i might|i need|we will|we'll|we are|we're|we have|we've|i would|i'd|"
            + "i couldn't|i could not|i didn't|i did not|i was|we were|my|our)\\b", Pattern.CASE_INSENSITIVE);
    private static final String[][] EXPAND = {{"I'll", "I will"}, {"I'm", "I am"}, {"I've", "I have"}, {"I'd", "I would"},
            {"we'll", "we will"}, {"we're", "we are"}, {"we've", "we have"}, {"you'll", "you will"}, {"you're", "you are"},
            {"you've", "you have"}, {"they're", "they are"}, {"it's", "it is"}, {"that's", "that is"}, {"there's", "there is"},
            {"can't", "cannot"}, {"won't", "will not"}, {"don't", "do not"}, {"doesn't", "does not"}, {"didn't", "did not"},
            {"isn't", "is not"}, {"aren't", "are not"}, {"wasn't", "was not"}, {"weren't", "were not"},
            {"couldn't", "could not"}, {"wouldn't", "would not"}, {"shouldn't", "should not"}, {"haven't", "have not"},
            {"hasn't", "has not"}, {"let's", "let us"}};

    /**
     * Turns dictated words into a professional paragraph: grammar fixed (TextPolisher), contractions
     * written out, a request phrased as "Could you please ...?" followed by "Thank you.", and an
     * update about yourself introduced with "I wanted to let you know that ...". Facts are never added.
     */
    public static String polishBody(String dictated) {
        String raw = dictated == null ? "" : dictated.trim();
        if (raw.isEmpty()) return "";
        if (raw.matches(".*[\\u0B80-\\u0BFF].*")) return TextPolisher.correct(raw);
        String t = TextPolisher.correct(raw.replaceFirst("(?i)^(?:hi|hello|hey|dear)\\s+\\w+\\s*,?\\s+", ""));
        List<String> sentences = sentences(t);
        if (sentences.isEmpty()) return "";
        String first = sentences.get(0);
        boolean request = false;
        String lower = first.toLowerCase(Locale.ROOT);
        Matcher m = REQUEST_START.matcher(first.replaceAll("[.!?]$", ""));
        if (lower.startsWith("could you") || lower.startsWith("can you") || lower.startsWith("would you")) {
            request = true;
            first = first.replaceFirst("(?i)^can you (?!please)", "Could you please ").replaceFirst("(?i)^would you (?!please)", "Would you please ");
            first = first.replaceAll("[.!]$", "?");
            if (!first.endsWith("?")) first += "?";
        } else if (m.matches()) {
            request = true;
            first = "Could you please " + m.group(1).toLowerCase(Locale.ROOT) + m.group(2) + "?";
        } else if (lower.matches("^(?:sorry|so sorry)\\b.*")) {
            first = "I am sorry" + first.replaceFirst("(?i)^(?:so )?sorry", "");
        } else if (lower.matches("^(?:thanks|thank you)\\b.*")) {
            first = first.replaceFirst("(?i)^thanks\\b", "Thank you");
            // "Thank you I'll check" -> "Thank you, I'll check" (but "Thank you for ..." stays).
            first = first.replaceFirst("(?i)^(thank you(?: so much| very much| a lot)?)\\s+(?!for\\b|to\\b|and\\b)(?=\\w)", "$1, ");
        } else if (UPDATE_START.matcher(first).find() && !lower.matches("^(?:i need|i would|i'd)\\b.*")) {
            first = "I wanted to let you know that " + lowerFirst(first);
        }
        sentences.set(0, first);
        StringBuilder sb = new StringBuilder();
        for (String s : sentences) sb.append(sb.length() > 0 ? " " : "").append(s);
        String out = expandContractions(sb.toString());
        if (request && !out.toLowerCase(Locale.ROOT).matches(".*\\b(?:thank you|thanks)\\b.*")) out += "\n\nThank you.";
        return out;
    }

    /** "add that the venue changed" during review: one more polished sentence. */
    public static String addSentence(String body, String addition) {
        String extra = expandContractions(TextPolisher.correct(stripBodyLead(addition)));
        if (body == null || body.trim().isEmpty()) return extra;
        // Before a closing "Thank you." so the courtesy stays last.
        String b = body.trim();
        if (b.endsWith("\n\nThank you.")) return b.substring(0, b.length() - 12) + " " + extra + "\n\nThank you.";
        return b + " " + extra;
    }

    /** A more formal version: no contractions, "Could you kindly", "I would like to inform you that". */
    public static String formal(String body) {
        String b = expandContractions(body == null ? "" : body);
        b = b.replace("I wanted to let you know that ", "I would like to inform you that ")
                .replaceAll("(?i)^thanks\\b", "Thank you")
                .replace("Could you please ", "Could you kindly ")
                .replaceAll("\\bThanks\\b", "Thank you");
        if (!b.matches("(?s).*\\b(?:Thank you|Thanks)\\b.*")) b = b + "\n\nThank you for your time.";
        return b;
    }

    /** A shorter version: lead-ins, filler words and the courtesy line go; the facts stay. */
    public static String shorter(String body) {
        String b = body == null ? "" : body;
        b = b.replaceAll("\\n\\nThank you(?: for your time)?\\.$", "")
                .replaceAll("(?:I wanted to let you know that|I would like to inform you that|Just to let you know,) (\\w)",
                        "\u0001$1")
                .replaceAll("(?i)\\b(?:really|actually|basically|just|very|kindly) ", "")
                .replace("Could you please ", "Please ").replace("Could you kindly ", "Please ")
                .replaceAll("\\s+", " ").trim();
        // Capitalise what the removed lead-in left behind.
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < b.length(); i++) {
            char ch = b.charAt(i);
            if (ch == '\u0001' && i + 1 < b.length()) {
                sb.append(Character.toUpperCase(b.charAt(++i)));
            } else if (ch != '\u0001') {
                sb.append(ch);
            }
        }
        // "Please send the report?" -> "Please send the report."
        return sb.toString().replaceAll("(Please [^.?!]*)\\?", "$1.");
    }

    /** A friendlier version: contractions back and no stiff lead-ins. */
    public static String casual(String body) {
        return TextPolisher.casual(body == null ? "" : body.replace("I would like to inform you that ", "Just a heads-up, ")
                .replace("Could you kindly ", "Could you please ").replace("\n\nThank you for your time.", "\n\nThanks!"));
    }

    private static final Pattern PROPER_DAYS = Pattern.compile("\\b(monday|tuesday|wednesday|thursday|friday|saturday|sunday|"
            + "january|february|april|june|july|august|september|october|november|december|diwali|pongal|christmas)\\b");

    /** Weekdays, months (not "may"/"march", which are also verbs) and festivals get capitals. */
    static String capitalizeNames(String text) {
        Matcher m = PROPER_DAYS.matcher(text);
        StringBuffer out = new StringBuffer();
        while (m.find()) m.appendReplacement(out, capitalize(m.group(1)));
        m.appendTail(out);
        return out.toString();
    }

    static String expandContractions(String text) {
        String t = capitalizeNames(text);
        for (String[] e : EXPAND) {
            t = t.replaceAll("\\b" + Pattern.quote(e[0]) + "\\b", Matcher.quoteReplacement(e[1]));
            String cap = Character.toUpperCase(e[0].charAt(0)) + e[0].substring(1);
            String capTo = Character.toUpperCase(e[1].charAt(0)) + e[1].substring(1);
            if (!cap.equals(e[0])) t = t.replaceAll("\\b" + Pattern.quote(cap) + "\\b", Matcher.quoteReplacement(capTo));
        }
        return t;
    }

    private static List<String> sentences(String t) {
        List<String> out = new ArrayList<>();
        Matcher m = Pattern.compile("[^.!?]+[.!?]*").matcher(t);
        while (m.find()) {
            String s = m.group().trim();
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    private static String lowerFirst(String s) {
        if (s.startsWith("I ") || s.startsWith("I'")) return s;
        return s.isEmpty() ? s : Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }

    /** The whole email: greeting, a blank line, the body, a blank line, the signature. */
    public static String compose(String greeting, String body, String signature) {
        StringBuilder sb = new StringBuilder();
        if (greeting != null && !greeting.isEmpty()) sb.append(greeting).append("\n\n");
        sb.append(body == null ? "" : body.trim());
        if (signature != null && !signature.trim().isEmpty()) sb.append("\n\n").append(signature.trim());
        return sb.toString();
    }

    /** How the draft is read aloud: "Subject: X. Hi Ravi, <body> Best regards, Arun." (phone numbers skipped). */
    public static String spoken(Draft d, String signature) {
        StringBuilder sb = new StringBuilder();
        if (!d.subject.isEmpty()) sb.append("Subject: ").append(d.subject).append(". ");
        sb.append(d.greeting()).append(' ').append(d.body.replaceAll("\\s*\\n+\\s*", " ").trim());
        if (signature != null && !signature.trim().isEmpty()) {
            StringBuilder sig = new StringBuilder();
            for (String line : signature.trim().split("\\n")) {
                String l = line.trim();
                if (l.isEmpty() || l.replaceAll("[^0-9]", "").length() >= 6 || l.contains("@") || l.startsWith("http")) continue;
                sig.append(sig.length() > 0 ? " " : "").append(l);
            }
            if (sig.length() > 0) sb.append(' ').append(sig);
        }
        String s = sb.toString().trim();
        return s.matches("(?s).*[.!?,]$") ? s.replaceAll(",$", ".") : s + ".";
    }

    // ------------------------------------------------------------------ on-device AI safety

    /**
     * The AI's rewrite with any greeting or sign-off it added removed, or null when it can't be
     * trusted: empty, far longer, or with numbers or names that weren't in the user's words.
     */
    public static String safeRewrite(String original, String candidate) {
        if (candidate == null || original == null) return null;
        String c = candidate.trim().replaceAll("^[\"“']+|[\"”']+$", "").trim();
        c = c.replaceFirst("(?is)^subject:[^\\n]*\\n+", "");
        c = c.replaceFirst("(?i)^(?:hi|hello|dear|hey)\\b[^,\\n]{0,40},?\\s*\\n+", "");
        c = c.replaceFirst("(?is)\\n+\\s*(?:best regards|kind regards|warm regards|regards|best|sincerely|yours sincerely|"
                + "yours truly|thanks|cheers)\\s*,?\\s*(?:\\n.*)?$", "");
        c = c.trim();
        if (c.isEmpty() || c.contains("[") || c.contains("<") || c.length() > original.length() * 3 + 80) return null;
        String o = original.toLowerCase(Locale.ROOT);
        Matcher num = Pattern.compile("\\d+").matcher(c);
        while (num.find()) if (!o.contains(num.group())) return null;
        // Capitalised words after the first of a sentence are names/places: they must come from the user.
        Matcher word = Pattern.compile("(?<=[a-z,;:] )([A-Z][a-z]+)").matcher(c);
        while (word.find()) {
            String w = word.group(1).toLowerCase(Locale.ROOT);
            if (!o.contains(w) && !COMMON_CAPS.contains(w)) return null;
        }
        return c;
    }

    /** Capitalised words the AI may use freely (a weekday or month it adds would be a new fact). */
    private static final Set<String> COMMON_CAPS = new HashSet<>(Arrays.asList("i", "thank", "please", "best", "regards"));
}
