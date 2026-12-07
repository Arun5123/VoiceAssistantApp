package com.example.voiceassistant.features.tamil;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses the Tamil-culture commands. Input is the router's English, lower-case, punctuation-stripped
 * command; Tamil keywords are matched too in case translation left them untouched.
 */
public final class TamilCommands {
    private TamilCommands() {}

    public enum Type { SUN, PERIOD, TAMIL_DATE, KURAL, PROVERB, HOLIDAY }

    public enum Sun { SUNRISE, SUNSET, BOTH }

    /** ALL_BAD = Rahu, Yamagandam and Kuligai together ("inauspicious times"). */
    public enum Period { RAHU, YAMA, KULIGAI, ABHIJIT, ALL_BAD }

    public enum KuralMode { NUMBER, DAILY, TOPIC, RANDOM, NEXT }

    public enum HolidayMode { ON_DAY, NEXT, NAMED, MONTH, COUNT }

    public static final class Command {
        public Type type;
        /** Days from today (0 today, 1 tomorrow, -1 yesterday). */
        public int dayOffset;
        /** A place the user named ("sunset in madurai"), or null for the current place. */
        public String place;
        /** "is it rahu kalam now". */
        public boolean now;
        public Sun sun;
        public Period period;
        public KuralMode kuralMode;
        public int kuralNumber;
        public String topic;
        public HolidayMode holidayMode;
        public String holidayName;
        public int month;
        public int year;
        /** The question asks only for the month ("which tamil month is this"). */
        public boolean monthOnly;
    }

    private static final Pattern EXCLUDE = Pattern.compile("\\b(?:remind|reminder|reminders|alarm|alarms|timer|wake me|"
            + "message|send|sms|whatsapp|text him|text her|note down|take a note|write down|email|call)\\b");

    // "Raghu" is a common first name ("who is raghu dixit"), so the spelled-apart forms need a period word.
    private static final Pattern RAHU = Pattern.compile("\\b(?:rahukalam|rahukaalam|raghukalam|raghukaalam|rahukal|"
            + "rahukaal|ragukalam|ragukaalam)\\b|\\b(?:rahu|raghu|raahu|ragu|raagu)(?:'s)? (?:kalam|kaalam|kaal|kal|"
            + "kalan|period|periods|time|timing|timings|hour|hours|neram)\\b|ராகு");
    private static final Pattern RAHU_LOOSE = Pattern.compile("\\b(?:rahu|raahu)\\b");
    private static final Pattern TIME_CUE = Pattern.compile("\\b(?:when|today|tomorrow|now|what time|timing|timings)\\b");
    /** Leading verbs that mean "open/play something", which belong to the open-app and search built-ins. */
    private static final Pattern OTHER_ACTION = Pattern.compile("^(?:open|launch|start|run|install|download|play|search|"
            + "google|look up|show me videos)\\b|\\b(?:youtube|video|videos|song|songs|app|application|my calendar|"
            + "to calendar|to the calendar|google calendar|add|schedule|event)\\b");
    private static final Pattern YAMA = Pattern.compile("\\b(?:yamagandam|yama gandam|yamakandam|yama kandam|emagandam|"
            + "ema gandam|emakandam|ema kandam|yamaganda|yamagandham|yama gandham|yamghant|yamaghanta|yamagandam's)\\b"
            + "|எமகண்டம்|எம கண்டம்|யமகண்டம்");
    private static final Pattern KULIGAI = Pattern.compile("\\b(?:kuligai|kuligai kalam|gulikai|gulika|gulik|gulikan|kulikai|"
            + "kuligan|guligai|gulika kaal|gulika kalam)\\b|குளிகை");
    private static final Pattern ABHIJIT = Pattern.compile("\\b(?:abhijit|abhijith|abijit|abhijeet|abhijit muhurat|"
            + "auspicious time|auspicious times|auspicious hour|auspicious moment|nalla neram|good time today|"
            + "good time tomorrow|good time now|good time to start|muhurtham|muhurtam|muhurat|muhurta|"
            + "good muhurtham)\\b|நல்ல நேரம்|அபிஜித்");
    /** Wedding/house-warming muhurtham dates are a search question, not today's Abhijit window. */
    private static final Pattern ABHIJIT_EXCLUDE = Pattern.compile("\\b(?:wedding|marriage|griha|housewarming|"
            + "house warming|engagement|dates|month|year)\\b");
    private static final Pattern BAD = Pattern.compile("\\b(?:inauspicious|bad time|bad times|bad hours|bad period|"
            + "evil time|unlucky time|ashubh)\\b|கெட்ட நேரம்");
    private static final Pattern NOW = Pattern.compile("\\b(?:now|right now|currently|at the moment|going on|running)\\b|இப்போது|இப்ப");

