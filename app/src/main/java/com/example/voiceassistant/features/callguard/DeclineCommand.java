package com.example.voiceassistant.features.callguard;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Polite auto-decline commands (pure parsing of the lower-case English command):
 * <ul>
 *   <li>START: "if anyone calls in the next hour, text them I'm in a meeting", "decline calls till 5 except Amma",
 *       "reject all calls for 30 minutes and tell them I'm driving", "decline calls from everyone until 4 without texting"</li>
 *   <li>STOP: "stop declining", "stop declining calls", "turn off auto decline", "take calls again"</li>
 *   <li>STATUS: "am I declining calls", "is auto decline on", "who did you decline"</li>
 * </ul>
 */
final class DeclineCommand {
    enum Kind { START, STOP, STATUS }

    final Kind kind;
    /** What followed "until/for/in the next" ("5", "the next hour", "30 minutes"); "" when not said. */
    final String window;
    /** The words to text callers as spoken; "" when not said. */
    final String text;
    /** "Without texting" / "just decline". */
    final boolean noText;
    /** "Everyone", "unknown numbers too". */
    final boolean everyone;
    /** Spoken names after "except". */
    final List<String> exceptions;

    private DeclineCommand(Kind kind, String window, String text, boolean noText, boolean everyone, List<String> exceptions) {
        this.kind = kind;
        this.window = window == null ? "" : window.trim();
        this.text = text == null ? "" : text.trim();
        this.noText = noText;
        this.everyone = everyone;
        this.exceptions = exceptions == null ? new ArrayList<>() : exceptions;
    }

    private static final String LEAD = "^(?:hey jarvis |jarvis |ok |okay |please |can you |could you |would you )*";

    private static final Pattern STOP = Pattern.compile(LEAD + "(?:(?:stop|cancel|end|turn off|switch off|disable|quit|no more) "
            + "(?:the )?(?:auto(?:matic)?(?:ally)?[ -]?)?(?:declin(?:e|ing)|reject(?:ing)?)(?: (?:my |incoming |all )?calls)?(?: mode)?"
            + "|(?:take|accept|allow|let) (?:my )?calls (?:again|through again|ring again)|(?:let|make) (?:my )?calls ring again"
            + "|stop auto declining|don'?t decline (?:my )?calls anymore)(?: now)?(?: please)?$");
    private static final Pattern STATUS = Pattern.compile(LEAD + "(?:(?:am i|are you|is jarvis) (?:still )?(?:auto[ -]?)?declining (?:my )?calls"
            + "|is (?:the )?auto[ -]?decline (?:still )?(?:on|active|running)|who (?:did you|have you) (?:decline|declined|reject|rejected)"
            + "(?: so far)?|(?:how many|which) calls (?:did you|have you) (?:decline|declined|reject|rejected)(?: so far)?)$");

    private static final String ANYONE = "(?:anyone|anybody|someone|somebody|any one|people|everyone|everybody|any caller|a call comes|any call comes)";
    private static final Pattern IF_ANYONE = Pattern.compile(LEAD + "(?:if|when|whenever) " + ANYONE + "(?: calls?(?: me)?)?\\b(.*)$");
    private static final Pattern DECLINE = Pattern.compile(LEAD + "(?:auto[ -]?)?(?:decline|reject|cut|auto decline|auto reject|don'?t take|do not take|turn down|hold) "
            + "(?:all |my |incoming |any |every |the )*(?:phone )?calls?\\b(.*)$");

