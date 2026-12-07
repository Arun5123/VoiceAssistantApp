package com.example.voiceassistant.features.focusfilter;

import com.example.voiceassistant.features.timetools.FocusPlan;
import com.example.voiceassistant.utils.TimeParser;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Understands the focus-filter phrasings. Pure parsing, so it is unit-tested without Android.
 *
 * <p>Starts: "focus mode for 2 hours", "focus mode till 4", "only important notifications",
 * "only important notifications till 5 pm", "turn on the notification filter", "filter my
 * notifications for an hour", "hold my notifications". Stops: "stop focus mode" (only while the
 * filter is on, else the pomodoro's), "turn off the notification filter", "show all notifications
 * again". Status: "is focus mode on", "anything important so far" (while on).
 *
 * <p>Left to others on purpose: "start a focus session" / "start focus mode for 50 minutes" (pomodoro, which
 * the filter follows anyway) and "I'm in a meeting till 4" (comms busy mode, which the filter also
 * follows).
 */
final class FocusCommand {
    enum Action { ON, OFF, STATUS, SO_FAR }

    final Action action;
    /** ON: the spoken end ("2 hours", "4", "5 pm"), or "" for the default. */
    final String end;

    private FocusCommand(Action action, String end) {
        this.action = action;
        this.end = end == null ? "" : end.trim();
    }

    private static final String LEAD = "^(?:(?:hey |ok |okay |jarvis |please |can you |could you )*)";
    private static final String TAIL = "(?: jarvis)?(?: please)?$";
    /** " for 2 hours", " till 4", " until 5:30 pm", " for the next hour". */
    private static final String END = "(?: (?:for|till|until|untill|til|upto|up to) (?:the next )?(.+?))?";

    private static final String FILTER_NAME = "(?:focus filter|notification filter|notifications filter|important(?:[- ]only)? mode"
            + "|priority mode|priority only mode|important notifications mode)";

    private static final Pattern ON_NAMED = Pattern.compile(LEAD
            + "(?:turn on |switch on |start |enable |activate |put on |go into |set )?(?:the |my )?" + FILTER_NAME
            + "(?: on)?" + END + TAIL);
    private static final Pattern ON_IMPORTANT = Pattern.compile(LEAD
            + "(?:(?:only|just) (?:show |tell me |announce |give me |alert me (?:for|about|to) |notify me (?:for|about) )?"
            + "(?:the )?important (?:notifications|messages|alerts|stuff|things|ones)(?: only)?"
            + "|important (?:notifications|messages|alerts) only)" + END + TAIL);
    private static final Pattern ON_FILTER = Pattern.compile(LEAD
            + "(?:filter|hold|screen) (?:my |the |all )?(?:notifications|messages|alerts)" + END + TAIL);
    /** "focus mode for 2 hours", "focus mode till 4": only with hours or a clock time (minutes stay pomodoro). */
    private static final Pattern ON_FOCUS = Pattern.compile(LEAD
            + "(?:turn on |switch on |start |enable |activate |put on |go into |put me in |i need |i want )?(?:the |a )?"
            + "focus mode(?: on)? (?:for|till|until|untill|til|upto|up to) (?:the next )?(.+?)" + TAIL);

    private static final Pattern OFF_NAMED = Pattern.compile(LEAD
            + "(?:(?:turn off|switch off|stop|end|disable|cancel|exit|deactivate) (?:the |my )?" + FILTER_NAME
            + "|(?:the )?" + FILTER_NAME + " off"
            + "|show (?:me )?all (?:my )?notifications(?: again)?|back to all notifications|stop filtering(?: my notifications)?"
            + "|(?:stop|don't) hold(?:ing)? my notifications)" + TAIL);
    private static final Pattern OFF_FOCUS = Pattern.compile(LEAD
            + "(?:(?:turn off|switch off|stop|end|disable|cancel|exit|quit|finish) (?:the |my )?focus(?: mode)?"
            + "|(?:the )?focus mode off|focus (?:mode )?(?:is )?over|(?:i'?m|i am|im) (?:done focusing|out of focus mode))" + TAIL);
    private static final Pattern STATUS = Pattern.compile(LEAD
            + "(?:is|am i in) (?:the |my )?(?:" + FILTER_NAME + "|focus mode)(?: still)?(?: on| active| running)?" + TAIL);
    private static final Pattern SO_FAR = Pattern.compile(LEAD
            + "(?:(?:is there |was there |have i got |did i get |do i have )?anything important(?: so far| yet)?"
            + "|what(?:'s| is| has) (?:come|been held|held)(?: in)?(?: so far)?|what have you held(?: back)?)" + TAIL);