    private static final Pattern SUNRISE = Pattern.compile("\\b(?:sunrise|sun rise|sunrises|sun rises|sun rising|"
            + "sun come up|sun comes up|sun coming up)\\b|சூரிய உதயம்");
    private static final Pattern SUNSET = Pattern.compile("\\b(?:sunset|sun set|sunsets|sun sets|sun setting|sun go down|"
            + "sun goes down|sun going down)\\b|சூரிய அஸ்தமனம்|சூரியன் மறை");
    // "dawn"/"dusk" are also names and titles ("who is dawn french"), so they only count with a time question.
    private static final Pattern DAWN = Pattern.compile("\\b(?:what time is|when is|when does|time of) (?:the )?dawn\\b");
    private static final Pattern DUSK = Pattern.compile("\\b(?:what time is|when is|when does|time of) (?:the )?dusk\\b");
    private static final Pattern SUN_QUESTION = Pattern.compile("\\b(?:what|when|time|tell|is|today|tomorrow|at|today's)\\b");

    private static final Pattern TAMIL_DATE = Pattern.compile("\\b(?:tamil date|tamil month|tamil calendar date|"
            + "tamil calendar|tamil day|tamil year|tamil masam|tamil maasam|date in tamil calendar|"
            + "date according to tamil calendar|month in tamil calendar|tamil month name|thamizh date|thamil date|"
            + "tamil thethi|tamil thedi)\\b|தமிழ் தேதி|தமிழ் மாதம்|தமிழ் ஆண்டு|தமிழ்த் தேதி");
    private static final Pattern MONTH_ONLY = Pattern.compile("\\b(?:which tamil month|what tamil month|tamil month is|"
            + "tamil month now|tamil month name|current tamil month|this tamil month)\\b");

    private static final Pattern KURAL = Pattern.compile("\\b(?:thirukkural|thirukural|tirukkural|tirukural|thirukkurals|"
            + "kural|kurals|kurral|thirukkural's|kural's|valluvar couplet|thiruvalluvar couplet|thiruvalluvar's couplet)\\b"
            + "|திருக்குறள்|குறள்");
    private static final Pattern KURAL_DAILY = Pattern.compile("\\b(?:of the day|today's|todays|daily|for today|today)\\b");
    private static final Pattern KURAL_NEXT = Pattern.compile("\\b(?:next|following)\\b");
    private static final Pattern KURAL_TOPIC = Pattern.compile("\\b(?:about|on|related to|regarding|for|on the topic of|"
            + "on the subject of|that talks about|which talks about|talking about)\\s+(.+)$");

    private static final Pattern PROVERB = Pattern.compile("\\b(?:proverb|proverbs|pazhamozhi|palamozhi|pazhamoli|"
            + "palamoli|old saying|tamil saying|tamil sayings|ancient saying|wise saying)\\b|பழமொழி");
    private static final Pattern PROVERB_ASK = Pattern.compile("\\b(?:tell|say|give|another|one more|a|any|some|"
            + "tamil|share|me|know|read)\\b|சொல்");

    private static final Pattern HOLIDAY = Pattern.compile("\\b(?:holiday|holidays|public holiday|govt holiday|"
            + "leave day)\\b|விடுமுறை");
    private static final Pattern PROVERB_DEFINE = Pattern.compile("^(?:what is|whats|what's|what are|define|explain)"
            + "(?: a| an| the)?(?: tamil)? (?:proverb|proverbs|pazhamozhi|palamozhi|pazhamoli|palamoli)$");

    private static final Pattern HOLIDAY_EXCLUDE = Pattern.compile("\\b(?:plan|planning|book|booking|trip|package|"
            + "packages|resort|wish|wishes|greeting|greetings|homework|summer holidays|enjoy|happy holidays|destination|"
            + "destinations|hotel|travel|inn|homes|mode|leave letter|apply|application)\\b");
    private static final Pattern NEXT = Pattern.compile("\\b(?:next|upcoming|coming|nearest|following)\\b");
    private static final Pattern COUNT = Pattern.compile("\\bhow many\\b");
    private static final Pattern LIST = Pattern.compile("\\b(?:list|holidays (?:in|this|next|for)|this month|next month)\\b");

