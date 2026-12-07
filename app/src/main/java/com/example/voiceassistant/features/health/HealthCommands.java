package com.example.voiceassistant.features.health;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Recognises the health commands in an English, lower-case, punctuation-stripped utterance. Every
 * pattern is specific on purpose so general questions ("how many steps are in a mile", "what is
 * BMI") still reach the web answers.
 */
final class HealthCommands {
    private HealthCommands() {}

    enum Kind {
        STEPS, WATER_LOG, WATER_STATUS, WATER_REMIND_ON, WATER_REMIND_OFF, BMI, BREATHING,
        EYES_ON, EYES_OFF, SCREEN_TIME, BEDTIME_ON, BEDTIME_OFF, BEDTIME_STATUS,
        SLEEP_REPORT, BEDTIME_SET, WIND_DOWN_ON, WIND_DOWN_OFF, SLEEP_COACH_ON, SLEEP_COACH_OFF,
        STEP_GOAL_SET, STEP_GOAL_ASK, STEP_NUDGE_ON, STEP_NUDGE_OFF, STEPS_WEEK
    }

    static final int WATER_DEFAULT_MINUTES = 120;
    static final int WATER_MIN_MINUTES = 30;
    static final int WATER_MAX_MINUTES = 240;
    static final int EYES_DEFAULT_MINUTES = 20;
    static final int EYES_DEFAULT_SPAN_MINUTES = 120;
    static final int EYES_MAX_SPAN_MINUTES = 8 * 60;

    static final class Cmd {
        final Kind kind;
        /** WATER_LOG: glasses (250 ml each). */
        int glasses;
        /** WATER_LOG: what the amount was said as ("glass", "bottle", "ml", "litre"). */
        String unit = "glass";
        /** WATER_REMIND_ON / EYES_ON: minutes between reminders, 0 = default. */
        int intervalMinutes;
        /** EYES_ON: how long to keep reminding, minutes. */
        int spanMinutes;
        /** BEDTIME_ON: {hour, minute} or null when no time was said. */
        int[] clock;
        /** SCREEN_TIME: app name, or null for the whole phone. */
        String app;
        /** STEPS / SCREEN_TIME: yesterday instead of today. */
        boolean yesterday;
        /** SCREEN_TIME / SLEEP_REPORT: the last seven days / nights. */
        boolean week;
        /** SLEEP_REPORT: the question was about sleep ("how did I sleep"), not just the phone. */
        boolean aboutSleep;
        /** STEP_GOAL_SET: the goal, 0 to clear it, -1 when not said. */
        int goal = -1;

        Cmd(Kind kind) {
            this.kind = kind;
        }
    }

    /** True for the commands that must be seen before the built-ins (reminders, alarms, time, email...). */
    static boolean isEarly(Kind k) {
        switch (k) {
            case WATER_REMIND_ON:
            case WATER_REMIND_OFF:
            case EYES_ON:
            case EYES_OFF:
            case BEDTIME_ON:
            case BEDTIME_OFF:
            case BEDTIME_STATUS:
            case SCREEN_TIME:
            case SLEEP_REPORT:
            case BEDTIME_SET:
            case WIND_DOWN_ON:
            case WIND_DOWN_OFF:
            case SLEEP_COACH_ON:
            case SLEEP_COACH_OFF:
            case STEP_GOAL_SET:
            case STEP_NUDGE_ON:
            case STEP_NUDGE_OFF:
                return true;
            default:
                return false;
        }
    }

    // Never treat a possible emergency as a relaxation request.
    private static final Pattern EMERGENCY = Pattern.compile("\\b(?:emergency|sos|urgent|urgently|ambulance|hospital|"
            + "doctor|chest pain|heart attack|attack|can't breathe|cant breathe|cannot breathe|can not breathe|"
            + "unable to breathe|not able to breathe|difficulty breathing|short of breath|breathless|suicid\\w*|"
            + "kill myself|end my life|hurt myself|harm myself|die|dying|bleeding|faint\\w*|unconscious|police|"
            + "help me please|call for help)\\b");

    // No bare "end": "remind me to drink water at the end of the day" is not a request to stop.
    private static final String OFF_WORDS = "(?:stop|cancel|turn off|switch off|disable|delete|remove|"
            + "no more|don't|do not|dont|pause)";
    private static final Pattern OFF = Pattern.compile("\\b" + OFF_WORDS + "\\b");
    private static final Pattern STATUS_Q = Pattern.compile("^(?:are|is|do i have|have i|did i)\\b");

    // ---- water ----
    private static final String QTY = "(\\d{1,4}|a|an|one|two|three|four|five|six|seven|eight|nine|ten|another|a couple of|couple of|half a)";
    private static final String UNIT = "(glass|glasses|cup|cups|tumbler|tumblers|bottle|bottles|litre|litres|liter|liters|"
            + "l|ml|millilitre|millilitres|milliliter|milliliters)";
    private static final String TAIL = "(?:\\s+(?:just now|now|right now|today|already|so far|this morning|just))*$";
    private static final Pattern WATER_DRANK = Pattern.compile("^(?:jarvis\\s+)?(?:i\\s+|i've\\s+|ive\\s+|i have\\s+)?"
            + "(?:just\\s+|already\\s+)?(?:drank|drunk|had|have had|have drunk|finished|consumed|i drink|took)\\s+"
            + "(?:" + QTY + "\\s+)?(?:more\\s+)?(?:" + UNIT + "\\s+)?(?:of\\s+)?(?:drinking\\s+)?water" + TAIL);
    private static final Pattern WATER_DRANK_I = Pattern.compile("^(?:i\\s+)(?:just\\s+)?drink\\s+"
            + "(?:" + QTY + "\\s+)?(?:" + UNIT + "\\s+)?(?:of\\s+)?water" + TAIL);
    private static final Pattern WATER_LOG = Pattern.compile("^(?:please\\s+)?(?:log|add|record|track|count|mark)\\s+"
            + "(?:" + QTY + "\\s+)?(?:more\\s+)?(?:" + UNIT + "\\s+)?(?:of\\s+)?(?:drinking\\s+)?water"
            + "(?:\\s+(?:intake|drunk|drank))?" + TAIL);
    private static final Pattern WATER_STATUS = Pattern.compile(
            "\\bhow (?:much water|many (?:glasses|cups|litres|liters|bottles)(?: of water)?)\\s+(?:did|have|i've|ive|i have)\\s+"
                    + "(?:i\\s+)?(?:drink|drank|drunk|had|have)\\b"
                    + "|\\b(?:my|today's|todays)\\s+water(?:\\s+intake| count| status)?(?:\\s+(?:today|so far))?$"
                    + "|^water intake(?:\\s+(?:today|so far))?$"
                    + "|\\bdid i drink enough water\\b|\\bhave i (?:had|drunk) enough water\\b");
    private static final Pattern WATER_REMIND = Pattern.compile(
            "\\b(?:remind|reminder|reminders|reminding|alert me)\\b.*\\b(?:drink(?:ing)?\\s+(?:some\\s+|more\\s+|enough\\s+|a\\s+|"
                    + "a glass of\\s+)?water|have\\s+(?:some\\s+)?water|hydrat\\w*)\\b"
                    + "|\\b(?:drinking\\s+)?water\\s+(?:reminder|reminders|alerts?)\\b"
                    + "|\\bhydration\\s+(?:reminder|reminders|alerts?)\\b");
    private static final Pattern NOT_DRINKING = Pattern.compile("\\bwater(?:ing)?\\s+(?:the|my)?\\s*(?:plants?|garden|lawn|flowers?|trees?|pots?)\\b"
            + "|\\b(?:water|electricity) bill\\b|\\bwater (?:can|tank|motor|pump|heater|purifier|filter)\\b");

    // ---- eyes ----
    private static final Pattern EYES = Pattern.compile("\\b(?:rest(?:ing)? my eyes|relax my eyes|rest your eyes|eye breaks?|"
            + "eye rest|eye reminders?|eye break reminders?|eyes? exercise reminders?|breaks? for my eyes|20 20 20|"
            + "twenty twenty twenty|look away from the screen)\\b");
    private static final Pattern EYES_START = Pattern.compile("\\b(?:remind|reminder|reminders|reminding|start|turn on|"
            + "switch on|enable|set|begin)\\b");

    // ---- bedtime ----
    private static final Pattern BEDTIME = Pattern.compile("\\b(?:bedtime|bed time|sleep time)\\b");
    private static final Pattern SLEEP_TASK = Pattern.compile("\\b(?:remind|reminding)\\b.*\\b(?:to|about|that|when|it's time to)\\s+"
            + "(?:go to sleep|go to bed|sleep|hit the bed|hit the sack|wind down)\\b");
    private static final Pattern BEDTIME_SET = Pattern.compile("\\b(?:remind|reminder|reminders|set|start|turn on|enable|"
            + "change)\\b");
    private static final Pattern BEDTIME_ASK = Pattern.compile("^(?:what's|whats|what is|when is|what time is)\\s+(?:my\\s+)?"
            + "(?:bedtime|bed time|sleep time)(?:\\s+reminder)?$|^(?:is|do i have)\\s+(?:my\\s+|a\\s+)?bedtime reminder");
    private static final Pattern ONE_OFF_DAY = Pattern.compile("\\b(?:tomorrow|tonight only|day after|on (?:monday|tuesday|"
            + "wednesday|thursday|friday|saturday|sunday)|in \\d+ (?:minutes?|mins?|hours?)|after \\d+)\\b");
    private static final Pattern NOT_BEDTIME = Pattern.compile("\\b(?:story|stories|song|songs|music|lullaby|routine ideas|tea)\\b");

    // ---- sleep coach ----
    private static final Pattern WEEK = Pattern.compile("\\s*\\b(?:(?:for |in |over )?(?:this|the past|past|last|the last|whole|the whole) week|weekly|"
            + "(?:in |over |for )?(?:the )?(?:last|past) (?:7|seven) (?:days|nights)|lately|these days|recently)\\b");
    private static final Pattern WIND = Pattern.compile("\\bwind(?:ing)?[ -]?down\\b");
    private static final Pattern WIND_SET = Pattern.compile("\\b(?:remind|reminder|reminders|reminding|set|start|turn on|enable|want|change|"
            + "move|every night|nightly|at \\d)\\b");
    private static final Pattern COACH = Pattern.compile("\\b(?:sleep|bedtime|late night|night time|nighttime|morning sleep) "
            + "(?:coach|coaching|check|checks|report|reports|summary|summaries)\\b");
    private static final Pattern ON_WORDS = Pattern.compile("\\b(?:turn on|switch on|start|enable|resume|restart)\\b");
    private static final Pattern SLEEP_REPORT = Pattern.compile("^how did i sleep\\b|\\bhow (?:was|is|has been) my sleep\\b|\\bhow has my sleep been\\b"
            + "|\\bmy (?:sleep|bedtime) (?:report|pattern|patterns|summary|habits?|routine|last night)\\b|^(?:my )?sleep report$"
            + "|\\bhow late (?:was i|did i stay|did i use|was i up)(?: up)? (?:on|using|with)? ?(?:my |the )?(?:phone|mobile)\\b"
            + "|\\b(?:did i|have i been) (?:sleep(?:ing)?|go(?:ing)? to bed|stay(?:ing)? up) late\\b"
            + "|\\b(?:what time|when) did i (?:sleep|go to sleep|go to bed|fall asleep|put (?:my |the )?phone down|stop using (?:my |the )?phone)\\b"
            + "|\\blate[ -]?night (?:phone|screen|mobile) ?(?:use|usage|time)\\b|\\b(?:phone|screen) (?:use|usage|time) (?:at|last) night\\b");
    private static final Pattern BEDTIME_IS = Pattern.compile("^(?:my )?(?:usual |normal )?(?:bedtime|bed time|sleep time|sleeping time) is "
            + "(?:usually |normally )?(?:at |around |about |by )?(.+?)(?: (?:usually|normally|every night|daily))?$"
            + "|^i (?:usually |normally |generally )?(?:go to bed|go to sleep|sleep|hit the bed) (?:at|by|around) (.+?)"
            + "(?: (?:usually|normally|every night|daily))?$");

    // ---- step goal ----
    private static final Pattern STEP_GOAL = Pattern.compile("\\bsteps? (?:count )?(?:goal|target)\\b|\\b(?:goal|target) of (?:\\d+ )?steps\\b");
    private static final Pattern STEP_GOAL_ASK = Pattern.compile("\\b(?:what's|whats|what is|tell me) my (?:daily )?steps? (?:count )?(?:goal|target)\\b"
            + "|\\bdo i have a steps? (?:goal|target)\\b");
    private static final Pattern WANT_STEPS = Pattern.compile("^i (?:want|would like|need|plan) to (?:walk|do|reach|hit) (\\d[\\d.]*(?: ?(?:thousand|k))?) steps"
            + "(?: (?:a|per|every) day| daily| everyday| each day)?$");
    private static final Pattern STEP_NUDGE = Pattern.compile("\\b(?:step|steps|walk|walking) (?:reminders?|nudges?|alerts?)\\b"
            + "|^(?:please )?(?:stop |don't |dont )?(?:remind|reminding|nudge|nudging) me to (?:walk|go for a walk)"
            + "(?: more| every evening| in the evening(?:s)?| daily| every day)?$");
    private static final Pattern STEPS_WEEK = Pattern.compile("\\bhow many steps\\b.*\\b(?:this|past|last) week\\b"
            + "|\\b(?:my )?steps? (?:this|last|past) week\\b|\\b(?:my |weekly )?steps? (?:summary|report)\\b|\\bweekly steps\\b"
            + "|\\bhow (?:much|far) (?:did|have) i walk(?:ed)? this week\\b");

    // ---- steps ----
    private static final Pattern STEPS = Pattern.compile(
            "\\bhow many steps\\s*(?:(?:did|have)\\s+i\\b|i\\s+(?:walked|took|have|did|had)\\b|(?:have i|did i)\\b|today\\b|"
                    + "yesterday\\b|so far\\b|$)"
                    + "|\\b(?:my|today's|todays)\\s+(?:step count|steps|step counter)\\b(?!\\s+(?:to|for)\\b)"
                    + "|^(?:step count|step counter|steps today|steps walked today|count my steps)(?:\\s+today)?$"
                    + "|\\bhow (?:much|far) (?:did|have) i walk(?:ed)? today\\b");

    // ---- breathing ----
    private static final Pattern BREATHING = Pattern.compile("\\b(?:breathing exercises?|guide(?:d)? me through (?:a |some )?"
            + "breathing|guided breathing|breathing session|4 7 8 breathing|478 breathing|4 7 8 breath|deep breathing exercise|"
            + "help me (?:to )?relax|help me (?:to )?calm down|calm me down|i need to relax|i want to relax|"
            + "relaxation exercise|let's do (?:some )?breathing|lets do (?:some )?breathing|do (?:some |a )?breathing with me|"
            + "breathe with me)\\b");
    private static final Pattern STRESSED = Pattern.compile("^(?:i'm|i am|im|i feel|i'm feeling|i am feeling|im feeling|"
            + "feeling)\\s+(?:very |so |really |a bit |a little |a little bit |too |quite |super |extremely |kind of )*"
            + "(?:stressed|stressed out|anxious|tense|nervous|overwhelmed|restless|worried|uneasy|under pressure|under stress|"
            + "stress)(?:\\s+(?:today|now|right now|out|sir))?(?:\\s+(?:about|because of|with|due to)\\s+[a-z' ]{1,40})?$");

    // ---- BMI ----
    private static final Pattern BMI = Pattern.compile("\\b(?:bmi|b m i|body mass index)\\b");
    // Not "tell me about BMI" / "what is BMI": those are general questions for the web answers.
    private static final Pattern BMI_MINE = Pattern.compile("\\b(?:my|mine|for me|i'm|i am|im|i weigh|calculate|calc|check|"
            + "compute|work out|measure)\\b|\\d");

    // ---- screen time ----
    private static final Pattern SCREEN_TIME_WORDS = Pattern.compile("\\bscreen ?time\\b(?:\\s+(?:on|for|of|in)\\s+(.+?))?"
            + "(?:\\s+(today|yesterday|so far|so far today|till now))?$");
    private static final Pattern SCREEN_TIME_ANY = Pattern.compile("\\bscreen ?time\\b");
    private static final Pattern USED = Pattern.compile("^how (long|much time|many hours|many minutes|much)\\s+"
            + "(?:(?:did|have|was|do|had)\\s+)?i\\s+(?:been\\s+|spend\\s+time\\s+|spent\\s+time\\s+)?"
            + "(use|used|using|spend|spent|on|in)\\s+(on\\s+|in\\s+|with\\s+)?(.+?)"
            + "(?:\\s+(today|so far today|so far|till now|until now|yesterday))?$");
    private static final Pattern TIME_ON = Pattern.compile("^how (?:long|much time)\\s+(?:on|in)\\s+(.+?)\\s+(today|yesterday)$");
    private static final Pattern PHONE_USAGE = Pattern.compile("^(?:what is |what's |whats |tell me |check )?(?:my |today's |todays )?"
            + "(?:phone|mobile) usage(?:\\s+(today|yesterday))?$");
    private static final Pattern WHOLE_PHONE = Pattern.compile("^(?:my |the |this )?(?:phone|mobile|mobile phone|cell phone|"
            + "smartphone|device|smart phone|cellphone)$");

    private static final Pattern EVERY = Pattern.compile("\\bevery\\s+(?:(\\d{1,3}|an|a|one|two|three|four|five|six|"
            + "ten|fifteen|twenty|thirty|forty|forty five|half an?)\\s+)?(hours?|hrs?|minutes?|mins?|hour)\\b");
    private static final Pattern HOURLY = Pattern.compile("\\b(?:hourly|every hour)\\b");
    private static final Pattern FOR_SPAN = Pattern.compile("\\bfor (?:the next\\s+)?(\\d{1,2}|an|a|one|two|three|four|five|"
            + "six|seven|eight)\\s+(hours?|hrs?|minutes?|mins?)\\b");
    // A one-time nudge ("remind me to drink water in 30 minutes / at 5 pm") belongs to the reminder built-in.
    private static final Pattern ONE_OFF_TIME = Pattern.compile("\\b(?:tomorrow|tonight|on (?:monday|tuesday|wednesday|"
            + "thursday|friday|saturday|sunday)|in (?:\\d+|an?|half an) (?:minutes?|mins?|hours?|hrs?)|after \\d+|at \\d{1,2}|"
            + "\\d{1,2}(?:[:.\\s]\\d{2})?\\s*[ap]\\.?\\s?m)\\b");
    private static final Pattern RECURRING = Pattern.compile("\\b(?:every|hourly|regularly|reminders|throughout|all day|"
            + "keep me|stay hydrated|hydration|break reminders|eye breaks|20 20 20)\\b");
    private static final Pattern AMPM = Pattern.compile("\\b\\d{1,2}(?:[:.\\s]\\d{2})?\\s*[ap]\\.?\\s?m\\b");

    static Cmd parse(String raw) {
        if (raw == null) return null;
        String c = raw.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
        if (c.isEmpty()) return null;
        String d = NumberWords.toDigits(c);

        // The sleep coach and step goal before the reminders: "remind me to wind down at 11" isn't the bedtime reminder.
        Cmd coach = coach(c, d);
        if (coach != null) return coach;

        // Reminders first: "remind me to drink water" must not be read as a log entry.
        Cmd r = reminder(c, d);
        if (r != null) return r;

        Cmd screen = screenTime(c);
        if (screen != null) return screen;

        if (STEPS.matcher(c).find() && !c.contains("steps to ") && !c.contains("steps for ")) {
            Cmd s = new Cmd(Kind.STEPS);
            s.yesterday = c.contains("yesterday");
            return s;
        }

        Cmd water = waterLog(c);
        if (water != null) return water;
        if (WATER_STATUS.matcher(c).find()) return new Cmd(Kind.WATER_STATUS);

        if (BMI.matcher(c).find() && BMI_MINE.matcher(c).find()) return new Cmd(Kind.BMI);

        if (!EMERGENCY.matcher(c).find() && (BREATHING.matcher(c).find() || STRESSED.matcher(c).matches())) {
            return new Cmd(Kind.BREATHING);
        }
        return null;
    }

    private static Cmd coach(String c, String d) {
        boolean off = OFF.matcher(c).find();
        if (WIND.matcher(c).find()) {
            if (off) return new Cmd(Kind.WIND_DOWN_OFF);
            if (WIND_SET.matcher(d).find() || AMPM.matcher(d).find()) {
                Cmd w = new Cmd(Kind.WIND_DOWN_ON);
                w.clock = bedtimeClock(d);
                return w;
            }
            return null;
        }
        if (COACH.matcher(c).find()) {
            if (off) return new Cmd(Kind.SLEEP_COACH_OFF);
            if (ON_WORDS.matcher(c).find()) return new Cmd(Kind.SLEEP_COACH_ON);
        }
        if (SLEEP_REPORT.matcher(c).find() || COACH.matcher(c).find() && !off) {
            Cmd s = new Cmd(Kind.SLEEP_REPORT);
            s.week = WEEK.matcher(c).find();
            s.aboutSleep = c.contains("sleep") || c.contains("bed");
            return s;
        }
        Matcher b = BEDTIME_IS.matcher(d);
        if (b.find()) {
            String when = b.group(1) != null ? b.group(1) : b.group(2);
            int[] clock = bedtimeClock(" at " + when.replaceAll("^(?:at|by|around)\\s+", ""));
            if (clock != null) {
                Cmd s = new Cmd(Kind.BEDTIME_SET);
                s.clock = clock;
                return s;
            }
        }
        // step goal
        if (STEP_GOAL_ASK.matcher(c).find()) return new Cmd(Kind.STEP_GOAL_ASK);
        Matcher want = WANT_STEPS.matcher(d);
        if (STEP_GOAL.matcher(c).find() || want.find()) {
            Cmd g = new Cmd(Kind.STEP_GOAL_SET);
            g.goal = off && !c.contains(" to ") ? 0 : StepGoal.parseGoal(d);
            return g;
        }
        if (STEP_NUDGE.matcher(c).find() && !ONE_OFF_TIME.matcher(d).find()) {
            return new Cmd(off || c.startsWith("no ") ? Kind.STEP_NUDGE_OFF : Kind.STEP_NUDGE_ON);
        }
        if (STEPS_WEEK.matcher(c).find()) return new Cmd(Kind.STEPS_WEEK);
        return null;
    }

    private static Cmd reminder(String c, String d) {
        boolean off = OFF.matcher(c).find();
        // water
        if (WATER_REMIND.matcher(c).find() && !NOT_DRINKING.matcher(c).find()) {
            if (off) return new Cmd(Kind.WATER_REMIND_OFF);
            if (STATUS_Q.matcher(c).find()) return new Cmd(Kind.WATER_STATUS);
            if (oneOff(d)) return null;
            Cmd w = new Cmd(Kind.WATER_REMIND_ON);
            w.intervalMinutes = interval(d);
            return w;
        }
        // eyes
        if (EYES.matcher(c).find()) {
            if (off) return new Cmd(Kind.EYES_OFF);
            if (EYES_START.matcher(c).find()) {
                if (oneOff(d)) return null;
                Cmd e = new Cmd(Kind.EYES_ON);
                e.intervalMinutes = interval(d);
                e.spanMinutes = span(d);
                return e;
            }
            return null;
        }
        // bedtime
        if (BEDTIME_ASK.matcher(c).find()) return new Cmd(Kind.BEDTIME_STATUS);
        boolean bedtimeWord = BEDTIME.matcher(c).find();
        boolean sleepTask = SLEEP_TASK.matcher(c).find();
        if ((bedtimeWord || sleepTask) && !NOT_BEDTIME.matcher(c).find()) {
            if (off && (bedtimeWord || c.contains("remind"))) return new Cmd(Kind.BEDTIME_OFF);
            if (ONE_OFF_DAY.matcher(d).find()) return null; // a one-time reminder: leave it to the reminder built-in
            if (sleepTask || (bedtimeWord && BEDTIME_SET.matcher(c).find())) {
                Cmd b = new Cmd(Kind.BEDTIME_ON);
                b.clock = bedtimeClock(d);
                return b;
            }
        }
        return null;
    }

    /** A single timed reminder (no "every"/"reminders" words): leave it to the reminder built-in. */
    private static boolean oneOff(String d) {
        return !RECURRING.matcher(d).find() && ONE_OFF_TIME.matcher(d).find();
    }

    private static Cmd waterLog(String c) {
        if (NOT_DRINKING.matcher(c).find()) return null;
        Matcher m = WATER_DRANK.matcher(c);
        if (!m.find()) {
            m = WATER_DRANK_I.matcher(c);
            if (!m.find()) {
                m = WATER_LOG.matcher(c);
                if (!m.find()) return null;
            }
        }
        Cmd w = new Cmd(Kind.WATER_LOG);
        String qty = m.group(1);
        String unit = m.group(2);
        w.glasses = glasses(qty, unit);
        w.unit = unitName(unit);
        if (w.glasses < 1 || w.glasses > 20) return null;
        return w;
    }

    /** 250 ml glasses for a spoken amount: a bottle counts as 500 ml, a litre as 4 glasses. */
    static int glasses(String qty, String unit) {
        if ("half a".equals(qty)) {
            String u = unitName(unit);
            if (u.equals("litre")) return 2;
            if (u.equals("bottle")) return 1;
            return 1;
        }
        int n = qty == null ? 1 : NumberWords.smallNumber(NumberWords.toDigits(qty));
        if (n < 0) return -1;
        switch (unitName(unit)) {
            case "ml":
                return n < 50 ? -1 : Math.max(1, Math.round(n / 250f));
            case "litre":
                return n * 4;
            case "bottle":
                return n * 2;
            default:
                return n;
        }
    }

    private static String unitName(String unit) {
        if (unit == null) return "glass";
        if (unit.startsWith("bottle")) return "bottle";
        if (unit.equals("l") || unit.startsWith("litre") || unit.startsWith("liter")) return "litre";
        if (unit.equals("ml") || unit.startsWith("milli")) return "ml";
        return "glass";
    }

    /** Minutes from "every 2 hours" / "every 30 minutes" / "hourly", 0 when not said. */
    static int interval(String d) {
        Matcher m = EVERY.matcher(d);
        if (m.find()) {
            int n = amount(m.group(1));
            String unit = m.group(2);
            if (m.group(1) != null && m.group(1).startsWith("half")) return 30;
            return unit.startsWith("h") ? n * 60 : n;
        }
        if (HOURLY.matcher(d).find()) return 60;
        return 0;
    }

    private static int span(String d) {
        Matcher m = FOR_SPAN.matcher(d);
        if (!m.find()) return 0;
        int n = amount(m.group(1));
        return m.group(2).startsWith("h") ? n * 60 : n;
    }

    private static int amount(String word) {
        if (word == null) return 1;
        if (word.startsWith("half")) return 30;
        int n = NumberWords.smallNumber(NumberWords.toDigits(word));
        if (n < 0) {
            try {
                n = Integer.parseInt(NumberWords.toDigits(word).replace(" ", ""));
            } catch (NumberFormatException e) {
                n = 1;
            }
        }
        return n;
    }

    /**
     * Bedtime {hour, minute}: "11 pm", "10:30 pm", "at 11" (no am/pm: 6-11 means evening, 12 midnight).
     */
    static int[] bedtimeClock(String d) {
        Matcher ampm = AMPM.matcher(d);
        int[] clock = ampm.find() ? parseAmPm(ampm.group()) : null;
        if (clock != null) return clock;
        Matcher m = Pattern.compile("\\b(?:at|by|around|for|to)\\s+(\\d{1,2})(?:[:.](\\d{2})|\\s+(\\d{2})(?!\\s*(?:hours?|minutes?|mins?)))?\\b")
                .matcher(d);
        if (!m.find()) {
            if (d.contains("midnight")) return new int[]{0, 0};
            return null;
        }
        int h = Integer.parseInt(m.group(1));
        String mm = m.group(2) != null ? m.group(2) : m.group(3);
        int min = mm == null ? 0 : Integer.parseInt(mm);
        if (h > 23 || min > 59) return null;
        if (h >= 6 && h <= 11) h += 12;      // "sleep at 10" is 10 PM
        else if (h == 12) h = 0;             // "at 12" is midnight
        return new int[]{h, min};
    }

    private static int[] parseAmPm(String s) {
        Matcher m = Pattern.compile("(\\d{1,2})(?:[:.\\s](\\d{2}))?\\s*([ap])").matcher(s);
        if (!m.find()) return null;
        int h = Integer.parseInt(m.group(1));
        int min = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
        if (h < 1 || h > 12 || min > 59) return null;
        boolean pm = m.group(3).equals("p");
        if (pm && h != 12) h += 12;
        if (!pm && h == 12) h = 0;
        return new int[]{h, min};
    }

    private static Cmd screenTime(String said) {
        Matcher wk = WEEK.matcher(said);
        boolean week = wk.find();
        String c = week ? wk.replaceAll("").replaceAll("\\s+", " ").trim() : said;
        Cmd s = screenTimeDay(c);
        if (s != null) s.week = week && !s.yesterday;
        return s;
    }

    private static Cmd screenTimeDay(String c) {
        Matcher m = SCREEN_TIME_WORDS.matcher(c);
        if (SCREEN_TIME_ANY.matcher(c).find()) {
            if (c.contains("limit") || c.contains("timeout")) return null;
            Cmd s = new Cmd(Kind.SCREEN_TIME);
            if (m.find()) {
                s.app = target(m.group(1));
                s.yesterday = "yesterday".equals(m.group(2));
            } else {
                s.yesterday = c.contains("yesterday");
            }
            return s;
        }
        m = PHONE_USAGE.matcher(c);
        if (m.find()) {
            Cmd s = new Cmd(Kind.SCREEN_TIME);
            s.yesterday = "yesterday".equals(m.group(1));
            return s;
        }
        m = USED.matcher(c);
        if (m.find()) {
            String how = m.group(1);
            String verb = m.group(2);
            String prep = m.group(3) == null ? "" : m.group(3).trim();
            String what = m.group(4);
            String when = m.group(5);
            // "how much did I spend (today / on Amazon)" is about money, not time
            if (how.equals("much") && verb.startsWith("sp")) return null;
            if (what.equals("today") || what.equals("yesterday")) {
                Cmd s = new Cmd(Kind.SCREEN_TIME);
                s.yesterday = what.equals("yesterday");
                return s;
            }
            // "how long did I spend in the gym" is not screen time
            if (prep.equals("in") || prep.equals("with")) return null;
            boolean spend = verb.startsWith("sp");
            // "how much did I spend on Amazon" is about money, not time
            if (how.equals("much") && spend) return null;
            // "how long have I been in Chennai" is not about an app
            if ((verb.equals("on") || verb.equals("in")) && when == null && WHOLE_PHONE.matcher(what).matches() == false) {
                return null;
            }
            if (verb.equals("in") && when == null) return null;
            if (TextUtilsLite.words(what) > 4) return null;
            Cmd s = new Cmd(Kind.SCREEN_TIME);
            s.app = target(what);
            s.yesterday = "yesterday".equals(when);
            return s;
        }
        m = TIME_ON.matcher(c);
        if (m.find() && TextUtilsLite.words(m.group(1)) <= 4) {
            Cmd s = new Cmd(Kind.SCREEN_TIME);
            s.app = target(m.group(1));
            s.yesterday = "yesterday".equals(m.group(2));
            return s;
        }
        return null;
    }

    /** App name from the spoken target, or null for the phone as a whole. */
    static String target(String what) {
        if (what == null) return null;
        String t = what.trim();
        if (t.isEmpty() || WHOLE_PHONE.matcher(t).matches()) return null;
        t = t.replaceAll("^(?:the|my)\\s+", "").replaceAll("\\s+(?:app|application)$", "").trim();
        if (t.isEmpty() || WHOLE_PHONE.matcher(t).matches() || t.equals("it") || t.equals("phone today")) return null;
        return t;
    }

    /** Tiny word helpers kept here so the class stays free of Android imports. */
    static final class TextUtilsLite {
        private TextUtilsLite() {}

        static int words(String s) {
            String t = s == null ? "" : s.trim();
            return t.isEmpty() ? 0 : t.split("\\s+").length;
        }
    }
}