    /** The command, or null when it isn't one. {@code filterOn}: whether the filter's own period is running. */
    static FocusCommand parse(String command, boolean filterOn) {
        if (command == null) return null;
        String c = command.toLowerCase(Locale.ROOT).trim().replaceAll("[?.!,]+$", "").replaceAll("\\s+", " ");
        if (c.isEmpty()) return null;
        if (OFF_NAMED.matcher(c).matches()) return new FocusCommand(Action.OFF, "");
        if (filterOn && OFF_FOCUS.matcher(c).matches()) return new FocusCommand(Action.OFF, "");
        if (STATUS.matcher(c).matches()) return new FocusCommand(Action.STATUS, "");
        if (filterOn && SO_FAR.matcher(c).matches()) return new FocusCommand(Action.SO_FAR, "");
        Matcher m = ON_FOCUS.matcher(c);
        if (m.matches()) {
            String end = m.group(1);
            // Hours or a clock time is ours ("start focus mode for 2 hours"); minutes alone go to the
            // pomodoro when it claims them ("start focus mode for 50 minutes"), else they're ours too.
            if (!hasHoursOrClock(end) && FocusPlan.parse(c) != null) return null;
            return new FocusCommand(Action.ON, end);
        }
        for (Pattern p : new Pattern[]{ON_NAMED, ON_IMPORTANT, ON_FILTER}) {
            m = p.matcher(c);
            if (m.matches()) return new FocusCommand(Action.ON, m.group(1));
        }
        return null;
    }

    private static final Pattern CLOCKISH = Pattern.compile("\\d|\\b(?:noon|midnight|evening|lunch|o'?clock|half past|quarter"
            + "|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve)\\b");

    /** "2 hours", "an hour", "4", "5 pm", "noon": yes; "50 minutes": no (a pomodoro length). */
    static boolean hasHoursOrClock(String end) {
        if (end == null) return false;
        String e = end.trim();
        if (e.matches(".*\\b(?:hours?|hrs?)\\b.*")) return true;
        if (e.matches(".*\\b(?:minutes?|mins?|seconds?)\\b.*")) return false;
        return CLOCKISH.matcher(e).find();
    }

    private static final Pattern BARE_HOUR = Pattern.compile("^(?:about |around )?(\\d{1,2})(?:[:.](\\d{2}))?$");
    private static final String[] WORD_HOURS = {"one", "two", "three", "four", "five", "six", "seven", "eight", "nine",
            "ten", "eleven", "twelve"};

    /**
     * When the spoken end falls: a duration counts from now ("2 hours"), a clock time is its next
     * occurrence ("4" at 1 PM is 4 PM, "5 pm", "half past 3"). -1 when there is no usable time.
     */
    static long endAt(String end, long now, ZoneId zone) {
        if (end == null || end.trim().isEmpty()) return -1;
        String e = end.trim().toLowerCase(Locale.ROOT).replaceAll("\\b(?:today|this evening|this afternoon)\\b", "").trim();
        for (int i = 0; i < WORD_HOURS.length; i++) e = e.replaceAll("^" + WORD_HOURS[i] + "(?= o'?clock|$)", String.valueOf(i + 1));
        long seconds = TimeParser.parseDurationSeconds(e);
        if (seconds > 0) return now + seconds * 1000L;
        Matcher m = BARE_HOUR.matcher(e);
        int hour, minute;
        boolean ambiguous;
        if (m.matches()) {
            hour = Integer.parseInt(m.group(1));
            minute = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            ambiguous = hour >= 1 && hour <= 12;
        } else {
            TimeParser.Clock clock = TimeParser.parseClock(e);
            if (clock == null) return -1;
            hour = clock.hour;
            minute = clock.minute;
            ambiguous = clock.ambiguous;
        }
        if (hour > 23 || minute > 59) return -1;
        ZonedDateTime base = Instant.ofEpochMilli(now).atZone(zone).withSecond(0).withNano(0);
        ZonedDateTime at = base.withHour(hour % 24).withMinute(minute);
        if (ambiguous) {
            // "till 4": the next 4 o'clock, morning or afternoon.
            ZonedDateTime am = base.withHour(hour % 12).withMinute(minute);
            ZonedDateTime pm = am.plusHours(12);
            at = am.toInstant().toEpochMilli() > now ? am : pm.toInstant().toEpochMilli() > now ? pm : am.plusDays(1);
        } else if (at.toInstant().toEpochMilli() <= now) {
            at = at.plusDays(1);
        }
        return at.toInstant().toEpochMilli();
    }
}