    private static final String[] MONTHS = {"january", "february", "march", "april", "may", "june", "july", "august",
            "september", "october", "november", "december"};

    /** Returns the parsed command, or null when the text isn't one of ours. */
    public static Command parse(String text) {
        if (text == null) return null;
        String t = text.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        if (t.isEmpty() || EXCLUDE.matcher(t).find() || OTHER_ACTION.matcher(t).find()) return null;

        if (find(HOLIDAY, t)) return holiday(t);
        if (find(PROVERB, t)) {
            if (!find(PROVERB_ASK, t) || t.contains("meaning of") || t.contains("what does")
                    || find(PROVERB_DEFINE, t)) {
                return null;
            }
            Command c = new Command();
            c.type = Type.PROVERB;
            return c;
        }
        if (find(KURAL, t)) return kural(t);
        if (find(TAMIL_DATE, t)) {
            Command c = new Command();
            c.type = Type.TAMIL_DATE;
            c.dayOffset = dayOffset(t, LocalDate.now());
            c.monthOnly = find(MONTH_ONLY, t);
            return c;
        }
        Period period = null;
        if (find(RAHU, t) || (find(RAHU_LOOSE, t) && find(TIME_CUE, t))) period = Period.RAHU;
        else if (find(YAMA, t)) period = Period.YAMA;
        else if (find(KULIGAI, t)) period = Period.KULIGAI;
        else if (find(BAD, t)) period = Period.ALL_BAD;
        else if (find(ABHIJIT, t) && !find(ABHIJIT_EXCLUDE, t)) period = Period.ABHIJIT;
        if (period != null) {
            Command c = new Command();
            c.type = Type.PERIOD;
            c.period = period;
            c.dayOffset = dayOffset(t, LocalDate.now());
            c.now = c.dayOffset == 0 && find(NOW, t);
            c.place = place(t);
            return c;
        }
        boolean rise = find(SUNRISE, t) || find(DAWN, t), set = find(SUNSET, t) || find(DUSK, t);
        if (rise || set) {
            // "dawn" and "dusk" alone are too common in other sentences; keep them to questions.
            if (!find(SUN_QUESTION, t) && TamilCommandsWords.count(t) > 3) return null;
            Command c = new Command();
            c.type = Type.SUN;
            c.sun = rise && set ? Sun.BOTH : rise ? Sun.SUNRISE : Sun.SUNSET;
            c.dayOffset = dayOffset(t, LocalDate.now());
            c.place = place(t);
            return c;
        }
        return null;
    }

    private static Command kural(String t) {
        Command c = new Command();
        c.type = Type.KURAL;
        // "what is a kural" and "who wrote thirukkural" are web questions.
        if (t.matches("^(?:who|what is a|what is the|what are|how many|when was|why|where).*")
                && !t.matches(".*\\b(?:of the day|number|about)\\b.*") && extractNumber(t) <= 0) {
            return null;
        }
        int n = extractNumber(t);
        if (n > 0) {
            if (n > Kurals.COUNT) {
                c.kuralMode = KuralMode.NUMBER;
                c.kuralNumber = n;
                return c;
            }
            c.kuralMode = KuralMode.NUMBER;
            c.kuralNumber = n;
            return c;
        }
        Matcher m = KURAL_TOPIC.matcher(t);
        if (m.find()) {
            String topic = m.group(1).replaceAll("\\b(?:in tamil|in english|please|sir|today)\\b", " ")
                    .replaceAll("^(?:the|a|an)\\s+", "").replaceAll("\\s+", " ").trim();
            if (!topic.isEmpty()) {
                c.kuralMode = KuralMode.TOPIC;
                c.topic = topic;
                return c;
            }
        }
        if (find(KURAL_DAILY, t)) c.kuralMode = KuralMode.DAILY;
        else if (find(KURAL_NEXT, t)) c.kuralMode = KuralMode.NEXT;
        else c.kuralMode = KuralMode.RANDOM;
        return c;
    }

