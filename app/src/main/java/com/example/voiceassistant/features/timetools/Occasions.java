package com.example.voiceassistant.features.timetools;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Festivals and days people count down to. Fixed-date days are computed; Easter-based and
 * "n-th Sunday" days follow their rule; lunar festivals come from a verified table and, for later
 * years, from the same public calendar fetched at run time ({@link #addFromIcs}). For a year we have
 * no verified date for, {@link #dateIn} returns null and the feature says it doesn't know.
 */
public final class Occasions {
    private Occasions() {}

    /**
     * Public Google Calendar "Holidays in India" feed (keyless iCal), used at run time for years
     * missing from the table below.
     */
    public static final String ICS_URL =
            "https://calendar.google.com/calendar/ical/en.indian%23holiday%40group.v.calendar.google.com/public/basic.ics";

    public static final class Occasion {
        public final String key;
        public final String english;
        public final String tamil;
        final MonthDay fixed;
        /** Islamic dates depend on the moon sighting; the reply says the date is expected. */
        public final boolean moonSighted;
        /** The first one, for "how many years since independence". */
        public LocalDate origin;

        Occasion(String key, String english, String tamil, MonthDay fixed, boolean moonSighted) {
            this.key = key;
            this.english = english;
            this.tamil = tamil;
            this.fixed = fixed;
            this.moonSighted = moonSighted;
        }
    }

    public static final class Found {
        public final Occasion occasion;
        public final int start;
        public final int end;

        Found(Occasion occasion, int start, int end) {
            this.occasion = occasion;
            this.start = start;
            this.end = end;
        }
    }

    private static final Map<String, Occasion> BY_KEY = new LinkedHashMap<>();
    private static final Map<String, Occasion> ALIASES = new HashMap<>();
    /** key -> year -> date, for lunar festivals. */
    private static final Map<String, Map<Integer, LocalDate>> TABLE = new HashMap<>();
    /** iCal SUMMARY (without "(tentative)") -> key. */
    private static final Map<String, String> ICS_NAMES = new HashMap<>();
    private static final Pattern ANY;

    private static void def(String key, String en, String ta, MonthDay fixed, String... aliases) {
        defFull(key, en, ta, fixed, false, aliases);
    }

    private static void defFull(String key, String en, String ta, MonthDay fixed, boolean moon, String... aliases) {
        Occasion o = new Occasion(key, en, ta, fixed, moon);
        BY_KEY.put(key, o);
        ALIASES.put(en.toLowerCase(), o);
        for (String a : aliases) ALIASES.put(a, o);
    }

    private static void table(String key, String icsName, String... yyyymmdd) {
        Map<Integer, LocalDate> m = TABLE.computeIfAbsent(key, k -> new HashMap<>());
        for (String d : yyyymmdd) {
            LocalDate date = LocalDate.of(Integer.parseInt(d.substring(0, 4)), Integer.parseInt(d.substring(4, 6)),
                    Integer.parseInt(d.substring(6, 8)));
            m.put(date.getYear(), date);
        }
        if (icsName != null) ICS_NAMES.put(icsName, key);
    }

    static {
        // Fixed dates
        def("christmas", "Christmas", "கிறிஸ்துமஸ்", MonthDay.of(12, 25), "xmas", "christmas day");
        def("christmaseve", "Christmas Eve", "கிறிஸ்துமஸ் முந்தைய நாள்", MonthDay.of(12, 24));
        def("newyear", "New Year", "புத்தாண்டு", MonthDay.of(1, 1), "new year's day", "new years day",
                "new years", "new year's", "english new year");
        def("newyearseve", "New Year's Eve", "புத்தாண்டுக்கு முந்தைய நாள்", MonthDay.of(12, 31),
                "new years eve", "new year eve");
        def("independence", "Independence Day", "சுதந்திர தினம்", MonthDay.of(8, 15), "independence");
        def("republic", "Republic Day", "குடியரசு தினம்", MonthDay.of(1, 26));
        BY_KEY.get("independence").origin = LocalDate.of(1947, 8, 15);
        BY_KEY.get("republic").origin = LocalDate.of(1950, 1, 26);
        def("gandhi", "Gandhi Jayanti", "காந்தி ஜெயந்தி", MonthDay.of(10, 2), "gandhi jayanthi",
                "gandhi's birthday", "gandhiji's birthday");
        // Puthandu falls on 14 April (Tamil Nadu Government Gazette holiday lists; Wikipedia "Puthandu"
        // cites the 2026 gazette). It is solar, so it stays on 14 April.
        def("tamilnewyear", "Tamil New Year", "தமிழ்ப் புத்தாண்டு", MonthDay.of(4, 14), "puthandu",
                "tamil new years", "chithirai first", "chithirai 1", "tamil newyear", "chithirai thirunal");
        def("valentine", "Valentine's Day", "காதலர் தினம்", MonthDay.of(2, 14), "valentines day",
                "valentine day", "lovers day");
        def("womensday", "Women's Day", "மகளிர் தினம்", MonthDay.of(3, 8), "womens day",
                "international women's day");
        def("mayday", "May Day", "மே தினம்", MonthDay.of(5, 1), "labour day", "labor day", "workers day");
        def("teachers", "Teachers' Day", "ஆசிரியர் தினம்", MonthDay.of(9, 5), "teachers day",
                "teacher's day", "teachers' day");
        def("children", "Children's Day", "குழந்தைகள் தினம்", MonthDay.of(11, 14), "childrens day",
                "children day");
        def("halloween", "Halloween", "ஹாலோவீன்", MonthDay.of(10, 31));
        def("yoga", "Yoga Day", "யோகா தினம்", MonthDay.of(6, 21), "international yoga day");
        // Rule-based (see dateIn)
        def("easter", "Easter", "ஈஸ்டர்", null, "easter sunday");
        def("goodfriday", "Good Friday", "புனித வெள்ளி", null);
        def("mothersday", "Mother's Day", "அன்னையர் தினம்", null, "mothers day", "mother day");
        def("fathersday", "Father's Day", "தந்தையர் தினம்", null, "fathers day", "father day");
        // Lunar / table-based
        def("pongal", "Pongal", "பொங்கல்", null, "thai pongal", "pongal festival", "thai pongal day");
        def("bhogi", "Bhogi", "போகி", null, "bhogi pongal", "bogi");
        def("mattupongal", "Mattu Pongal", "மாட்டுப் பொங்கல்", null, "maattu pongal", "mattu pongal day",
                "thiruvalluvar day");
        def("kaanumpongal", "Kaanum Pongal", "காணும் பொங்கல்", null, "kanum pongal", "kaanum pongal day");
        def("diwali", "Diwali", "தீபாவளி", null, "deepavali", "deepawali", "dipawali", "divali", "dewali");
        def("vinayagar", "Vinayagar Chathurthi", "விநாயகர் சதுர்த்தி", null, "vinayagar chaturthi",
                "vinayaka chaturthi", "vinayaka chathurthi", "vinayakar chathurthi", "ganesh chaturthi",
                "ganesha chaturthi", "ganesh chathurthi", "ganapathi festival", "pillaiyar chathurthi",
                "ganesh festival");
        def("holi", "Holi", "ஹோலி", null);
        def("dussehra", "Vijayadashami", "விஜயதசமி", null, "dussehra", "dasara", "dasera", "vijaya dashami",
                "vijayadasami");
        def("ayudha", "Ayudha Puja", "ஆயுத பூஜை", null, "ayudha pooja", "ayutha pooja", "ayutha puja",
                "saraswathi pooja", "saraswati puja", "saraswathi puja", "maha navami");
        def("navratri", "Navratri", "நவராத்திரி", null, "navarathri", "navaratri");
        def("onam", "Onam", "ஓணம்", null, "thiruvonam");
        def("janmashtami", "Krishna Jayanthi", "கிருஷ்ண ஜெயந்தி", null, "krishna jayanti", "janmashtami",
                "gokulashtami", "krishnashtami");
        def("ramanavami", "Rama Navami", "ராம நவமி", null, "ram navami", "sri rama navami");
        def("shivaratri", "Maha Shivaratri", "மகா சிவராத்திரி", null, "shivaratri", "sivarathri",
                "maha sivaratri", "shivratri", "maha shivratri");
        def("rakhi", "Raksha Bandhan", "ரக்ஷா பந்தன்", null, "rakhi", "raksha bandan");
        def("mahavir", "Mahavir Jayanti", "மகாவீர் ஜெயந்தி", null, "mahaveer jayanthi", "mahavir jayanthi");
        def("gurunanak", "Guru Nanak Jayanti", "குரு நானக் ஜெயந்தி", null, "guru nanak jayanthi",
                "gurpurab");
        defFull("ramzan", "Ramzan", "ரம்ஜான்", null, true, "ramzan id", "ramadan", "eid", "eid ul fitr",
                "eid al fitr", "id ul fitr", "ramzan eid", "ramadan eid", "eid-ul-fitr");
        defFull("bakrid", "Bakrid", "பக்ரீத்", null, true, "bakri eid", "eid al adha", "eid ul adha",
                "eid ul azha", "bakreed");
        defFull("muharram", "Muharram", "மொஹரம்", null, true, "ashura");
        defFull("milad", "Milad-un-Nabi", "மீலாது நபி", null, true, "milad un nabi", "milad un-nabi",
                "meeladi nabi", "milad nabi");
        // Karthigai Deepam: no authoritative machine-readable source was found, so it is always "unknown".
        def("karthigai", "Karthigai Deepam", "கார்த்திகை தீபம்", null, "karthigai deepam", "karthikai deepam",
                "karthigai", "karthika deepam", "karthigai deepam festival");

        // Lunar festival dates for 2025-2031, verified on 2026-10-30 against the public Google Calendar
        // "Holidays in India" feed (ICS_URL above) and cross-checked with Wikipedia infoboxes
        // (Diwali 2027-10-29 and 2028-10-17, Ganesh Chaturthi 2026-09-14 and 2027-09-04,
        // Puthandu 2026-04-14). Islamic dates from 2027 on are marked tentative in that feed.
        table("pongal", "Pongal", "20250114", "20260114", "20270115", "20280115", "20290114", "20300114", "20310115");
        table("diwali", "Diwali/Deepavali", "20251020", "20261108", "20271029", "20281017", "20291105", "20301026", "20311114");
        table("vinayagar", "Ganesh Chaturthi", "20250827", "20260914", "20270904", "20280823", "20290911", "20300901",
                "20310920");
        table("holi", "Holi", "20250314", "20260304", "20270322", "20280311", "20290301", "20300320", "20310309");
        table("dussehra", "Dussehra", "20251002", "20261020", "20271009", "20280927", "20291016", "20301006", "20311025");
        table("ayudha", "Maha Navami", "20251001", "20271008");
        table("navratri", "First Day of Sharad Navratri", "20250922", "20261011", "20270930", "20280919", "20291008",
                "20300928", "20311017");
        table("onam", "Onam", "20250905", "20260826", "20270912", "20280901", "20290822", "20300909", "20310830");
        table("janmashtami", "Janmashtami", "20250816", "20260904", "20270825", "20280813", "20290901", "20300821", "20310810");
        table("ramanavami", "Rama Navami", "20250406", "20260326", "20270415", "20280403", "20290422", "20300412", "20310401");
        table("shivaratri", "Maha Shivaratri", "20250226", "20260215", "20270306", "20280223", "20290211", "20300302",
                "20310220");
        table("rakhi", "Raksha Bandhan", "20250809", "20260828", "20270817", "20280805", "20290823", "20300813", "20310802");
        table("mahavir", "Mahavir Jayanti", "20250410", "20260331", "20270419", "20280407", "20290426", "20300416");
        table("gurunanak", "Guru Nanak Jayanti", "20251105", "20261124", "20271114");
        table("ramzan", "Ramzan Id", "20250331", "20260321", "20270310", "20280227", "20290215", "20300205", "20310125");
        table("bakrid", "Bakrid", "20250607", "20260528", "20270517", "20280506", "20290425", "20300414", "20310403");
        table("muharram", "Muharram/Ashura", "20250706", "20260626", "20270616", "20280604", "20290525", "20300514",
                "20310503");
        table("milad", "Milad un-Nabi", "20250905", "20260826", "20270815");

        List<String> keys = new ArrayList<>(ALIASES.keySet());
        keys.sort(Comparator.comparingInt(String::length).reversed());
        StringBuilder sb = new StringBuilder();
        for (String k : keys) {
            if (sb.length() > 0) sb.append('|');
            sb.append(Pattern.quote(k));
        }
        ANY = Pattern.compile("(?<![\\w'])(?:" + sb + ")(?![\\w])");
    }

    public static Occasion get(String key) {
        return BY_KEY.get(key);
    }

    /** First occasion named in the text (longest alias wins: "christmas eve" over "christmas"). */
    public static Found find(String text) {
        if (text == null) return null;
        Matcher m = ANY.matcher(text.toLowerCase());
        return m.find() ? new Found(ALIASES.get(m.group()), m.start(), m.end()) : null;
    }

    /** The occasion's date in that year, or null when it isn't known. */
    public static LocalDate dateIn(Occasion o, int year) {
        if (o.fixed != null) return o.fixed.atYear(year);
        switch (o.key) {
            case "easter": return easter(year);
            case "goodfriday": return easter(year).minusDays(2);
            case "mothersday":
                return LocalDate.of(year, 5, 1).with(TemporalAdjusters.dayOfWeekInMonth(2, DayOfWeek.SUNDAY));
            case "fathersday":
                return LocalDate.of(year, 6, 1).with(TemporalAdjusters.dayOfWeekInMonth(3, DayOfWeek.SUNDAY));
            case "bhogi": return shifted("pongal", year, -1);
            case "mattupongal": return shifted("pongal", year, 1);
            case "kaanumpongal": return shifted("pongal", year, 2);
            default: return lookup(o.key, year);
        }
    }

    private static LocalDate shifted(String key, int year, int days) {
        LocalDate d = lookup(key, year);
        return d == null ? null : d.plusDays(days);
    }

    private static synchronized LocalDate lookup(String key, int year) {
        Map<Integer, LocalDate> m = TABLE.get(key);
        return m == null ? null : m.get(year);
    }

    /** Whether the date for that year is only expected (moon sighting / provisional listing). */
    public static boolean tentative(Occasion o, int year) {
        return o.moonSighted && year >= 2027;
    }

    /** Result of a "next/last occurrence" lookup; date is null when that year's date is unknown. */
    public static final class When {
        public final LocalDate date;
        public final int year;

        When(LocalDate date, int year) {
            this.date = date;
            this.year = year;
        }
    }

    /** The next occurrence on or after today (today counts). */
    public static When next(Occasion o, LocalDate today) {
        int y = today.getYear();
        LocalDate d = dateIn(o, y);
        if (d != null && !d.isBefore(today)) return new When(d, y);
        if (d == null) {
            // Unknown this year: only safe to answer with next year's if this year's has surely passed,
            // which we can't tell, so report this year as unknown.
            return new When(null, y);
        }
        return new When(dateIn(o, y + 1), y + 1);
    }

    /** The most recent occurrence on or before today. */
    public static When last(Occasion o, LocalDate today) {
        int y = today.getYear();
        LocalDate d = dateIn(o, y);
        if (d != null && !d.isAfter(today)) return new When(d, y);
        if (d == null) return new When(null, y);
        return new When(dateIn(o, y - 1), y - 1);
    }

    /** Anonymous Gregorian algorithm (Meeus/Jones/Butcher). */
    static LocalDate easter(int year) {
        int a = year % 19, b = year / 100, c = year % 100, d = b / 4, e = b % 4;
        int f = (b + 8) / 25, g = (b - f + 1) / 3, h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4, k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int month = (h + l - 7 * m + 114) / 31, day = ((h + l - 7 * m + 114) % 31) + 1;
        return LocalDate.of(year, month, day);
    }

    /**
     * Adds dates from the public holiday iCal feed for years the built-in table lacks (it never
     * replaces verified entries). Returns how many dates were added.
     */
    public static synchronized int addFromIcs(String ics) {
        if (ics == null) return 0;
        String text = ics.replace("\r\n ", "").replace("\n ", "");
        Matcher ev = Pattern.compile("BEGIN:VEVENT(.*?)END:VEVENT", Pattern.DOTALL).matcher(text);
        Pattern start = Pattern.compile("DTSTART;VALUE=DATE:(\\d{8})");
        Pattern summary = Pattern.compile("SUMMARY:([^\\r\\n]*)");
        int added = 0;
        while (ev.find()) {
            Matcher s = start.matcher(ev.group(1));
            Matcher n = summary.matcher(ev.group(1));
            if (!s.find() || !n.find()) continue;
            String name = n.group(1).replace(" (tentative)", "").trim();
            String key = ICS_NAMES.get(name);
            if (key == null) continue;
            String d = s.group(1);
            LocalDate date;
            try {
                date = LocalDate.of(Integer.parseInt(d.substring(0, 4)), Integer.parseInt(d.substring(4, 6)),
                        Integer.parseInt(d.substring(6, 8)));
            } catch (RuntimeException e) {
                continue;
            }
            Map<Integer, LocalDate> m = TABLE.computeIfAbsent(key, k -> new HashMap<>());
            if (!m.containsKey(date.getYear())) {
                m.put(date.getYear(), date);
                added++;
            }
        }
        return added;
    }

    /** Whether an online lookup could still help (a lunar festival with no date for that year). */
    public static boolean fetchable(Occasion o) {
        return ICS_NAMES.containsValue(o.key) || o.key.equals("bhogi") || o.key.equals("mattupongal")
                || o.key.equals("kaanumpongal");
    }
}
