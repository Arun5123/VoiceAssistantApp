package com.example.voiceassistant.features.timetools;

import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure date arithmetic for voice questions: weekday of a date, date N days from now, days between
 * two dates, countdowns/days since (including festivals) and age. {@link #parse} returns null for
 * anything else, so the feature only claims commands it can answer.
 */
public final class DateMath {
    private DateMath() {}

    public enum Kind { WEEKDAY, WHEN, OFFSET, BETWEEN, UNTIL, SINCE, AGE }

    public enum Unit { DAYS, WEEKS, MONTHS, YEARS }

    public static final class Query {
        public final Kind kind;
        public final List<DateText.Found> dates;
        public final Unit unit;
        /** OFFSET: signed amount in {@link #unit}. */
        public final int amount;
        /** AGE: birth year (and birth date when known), target year / date. */
        public final int birthYear;
        public final LocalDate birthDate;
        public final int targetYear;
        public final LocalDate targetDate;
        /** AGE: asked about the user ("how old am I") rather than someone else. */
        public boolean self = true;

        Query(Kind kind, List<DateText.Found> dates, Unit unit, int amount, int birthYear, LocalDate birthDate,
              int targetYear, LocalDate targetDate) {
            this.kind = kind;
            this.dates = dates;
            this.unit = unit;
            this.amount = amount;
            this.birthYear = birthYear;
            this.birthDate = birthDate;
            this.targetYear = targetYear;
            this.targetDate = targetDate;
        }

        static Query of(Kind kind, List<DateText.Found> dates, Unit unit) {
            return new Query(kind, dates, unit, 0, 0, null, 0, null);
        }

        /** The occasion this query depends on, if any (for the online fallback). */
        public Occasions.Occasion occasion() {
            for (DateText.Found f : dates) if (f.kind == DateText.Kind.OCCASION) return f.occasion;
            return null;
        }
    }

    // Commands owned by other features even though they mention dates.
    private static final Pattern EXCLUDE = Pattern.compile("\\b(?:remind|reminder|alarm|wake me|timer|schedule|"
            + "meeting|appointment|calendar|event|events|note|weather|rain|forecast|temperature|news|message|send|"
            + "call|holiday|holiday list|holidays|wish|wishes|greeting|greetings|song|songs|movie|movies|story|recipe|"
            + "history|why|celebrate|celebrated|special|significance|stopwatch|focus|remember|write|save|add|msg|sms|"
            + "whatsapp|telegram|email|mail|text|search|google)\\b");
    private static final Pattern AGE = Pattern.compile("\\b(?:how old|my age|what age|age will|age be|age in|"
            + "age on)\\b");
    private static final Pattern BORN = Pattern.compile("\\bborn\\b");
    private static final Pattern BORN_YEAR = Pattern.compile("\\bborn (?:in |on |during )?(?:the year )?(\\d{4})\\b");
    private static final Pattern IN_YEAR = Pattern.compile("\\b(?:in|by|during|on|at the end of) (\\d{4})\\b");
    private static final Pattern OFFSET = Pattern.compile("\\b(\\d{1,5}) (day|week|month|year)s? "
            + "(from today|from now|from|after today|after|later|hence|ago|before today|before|back|since)\\b");
    private static final Pattern OFFSET_IN = Pattern.compile("\\b(?:in|after) (\\d{1,5}) (day|week|month|year)s?\\b");
    private static final Pattern DATE_WORD = Pattern.compile("\\b(?:date|day)\\b|^(?:what is|what's|whats|when is|"
            + "when will|when was|tell me)\\b");
    private static final Pattern DATE_WORD_STRICT = Pattern.compile("\\b(?:date|day)\\b");
    private static final Pattern COUNT = Pattern.compile("\\b(?:how many|how much|how long|number of|count down|"
            + "countdown|days? (?:left|remaining|more|to go|away)|weeks? (?:left|remaining|more|to go|away)|"
            + "months? (?:left|remaining|more|to go|away))\\b");
    private static final Pattern PAST = Pattern.compile("\\b(?:since|ago|passed|elapsed|been|gone by|went by)\\b");
    private static final Pattern WEEKDAY_Q = Pattern.compile("\\b(?:what day|which day|day of the week|what weekday|"
            + "which weekday|falls? on|fall on|what date|which date|when is|when's|whens|when was|when will|"
            + "date of|is on|day is|day was|day will)\\b");
    private static final Pattern BETWEEN = Pattern.compile("\\bbetween\\b|\\bfrom\\b.*\\b(?:to|till|until|and)\\b");

    public static Query parse(String command, LocalDate today) {
        if (command == null) return null;
        String c = NumberWords.toDigits(command.toLowerCase(Locale.ROOT).trim());
        if (c.isEmpty() || EXCLUDE.matcher(c).find()) return null;
        List<DateText.Found> dates = DateText.findAll(c, today);

        if (AGE.matcher(c).find() && BORN.matcher(c).find()) return parseAge(c, dates, today);

        Unit unit = askedUnit(c);
        if (dates.size() >= 2 && BETWEEN.matcher(c).find() && COUNT.matcher(c).find()) {
            return Query.of(Kind.BETWEEN, dates.subList(0, 2), unit);
        }

        Matcher off = OFFSET.matcher(c);
        Matcher offIn = OFFSET_IN.matcher(c);
        boolean hasOff = off.find();
        boolean hasOffIn = !hasOff && offIn.find();
        Matcher m = hasOff ? off : offIn;
        if ((hasOff || hasOffIn) && !COUNT.matcher(c).find()
                && (DATE_WORD_STRICT.matcher(c).find() || (DATE_WORD.matcher(c).find() && endsAt(c, m, today)))) {
            int n = Integer.parseInt(m.group(1));
            Unit u = unitOf(m.group(2));
            String dir = hasOff ? m.group(3) : "after";
            boolean back = dir.equals("ago") || dir.startsWith("before") || dir.equals("back");
            // A base date other than today: "90 days after 1 january 2027".
            List<DateText.Found> base = new ArrayList<>();
            for (DateText.Found f : dates) {
                if (f.start >= m.end() - 1 && !f.isToday) {
                    base.add(f);
                    break;
                }
            }
            if (dir.equals("since")) return null;
            return new Query(Kind.OFFSET, base, u, back ? -n : n, 0, null, 0, null);
        }

        if (dates.isEmpty()) return null;
        DateText.Found d = dates.get(0);
        if (d.isToday && dates.size() == 1) return null;

        if (COUNT.matcher(c).find()) {
            boolean past = PAST.matcher(c).find();
            if (!past && d.kind == DateText.Kind.EXPLICIT && d.year > 0
                    && LocalDate.of(d.year, d.month, d.day).isBefore(today)) {
                past = true;
            }
            return Query.of(past ? Kind.SINCE : Kind.UNTIL, dates.subList(0, 1), unit);
        }
        if (WEEKDAY_Q.matcher(c).find()) {
            return Query.of(d.kind == DateText.Kind.OCCASION ? Kind.WHEN : Kind.WEEKDAY, dates.subList(0, 1), unit);
        }
        return null;
    }

    /** The offset phrase ends the sentence (allowing a base date after it): "what is 45 days from today". */
    private static boolean endsAt(String c, Matcher m, LocalDate today) {
        String rest = c.substring(m.end()).trim();
        return rest.isEmpty() || rest.matches("(?:today|now|that|then|sir|please|jarvis)(?: .*)?")
                || DateText.findAll(rest, today).size() == 1;
    }

    private static Query parseAge(String c, List<DateText.Found> dates, LocalDate today) {
        Matcher by = BORN_YEAR.matcher(c);
        LocalDate birthDate = null;
        int birthYear = 0;
        int bornAt = c.indexOf("born");
        DateText.Found birthMention = null;
        for (DateText.Found f : dates) {
            if (f.kind == DateText.Kind.EXPLICIT && f.year > 0 && f.start > bornAt && birthMention == null) {
                birthMention = f;
            }
        }
        if (birthMention != null) {
            birthDate = LocalDate.of(birthMention.year, birthMention.month, birthMention.day);
            birthYear = birthDate.getYear();
        } else if (by.find()) {
            birthYear = Integer.parseInt(by.group(1));
        } else {
            return null;
        }
        int targetYear = 0;
        LocalDate targetDate = null;
        for (DateText.Found f : dates) {
            if (f == birthMention || f.kind == DateText.Kind.OCCASION) continue;
            if (f.hasYear()) {
                targetDate = DateText.resolve(f, today, true);
                break;
            }
        }
        if (targetDate == null) {
            Matcher in = IN_YEAR.matcher(c);
            while (in.find()) {
                int y = Integer.parseInt(in.group(1));
                if (y != birthYear || in.start() < bornAt - 1) {
                    if (in.start() > bornAt && bornAt >= 0 && y == birthYear) continue;
                    targetYear = y;
                    break;
                }
            }
        }
        if (targetDate == null && targetYear == 0) targetDate = today;
        if (birthYear < 1850 || birthYear > today.getYear() + 1) return null;
        Query q = new Query(Kind.AGE, new ArrayList<>(), Unit.YEARS, 0, birthYear, birthDate, targetYear, targetDate);
        q.self = c.matches(".*\\b(?:am i|will i|i was|i am|i'm|im|my age|i be|was i|i turn)\\b.*");
        return q;
    }

    private static Unit askedUnit(String c) {
        if (c.matches(".*\\bhow many weeks\\b.*|.*\\bweeks? (?:left|remaining|to go|until|till|between)\\b.*")) {
            return Unit.WEEKS;
        }
        if (c.matches(".*\\bhow many months\\b.*|.*\\bmonths? (?:left|remaining|to go|until|till|between)\\b.*")) {
            return Unit.MONTHS;
        }
        if (c.matches(".*\\bhow many years\\b.*")) return Unit.YEARS;
        return Unit.DAYS;
    }

    private static Unit unitOf(String w) {
        switch (w) {
            case "week": return Unit.WEEKS;
            case "month": return Unit.MONTHS;
            case "year": return Unit.YEARS;
            default: return Unit.DAYS;
        }
    }

    // ------------------------------------------------------------------ answers

    /**
     * Answers a parsed query. Returns null only when an occasion's date for the needed year is
     * unknown and an online lookup might help ({@link #unknownOccasion} words the apology).
     */
    public static Phrase answer(Query q, LocalDate today) {
        switch (q.kind) {
            case AGE: return age(q, today);
            case OFFSET: return offset(q, today);
            case BETWEEN: {
                LocalDate a = DateText.resolve(q.dates.get(0), today, true);
                DateText.Found fb = q.dates.get(1);
                LocalDate b = DateText.resolve(fb, today, true);
                if (a == null || b == null) return null;
                // "between 1 january and 26 january": both in the same year unless a year was said.
                if (!fb.hasYear() && fb.kind == DateText.Kind.EXPLICIT && q.dates.get(0).hasYear()) {
                    b = LocalDate.of(a.getYear(), fb.month, fb.day);
                    if (b.isBefore(a)) b = b.plusYears(1);
                }
                if (!q.dates.get(0).hasYear() && !fb.hasYear() && fb.kind == DateText.Kind.EXPLICIT
                        && q.dates.get(0).kind == DateText.Kind.EXPLICIT) {
                    a = LocalDate.of(today.getYear(), q.dates.get(0).month, q.dates.get(0).day);
                    b = LocalDate.of(today.getYear(), fb.month, fb.day);
                    if (b.isBefore(a)) b = b.plusYears(1);
                }
                if (b.isBefore(a)) {
                    LocalDate t = a;
                    a = b;
                    b = t;
                }
                long days = ChronoUnit.DAYS.between(a, b);
                String span = amount(a, b, days, q.unit);
                String spanTa = amountTa(a, b, days, q.unit);
                String en = "There " + (days == 1 && q.unit == Unit.DAYS ? "is " : "are ") + span + " between "
                        + short_(a) + " and " + short_(b) + ""
                        + (q.unit == Unit.DAYS && days > 0 ? ", or " + (days + 1) + " if you count both days." : ".");
                String ta = shortTa(a) + " முதல் " + shortTa(b) + " வரை " + spanTa + ","
                        + (q.unit == Unit.DAYS && days > 0 ? ". இரண்டு நாட்களையும் சேர்த்தால் " + (days + 1)
                        + " நாட்கள்." : ".");
                return new Phrase(ta, en);
            }
            case UNTIL:
            case SINCE: {
                DateText.Found f = q.dates.get(0);
                boolean future = q.kind == Kind.UNTIL;
                if (q.kind == Kind.SINCE && q.unit == Unit.YEARS && f.kind == DateText.Kind.OCCASION
                        && f.occasion.origin != null) {
                    // "how many years since independence" means since 1947, not since last 15 August.
                    LocalDate o = f.occasion.origin;
                    String span = amount(o, today, ChronoUnit.DAYS.between(o, today), Unit.YEARS);
                    return new Phrase(f.occasion.tamil + " " + shortTa(o) + " அன்று; அதிலிருந்து "
                            + amountTa(o, today, 0, Unit.YEARS) + " ஆகிறது.",
                            "It's been " + span + " since the first " + f.occasion.english + " on " + short_(o)
                                    + ".");
                }
                LocalDate d = DateText.resolve(f, today, future);
                if (d == null) return null;
                long days = ChronoUnit.DAYS.between(today, d);
                String name = nameEn(f, d);
                String nameTa = nameTa(f, d);
                if (days == 0) {
                    return new Phrase(nameTa + " இன்றுதான்!" + greetingTa(f),
                            "It's today! " + capital(name) + " is today." + greetingEn(f));
                }
                if (days > 0) {
                    String span = amount(today, d, days, q.unit);
                    String en = days == 1 ? capital(name) + " is tomorrow, " + SpokenDates.dateEn(d) + "."
                            : "There " + (span.startsWith("1 ") ? "is " : "are ") + span + " to go until " + name
                            + ". It falls on " + SpokenDates.dateEn(d) + ".";
                    String ta = days == 1 ? nameTa + " நாளை (" + SpokenDates.dateTa(d) + ")."
                            : nameTa + " வர இன்னும் " + amountTa(today, d, days, q.unit) + " உள்ளன. அது "
                            + SpokenDates.dateTa(d) + " அன்று.";
                    return tentative(new Phrase(ta, en), f, d);
                }
                long ago = -days;
                String span = amount(d, today, ago, q.unit);
                String en = ago == 1 ? capital(name) + " was yesterday."
                        : "It's been " + span + " since " + name + ". That was " + SpokenDates.dateEn(d) + ".";
                String ta = ago == 1 ? nameTa + " நேற்று."
                        : nameTa + " முடிந்து " + amountTa(d, today, ago, q.unit) + " ஆகிறது. அது "
                        + SpokenDates.dateTa(d) + ".";
                return new Phrase(ta, en);
            }
            case WHEN: {
                DateText.Found f = q.dates.get(0);
                LocalDate d = DateText.resolve(f, today, true);
                if (d == null) return null;
                long days = ChronoUnit.DAYS.between(today, d);
                String rel = days == 0 ? "today" : days == 1 ? "tomorrow" : days > 0 ? SpokenDates.plural(days, "day")
                        + " from now" : SpokenDates.plural(-days, "day") + " ago";
                String relTa = days == 0 ? "இன்று" : days == 1 ? "நாளை" : days > 0 ? "இன்னும் " + days + " நாட்களில்"
                        : -days + " நாட்களுக்கு முன்";
                String verb = days < 0 ? " was on " : " is on ";
                return tentative(new Phrase(nameTa(f, d) + " " + SpokenDates.dateTa(d) + " அன்று, " + relTa + ".",
                        capital(nameEn(f, d)) + verb + SpokenDates.dateEn(d) + ", " + rel + "."), f, d);
            }
            case WEEKDAY:
            default: {
                DateText.Found f = q.dates.get(0);
                LocalDate d = DateText.resolve(f, today, true);
                if (d == null) return null;
                if (f.kind == DateText.Kind.RELATIVE) {
                    String word = relativeWord(d, today);
                    if (Math.abs(ChronoUnit.DAYS.between(today, d)) > 2) {
                        // "next friday" -> "Next Friday is 6 November 2026."
                        return new Phrase(shortTa(d) + ", " + SpokenDates.dayTa(d.getDayOfWeek()) + ".",
                                WorldClock.titleCase(f.text) + (d.isBefore(today) ? " was " : " is ") + short_(d)
                                        + ".");
                    }
                    String en = capital(word) + (d.isBefore(today) ? " was " : " is ") + SpokenDates.dateEn(d)
                            + ".";
                    return new Phrase(relativeTa(d, today) + " " + SpokenDates.dateTa(d) + ".", en);
                }
                String verb = d.isBefore(today) ? " was a " : " is a ";
                return new Phrase(shortTa(d) + " " + SpokenDates.dayTa(d.getDayOfWeek()) + ".",
                        short_(d) + verb + SpokenDates.dayEn(d.getDayOfWeek()) + ".");
            }
        }
    }

    /** The apology when a festival's date for that year isn't known (also after the online lookup). */
    public static Phrase unknownOccasion(Occasions.Occasion o, int year) {
        return new Phrase("மன்னிக்கவும், " + year + " " + o.tamil + " தேதி எனக்கு உறுதியாகத் தெரியவில்லை.",
                "Sorry, I don't have a confirmed date for " + o.english + " in " + year + " yet.");
    }

    private static Phrase age(Query q, LocalDate today) {
        Phrase p = ageForSelf(q, today);
        if (q.self) return p;
        // "how old is my son if he was born in 2015": same maths, third person.
        String en = p.english.replace("You're", "They're").replace("you're", "they're").replace("You'll", "They'll")
                .replace("you'll", "they'll").replace("You turned", "They turned").replace("You turn", "They turn")
                .replace("your birthday", "the birthday").replace("before you were born", "before they were born");
        String ta = p.tamil.replace("உங்களுக்கு", "அவருக்கு").replace("உங்கள்", "அவரது")
                .replace("நீங்கள்", "அவர்");
        return new Phrase(ta, en);
    }

    private static Phrase ageForSelf(Query q, LocalDate today) {
        if (q.birthDate != null && q.targetDate != null) {
            if (q.targetDate.isBefore(q.birthDate)) return beforeBirth();
            Period p = Period.between(q.birthDate, q.targetDate);
            boolean now = q.targetDate.equals(today);
            String exact = SpokenDates.plural(p.getYears(), "year") + ", " + SpokenDates.plural(p.getMonths(), "month")
                    + " and " + SpokenDates.plural(p.getDays(), "day");
            String en = now ? "You're " + p.getYears() + " years old: " + exact + "."
                    : "On " + short_(q.targetDate) + " you'll be " + p.getYears() + " years old: " + exact + ".";
            String ta = (now ? "உங்களுக்கு இப்போது " : short_(q.targetDate) + " அன்று உங்களுக்கு ") + p.getYears()
                    + " வயது (" + p.getYears() + " ஆண்டு " + p.getMonths() + " மாதம் " + p.getDays() + " நாள்).";
            return new Phrase(ta, en);
        }
        int target = q.targetYear > 0 ? q.targetYear : q.targetDate.getYear();
        int years = target - q.birthYear;
        if (years < 0) return beforeBirth();
        if (q.birthDate != null) {
            // Birth date known, target is a year: the age reached on that year's birthday.
            String en = "You'll turn " + years + " on your birthday in " + target + ".";
            if (target < today.getYear()) en = "You turned " + years + " on your birthday in " + target + ".";
            return new Phrase(target + " இல் உங்கள் பிறந்தநாளில் உங்களுக்கு " + years + " வயது.", en);
        }
        String en;
        if (target > today.getYear()) {
            en = "You'll turn " + years + " in " + target + ", so you'll be " + (years - 1) + " or " + years
                    + " depending on your birthday.";
        } else if (target == today.getYear()) {
            en = "You turn " + years + " this year, so you're " + (years - 1) + " or " + years
                    + " right now, depending on whether your birthday has passed.";
        } else {
            en = "You turned " + years + " in " + target + ".";
        }
        String ta = target + " இல் உங்களுக்கு " + years + " வயது ஆகும் (பிறந்தநாளைப் பொறுத்து "
                + (years - 1) + " அல்லது " + years + ").";
        return new Phrase(ta, en);
    }

    private static Phrase beforeBirth() {
        return new Phrase("அது நீங்கள் பிறப்பதற்கு முன்!", "That's before you were born!");
    }

    private static Phrase offset(Query q, LocalDate today) {
        LocalDate base = today;
        DateText.Found bf = q.dates.isEmpty() ? null : q.dates.get(0);
        if (bf != null) {
            base = DateText.resolve(bf, today, true);
            if (base == null) return null;
        }
        LocalDate d;
        switch (q.unit) {
            case WEEKS: d = base.plusWeeks(q.amount); break;
            case MONTHS: d = base.plusMonths(q.amount); break;
            case YEARS: d = base.plusYears(q.amount); break;
            default: d = base.plusDays(q.amount);
        }
        int n = Math.abs(q.amount);
        String unit = q.unit.name().toLowerCase(Locale.ROOT);
        unit = unit.substring(0, unit.length() - 1);
        String unitTa = q.unit == Unit.DAYS ? "நாட்கள்" : q.unit == Unit.WEEKS ? "வாரங்கள்"
                : q.unit == Unit.MONTHS ? "மாதங்கள்" : "ஆண்டுகள்";
        String amt = SpokenDates.plural(n, unit);
        String from = bf == null ? (q.amount < 0 ? " ago" : " from today") : (q.amount < 0 ? " before " : " after ")
                + short_(base);
        String fromTa = bf == null ? (q.amount < 0 ? " முன்பு" : " கழித்து") : (" " + shortTa(base)
                + (q.amount < 0 ? " க்கு முன்" : " க்குப் பிறகு"));
        String verb = d.isBefore(today) ? " was " : " is ";
        return new Phrase(n + " " + unitTa + fromTa + ": " + SpokenDates.dateTa(d) + ".",
                capital(amt + from) + verb + SpokenDates.dateEn(d) + ".");
    }

    private static Phrase tentative(Phrase p, DateText.Found f, LocalDate d) {
        if (f.kind != DateText.Kind.OCCASION || !Occasions.tentative(f.occasion, d.getYear())) return p;
        return new Phrase(p.tamil + " பிறை தெரிவதைப் பொறுத்து தேதி மாறலாம்.",
                p.english + " The date may shift by a day depending on the moon sighting.");
    }

    private static String greetingEn(DateText.Found f) {
        if (f.kind != DateText.Kind.OCCASION) return "";
        switch (f.occasion.key) {
            case "christmas": return " Merry Christmas!";
            case "newyear": return " Happy New Year!";
            case "diwali": return " Happy Deepavali!";
            case "pongal": return " Happy Pongal!";
            case "tamilnewyear": return " Happy Tamil New Year!";
            default: return "";
        }
    }

    private static String greetingTa(DateText.Found f) {
        if (f.kind != DateText.Kind.OCCASION) return "";
        switch (f.occasion.key) {
            case "christmas": return " கிறிஸ்துமஸ் வாழ்த்துகள்!";
            case "newyear": return " புத்தாண்டு வாழ்த்துகள்!";
            case "diwali": return " தீபாவளி வாழ்த்துகள்!";
            case "pongal": return " பொங்கல் வாழ்த்துகள்!";
            case "tamilnewyear": return " இனிய தமிழ்ப் புத்தாண்டு வாழ்த்துகள்!";
            default: return "";
        }
    }

    /** "8 weeks and 2 days" / "1 month and 26 days" / "56 days", as asked. */
    static String amount(LocalDate a, LocalDate b, long days, Unit unit) {
        switch (unit) {
            case WEEKS: {
                long w = days / 7, r = days % 7;
                return r == 0 ? SpokenDates.plural(w, "week")
                        : SpokenDates.plural(w, "week") + " and " + SpokenDates.plural(r, "day");
            }
            case MONTHS:
            case YEARS: {
                Period p = Period.between(a, b);
                List<String> parts = new ArrayList<>();
                if (p.getYears() > 0) parts.add(SpokenDates.plural(p.getYears(), "year"));
                if (p.getMonths() > 0) parts.add(SpokenDates.plural(p.getMonths(), "month"));
                if (p.getDays() > 0 || parts.isEmpty()) parts.add(SpokenDates.plural(p.getDays(), "day"));
                return SpokenDates.joinEn(parts);
            }
            default:
                return SpokenDates.plural(days, "day");
        }
    }

    static String amountTa(LocalDate a, LocalDate b, long days, Unit unit) {
        switch (unit) {
            case WEEKS: {
                long w = days / 7, r = days % 7;
                return w + " வாரம்" + (r == 0 ? "" : " " + r + " நாள்");
            }
            case MONTHS:
            case YEARS: {
                Period p = Period.between(a, b);
                StringBuilder sb = new StringBuilder();
                if (p.getYears() > 0) sb.append(p.getYears()).append(" ஆண்டு ");
                if (p.getMonths() > 0) sb.append(p.getMonths()).append(" மாதம் ");
                if (p.getDays() > 0 || sb.length() == 0) sb.append(p.getDays()).append(" நாள்");
                return sb.toString().trim();
            }
            default:
                return days + " நாட்கள்";
        }
    }

    private static String nameEn(DateText.Found f, LocalDate d) {
        if (f.kind == DateText.Kind.OCCASION) return f.occasion.english;
        if (f.kind == DateText.Kind.RELATIVE) return short_(d);
        return short_(d);
    }

    private static String nameTa(DateText.Found f, LocalDate d) {
        if (f.kind == DateText.Kind.OCCASION) return f.occasion.tamil;
        return shortTa(d);
    }

    /** "25 December 2026". */
    static String short_(LocalDate d) {
        return d.getDayOfMonth() + " " + SpokenDates.MONTHS_EN[d.getMonthValue() - 1] + " " + d.getYear();
    }

    static String shortTa(LocalDate d) {
        return d.getYear() + " " + SpokenDates.MONTHS_TA[d.getMonthValue() - 1] + " " + d.getDayOfMonth();
    }

    private static String relativeWord(LocalDate d, LocalDate today) {
        long n = ChronoUnit.DAYS.between(today, d);
        if (n == 1) return "tomorrow";
        if (n == -1) return "yesterday";
        if (n == 2) return "the day after tomorrow";
        if (n == -2) return "the day before yesterday";
        return short_(d);
    }

    private static String relativeTa(LocalDate d, LocalDate today) {
        long n = ChronoUnit.DAYS.between(today, d);
        if (n == 1) return "நாளை";
        if (n == -1) return "நேற்று";
        if (n == 2) return "நாளை மறுநாள்";
        if (n == -2) return "நேற்று முன்தினம்";
        return shortTa(d);
    }

    static String capital(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