    /** "text them (that) ...", "tell them ...", "reply ...", up to an "except" clause. */
    private static final Pattern TEXT = Pattern.compile("(?:^|,? and |,? then |, |\\s)(?:text|message|sms|tell|reply to|reply|send) "
            + "(?:them|him|her|the callers?|each (?:one|caller)|people|everyone|back)?(?: with)?(?: a (?:text|message|sms))?(?: that| saying| to say|:)? ?(.+?)"
            + "(?=,? except\\b|$)");
    private static final Pattern EXCEPT = Pattern.compile("\\bexcept(?: for| from)? (.+?)(?=,? (?:and )?(?:text|message|sms|tell|reply)\\b"
            + "| (?:until|till|untill|upto|up to|for|in the next|within the next|during the next|for the next)\\b|$)");
    private static final Pattern WINDOW = Pattern.compile("\\b(?:(?:in|within|during|for|over) the next|for|until|till|untill|upto|up to) "
            + "((?:an? |one |the next )?hour|half an hour|(?:a )?couple of hours|\\d+(?:\\.\\d+)? ?(?:hours?|hrs?|minutes?|mins?)"
            + "|(?:one|two|three|four|five|six|ten|fifteen|twenty|thirty|forty five|forty) (?:hours?|minutes?)"
            + "|\\d{1,2}(?:[:.]\\d{2})?(?: ?[ap]\\.?m\\.?)?(?: o'?clock)?|noon|evening|tonight|the evening|lunch(?: time)?|the afternoon|afternoon)\\b");
    private static final Pattern NO_TEXT = Pattern.compile("\\b(?:without (?:a |any )?(?:text|message|sms|texting|messaging)|don'?t (?:text|message|sms)"
            + "|do not (?:text|message)|no (?:text|message|sms)|just decline|just reject)\\b");
    private static final Pattern EVERYONE = Pattern.compile("\\b(?:everyone|everybody|all numbers|unknown (?:numbers|callers) (?:too|as well)"
            + "|including unknown|even unknown|unknown numbers included|from anyone at all)\\b");

    static DeclineCommand parse(String command) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (STOP.matcher(c).matches()) return new DeclineCommand(Kind.STOP, "", "", false, false, null);
        if (STATUS.matcher(c).matches()) return new DeclineCommand(Kind.STATUS, "", "", false, false, null);