    private static Command holiday(String t) {
        if (find(HOLIDAY_EXCLUDE, t)) return null;
        Command c = new Command();
        c.type = Type.HOLIDAY;
        LocalDate today = LocalDate.now();
        String name = TamilHolidays.named(t, today) != null ? t : null;
        int month = monthIn(t);
        if (COUNT.matcher(t).find()) {
            c.holidayMode = HolidayMode.COUNT;
            c.year = yearIn(t, today.getYear());
        } else if (name != null) {
            c.holidayMode = HolidayMode.NAMED;
            c.holidayName = t;
        } else if (month > 0 || LIST.matcher(t).find()) {
            c.holidayMode = HolidayMode.MONTH;
            int m = month > 0 ? month : today.getMonthValue();
            int y = yearIn(t, today.getYear());
            if (month == 0 && t.contains("next month")) {
                LocalDate n = today.plusMonths(1);
                m = n.getMonthValue();
                y = n.getYear();
            } else if (month > 0 && !hasYear(t) && month < today.getMonthValue()) {
                y = today.getYear() + 1; // "holidays in january" asked in October means next January
            }
            c.month = m;
            c.year = y;
        } else if (NEXT.matcher(t).find()) {
            c.holidayMode = HolidayMode.NEXT;
        } else {
            c.holidayMode = HolidayMode.ON_DAY;
            c.dayOffset = dayOffset(t, today);
        }
        return c;
    }

    /** 0 today, 1 tomorrow, 2 day after tomorrow, -1 yesterday, or days until a named weekday. */
    static int dayOffset(String t, LocalDate today) {
        if (t.contains("day after tomorrow")) return 2;
        if (find(Pattern.compile("\\btomorrow\\b|\\btomorrow's\\b|நாளை"), t)) return 1;
        if (find(Pattern.compile("\\byesterday\\b|நேற்று"), t)) return -1;
        Matcher m = Pattern.compile("\\b(?:on |this |next |coming )?(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b").matcher(t);
        if (m.find()) {
            DayOfWeek d = DayOfWeek.valueOf(m.group(1).toUpperCase(Locale.ROOT));
            int diff = Math.floorMod(d.getValue() - today.getDayOfWeek().getValue(), 7);
            if (diff == 0 && m.group(0).startsWith("next")) diff = 7;
            return diff;
        }
        return 0;
    }

    /** The place after " in " / " at " / " for ", if it isn't a time word or a language. */
    static String place(String t) {
        Matcher m = Pattern.compile("\\b(?:in|at|for)\\s+([a-z][a-z .'-]*)$").matcher(t);
        if (!m.find()) return null;
        String p = m.group(1)
                .replaceAll("\\b(?:today|tomorrow|tonight|now|right now|day after tomorrow|please|sir|this week|"
                        + "on (?:monday|tuesday|wednesday|thursday|friday|saturday|sunday))\\b", " ")
                .replaceAll("\\s+", " ").trim();
        if (p.isEmpty() || p.matches("(?:tamil|english|the morning|the evening|morning|evening|the moment|"
                + "my place|my city|my location|here|home|my area|this place|the week|week|this week|the month|"
                + "this month|the day|the year|"
                + "monday|tuesday|wednesday|thursday|friday|saturday|sunday|\\d.*)")) {
            return null;
        }
        return p;
    }

    /** A kural number spoken as digits ("kural 391") or simple words ("kural one hundred"). */
    static int extractNumber(String t) {
        Matcher m = Pattern.compile("\\b(\\d{1,4})(?:st|nd|rd|th)?\\b").matcher(t);
        if (m.find()) return Integer.parseInt(m.group(1));
        return TamilCommandsWords.wordsToNumber(t);
    }

    private static int monthIn(String t) {
        for (int i = 0; i < MONTHS.length; i++) {
            if (Pattern.compile("\\b" + MONTHS[i] + "\\b").matcher(t).find()) {
                // "may" is also a verb: "may day" is a holiday name, "may i know" isn't a month.
                if (i == 4 && !t.matches(".*\\b(?:in|of|for|during) may\\b.*")) continue;
                return i + 1;
            }
        }
        return 0;
    }

    private static boolean hasYear(String t) {
        return Pattern.compile("\\b20\\d\\d\\b").matcher(t).find() || t.contains("next year") || t.contains("this year");
    }

    private static int yearIn(String t, int current) {
        Matcher m = Pattern.compile("\\b(20\\d\\d)\\b").matcher(t);
        if (m.find()) return Integer.parseInt(m.group(1));
        if (t.contains("next year")) return current + 1;
        return current;
    }

    private static boolean find(Pattern p, String t) {
        return p.matcher(t).find();
    }
}