        String rest;
        boolean ifAnyone;
        Matcher m = IF_ANYONE.matcher(c);
        if (m.matches()) {
            rest = m.group(1);
            ifAnyone = true;
        } else {
            m = DECLINE.matcher(c);
            if (!m.matches()) return null;
            rest = m.group(1);
            // "reject the call" / "cut the call" means the ringing call, not a decline window.
            if (rest.trim().isEmpty() && !c.endsWith("calls")) return null;
            ifAnyone = false;
        }
        rest = " " + rest.trim();
        boolean noText = NO_TEXT.matcher(rest).find();
        List<String> except = new ArrayList<>();
        Matcher ex = EXCEPT.matcher(rest);
        String withoutExcept = rest;
        if (ex.find()) {
            for (String n : ex.group(1).split(",| and | or ")) {
                String name = n.trim().replaceAll("^(?:for|from) ", "");
                if (!name.isEmpty()) except.add(name);
            }
            withoutExcept = (rest.substring(0, ex.start()) + " " + rest.substring(ex.end())).replaceAll("\\s+", " ");
        }
        String text = "";
        String before = withoutExcept;
        if (!noText) {
            Matcher t = TEXT.matcher(withoutExcept);
            if (t.find()) {
                text = t.group(1).trim().replaceAll("^(?:that|saying) ", "");
                before = withoutExcept.substring(0, t.start());
            }
        }
        // "If anyone calls" needs something to do with them: a text or "decline".
        if (ifAnyone && text.isEmpty() && !before.matches(".*\\b(?:decline|reject|cut)\\b.*")) return null;
        String window = "";
        Matcher w = WINDOW.matcher(before);
        if (w.find()) {
            window = w.group(1);
        } else {
            w = WINDOW.matcher(text);
            if (w.find()) window = w.group(1);
        }
        boolean everyone = EVERYONE.matcher(c).find();
        return new DeclineCommand(Kind.START, window, text, noText, everyone, except);
    }

    // ---------------------------------------------------------------- the end time

    private static final Pattern HOUR_ONLY = Pattern.compile("^(\\d{1,2})(?:[:.](\\d{2}))?(?: o'?clock)?$");
    private static final Pattern CLOCK = Pattern.compile("^(\\d{1,2})(?:[:.](\\d{2}))? ?([ap])\\.?m\\.?$");

    /**
     * When the window ends; -1 when the phrase isn't a time. "5" is the next 5 o'clock (morning
     * or evening, whichever comes first), "the next hour" an hour from now.
     */
    static long resolveEnd(String phrase, long now, TimeZone tz) {
        if (phrase == null || phrase.trim().isEmpty()) return -1;
        String p = phrase.trim().toLowerCase(Locale.ROOT).replaceFirst("^the next ", "");
        if (p.matches("half an hour")) return now + 30 * 60_000L;
        if (p.matches("(?:an? |one )?hour")) return now + 3_600_000L;
        if (p.matches("(?:a )?couple of hours")) return now + 2 * 3_600_000L;
        Matcher d = Pattern.compile("^(\\d+(?:\\.\\d+)?|one|two|three|four|five|six|ten|fifteen|twenty|thirty|forty five|forty) ?(hours?|hrs?|minutes?|mins?)$").matcher(p);
        if (d.matches()) {
            double n = number(d.group(1));
            long unit = d.group(2).startsWith("h") ? 3_600_000L : 60_000L;
            return n > 0 ? now + (long) (n * unit) : -1;
        }
        Matcher c = CLOCK.matcher(p);
        if (c.matches()) {
            int h = Integer.parseInt(c.group(1));
            int min = c.group(2) == null ? 0 : Integer.parseInt(c.group(2));
            if (h < 1 || h > 12 || min > 59) return -1;
            int hour = (h % 12) + ("p".equals(c.group(3)) ? 12 : 0);
            return nextAt(hour, min, now, tz);
        }
        Matcher b = HOUR_ONLY.matcher(p);
        if (b.matches()) {
            int h = Integer.parseInt(b.group(1));
            int min = b.group(2) == null ? 0 : Integer.parseInt(b.group(2));
            if (h > 23 || min > 59) return -1;
            long a = nextAt(h, min, now, tz);
            if (h >= 1 && h <= 12) a = Math.min(a, nextAt((h % 12) + 12, min, now, tz));
            return a;
        }
        if (p.matches("noon|lunch(?: time)?")) return nextAt(13, 0, now, tz);
        if (p.matches("(?:the )?afternoon")) return nextAt(16, 0, now, tz);
        if (p.matches("(?:the )?evening")) return nextAt(18, 0, now, tz);
        if (p.matches("tonight")) return nextAt(21, 0, now, tz);
        return -1;
    }

    private static double number(String s) {
        switch (s) {
            case "one": return 1;
            case "two": return 2;
            case "three": return 3;
            case "four": return 4;
            case "five": return 5;
            case "six": return 6;
            case "ten": return 10;
            case "fifteen": return 15;
            case "twenty": return 20;
            case "thirty": return 30;
            case "forty": return 40;
            case "forty five": return 45;
            default:
                try {
                    return Double.parseDouble(s);
                } catch (NumberFormatException e) {
                    return -1;
                }
        }
    }

    static long nextAt(int hour, int minute, long now, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() <= now) c.add(Calendar.DAY_OF_MONTH, 1);
        return c.getTimeInMillis();
    }

    // ---------------------------------------------------------------- the text

    /** Sent when the user didn't say what to text. */
    static final String DEFAULT_TEXT = "Sorry, I can't take your call right now. I'll call you back soon.";

    /**
     * The words callers get, as a short human text: "i'm in a meeting" -> "Sorry, I'm in a
     * meeting. I'll call you back." A message that already apologises or promises a call back is
     * only tidied.
     */
    static String callerText(String spoken, java.util.function.UnaryOperator<String> polish) {
        if (spoken == null || spoken.trim().isEmpty()) return DEFAULT_TEXT;
        String t = spoken.trim().replaceFirst("^(?:that|saying) ", "");
        // Words the user said about the window ("till 5") stay: they tell the caller when.
        String body = polish.apply(t).trim();
        if (body.isEmpty()) return DEFAULT_TEXT;
        String lower = body.toLowerCase(Locale.ROOT);
        boolean sorry = lower.matches("^(?:sorry|hi|hello|hey|apologies)\\b.*");
        boolean promise = lower.matches(".*\\b(?:call (?:you )?back|ring you back|call you later|get back to you|talk later|speak later)\\b.*");
        boolean aboutMe = lower.matches("^(?:i'm|i am|i'll|i will|i've|i have|in a|busy|driving|at |on (?:a|the) |out|away).*");
        if (aboutMe && !sorry) body = "Sorry, " + (body.startsWith("I") ? body : Character.toLowerCase(body.charAt(0)) + body.substring(1));
        if (!promise && aboutMe) body = body.replaceAll("[.!]$", "") + ". I'll call you back.";
        return body;
    }
}
