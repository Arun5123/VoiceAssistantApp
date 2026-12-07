package com.example.voiceassistant.features.tamil;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Tamil Nadu public holidays, transcribed from the official Government Orders of the Public
 * (Miscellaneous) Department, "Public Holidays under Negotiable Instruments Act, 1881":
 * 2026: G.O.(Ms.) No.708 dated 11.11.2025,
 *       https://cms.tn.gov.in/cms_migrated/document/GO/public_e_708_2025.pdf
 * 2027: G.O.(Ms.) No.613 dated 06.10.2026,
 *       https://cms.tn.gov.in/cms_migrated/document/GO/public_e_613_2026.pdf
 * Both orders also close State Government offices on all Saturdays and Sundays. The 1 April "annual
 * closing of accounts" applies only to commercial and co-operative banks.
 */
public final class TamilHolidays {
    private TamilHolidays() {}

    public static final int FIRST_YEAR = 2026;
    public static final int LAST_YEAR = 2027;

    public static final class Holiday {
        public final LocalDate date;
        public final String english;
        public final String tamil;
        public final boolean banksOnly;
        /** Lower-case phrases people use for it (English, as commands arrive translated). */
        final String[] aliases;

        Holiday(LocalDate date, String english, String tamil, boolean banksOnly, String... aliases) {
            this.date = date;
            this.english = english;
            this.tamil = tamil;
            this.banksOnly = banksOnly;
            this.aliases = aliases;
        }

        public String name(boolean tamilReply) {
            return tamilReply ? tamil : english;
        }
    }

    private static final String[] NEW_YEAR = {"new year's day", "new years day", "new year day", "new year", "january 1st", "january first"};
    private static final String[] PONGAL = {"thai pongal", "pongal", "sankranti", "sankranthi", "makar sankranti"};
    private static final String[] VALLUVAR = {"thiruvalluvar day", "thiruvalluvar", "valluvar day", "tiruvalluvar day"};
    private static final String[] UZHAVAR = {"uzhavar thirunal", "uzhavar", "farmers day", "farmers festival", "ulavar thirunal"};
    private static final String[] REPUBLIC = {"republic day"};
    private static final String[] POOSAM = {"thai poosam", "thaipoosam", "thaipusam", "thai pusam", "poosam"};
    private static final String[] TELUGU = {"telugu new year", "ugadi", "yugadi"};
    private static final String[] RAMZAN = {"ramzan", "ramadan", "eid ul fitr", "id ul fitr", "eid al fitr", "idul fitr", "eid"};
    private static final String[] MAHAVEER = {"mahaveer jayanthi", "mahavir jayanti", "mahaveer jayanti", "mahavir jayanthi", "mahaveer", "mahavir"};
    private static final String[] CLOSING = {"annual closing", "bank closing", "closing of accounts", "year end closing"};
    private static final String[] GOOD_FRIDAY = {"good friday"};
    private static final String[] TAMIL_NEW_YEAR = {"tamil new year", "puthandu", "chithirai first", "chithirai 1", "ambedkar jayanthi", "ambedkar jayanti", "ambedkar"};
    private static final String[] MAY_DAY = {"may day", "labour day", "labor day", "workers day", "may 1st", "may first"};
    private static final String[] BAKRID = {"bakrid", "bakri eid", "bakr id", "eid al adha", "eid ul adha", "id ul zuha", "idul azha", "idul zuha", "bakreed"};
    private static final String[] MUHARRAM = {"muharram", "moharram"};
    private static final String[] INDEPENDENCE = {"independence day", "august 15th", "august 15"};
    private static final String[] MILAD = {"milad un nabi", "milad-un-nabi", "miladi nabi", "prophet's birthday", "prophets birthday", "eid e milad", "mawlid"};
    private static final String[] KRISHNA = {"krishna jayanthi", "krishna jayanti", "janmashtami", "gokulashtami", "krishna jeyanthi"};
    private static final String[] VINAYAKAR = {"vinayakar chathurthi", "vinayagar chathurthi", "vinayaka chaturthi", "ganesh chaturthi", "ganesha chaturthi", "vinayagar", "vinayakar", "ganesh"};
    private static final String[] GANDHI = {"gandhi jayanthi", "gandhi jayanti", "gandhi"};
    private static final String[] AYUTHA = {"ayutha pooja", "ayudha pooja", "ayudha puja", "ayutha puja", "saraswathi pooja", "saraswati puja", "saraswathi puja"};
    private static final String[] VIJAYA = {"vijaya dasami", "vijayadasami", "vijayadashami", "dussehra", "dasara", "dasera"};
    private static final String[] DEEPAVALI = {"deepavali", "diwali", "deepawali", "divali"};
    private static final String[] CHRISTMAS = {"christmas", "xmas"};

    private static final String TN_NEW_YEAR = "ஆங்கிலப் புத்தாண்டு";

    static final List<Holiday> ALL = Arrays.asList(
            // 2026 (G.O. 708/2025)
            h(2026, 1, 1, "New Year's Day", TN_NEW_YEAR, NEW_YEAR),
            h(2026, 1, 15, "Pongal", "பொங்கல்", PONGAL),
            h(2026, 1, 16, "Thiruvalluvar Day", "திருவள்ளுவர் தினம்", VALLUVAR),
            h(2026, 1, 17, "Uzhavar Thirunal", "உழவர் திருநாள்", UZHAVAR),
            h(2026, 1, 26, "Republic Day", "குடியரசு தினம்", REPUBLIC),
            h(2026, 2, 1, "Thai Poosam", "தைப்பூசம்", POOSAM),
            h(2026, 3, 19, "Telugu New Year's Day", "தெலுங்கு வருடப் பிறப்பு", TELUGU),
            h(2026, 3, 21, "Ramzan", "ரம்ஜான்", RAMZAN),
            h(2026, 3, 31, "Mahaveer Jayanthi", "மகாவீரர் ஜெயந்தி", MAHAVEER),
            bank(2026, 4, 1),
            h(2026, 4, 3, "Good Friday", "புனித வெள்ளி", GOOD_FRIDAY),
            h(2026, 4, 14, "Tamil New Year's Day and Dr. B. R. Ambedkar's Birthday",
                    "தமிழ்ப் புத்தாண்டு மற்றும் அம்பேத்கர் பிறந்தநாள்", TAMIL_NEW_YEAR),
            h(2026, 5, 1, "May Day", "மே தினம்", MAY_DAY),
            h(2026, 5, 28, "Bakrid", "பக்ரீத்", BAKRID),
            h(2026, 6, 26, "Muharram", "மொகரம்", MUHARRAM),
            h(2026, 8, 15, "Independence Day", "சுதந்திர தினம்", INDEPENDENCE),
            h(2026, 8, 26, "Milad-un-Nabi", "மீலாது நபி", MILAD),
            h(2026, 9, 4, "Krishna Jayanthi", "கிருஷ்ண ஜெயந்தி", KRISHNA),
            h(2026, 9, 14, "Vinayakar Chathurthi", "விநாயகர் சதுர்த்தி", VINAYAKAR),
            h(2026, 10, 2, "Gandhi Jayanthi", "காந்தி ஜெயந்தி", GANDHI),
            h(2026, 10, 19, "Ayutha Pooja", "ஆயுத பூஜை", AYUTHA),
            h(2026, 10, 20, "Vijaya Dasami", "விஜயதசமி", VIJAYA),
            h(2026, 11, 8, "Deepavali", "தீபாவளி", DEEPAVALI),
            h(2026, 12, 25, "Christmas", "கிறிஸ்துமஸ்", CHRISTMAS),
            // 2027 (G.O. 613/2026)
            h(2027, 1, 1, "New Year's Day", TN_NEW_YEAR, NEW_YEAR),
            h(2027, 1, 15, "Pongal", "பொங்கல்", PONGAL),
            h(2027, 1, 16, "Thiruvalluvar Day", "திருவள்ளுவர் தினம்", VALLUVAR),
            h(2027, 1, 17, "Uzhavar Thirunal", "உழவர் திருநாள்", UZHAVAR),
            h(2027, 1, 22, "Thai Poosam", "தைப்பூசம்", POOSAM),
            h(2027, 1, 26, "Republic Day", "குடியரசு தினம்", REPUBLIC),
            h(2027, 3, 10, "Ramzan", "ரம்ஜான்", RAMZAN),
            h(2027, 3, 26, "Good Friday", "புனித வெள்ளி", GOOD_FRIDAY),
            bank(2027, 4, 1),
            h(2027, 4, 7, "Telugu New Year's Day", "தெலுங்கு வருடப் பிறப்பு", TELUGU),
            h(2027, 4, 14, "Tamil New Year's Day and Dr. B. R. Ambedkar's Birthday",
                    "தமிழ்ப் புத்தாண்டு மற்றும் அம்பேத்கர் பிறந்தநாள்", TAMIL_NEW_YEAR),
            h(2027, 4, 19, "Mahaveer Jayanthi", "மகாவீரர் ஜெயந்தி", MAHAVEER),
            h(2027, 5, 1, "May Day", "மே தினம்", MAY_DAY),
            h(2027, 5, 17, "Bakrid", "பக்ரீத்", BAKRID),
            h(2027, 6, 15, "Muharram", "மொகரம்", MUHARRAM),
            h(2027, 8, 15, "Independence Day and Milad-un-Nabi", "சுதந்திர தினம் மற்றும் மீலாது நபி",
                    concat(INDEPENDENCE, MILAD)),
            h(2027, 8, 25, "Krishna Jayanthi", "கிருஷ்ண ஜெயந்தி", KRISHNA),
            h(2027, 9, 4, "Vinayakar Chathurthi", "விநாயகர் சதுர்த்தி", VINAYAKAR),
            h(2027, 10, 2, "Gandhi Jayanthi", "காந்தி ஜெயந்தி", GANDHI),
            h(2027, 10, 8, "Ayutha Pooja", "ஆயுத பூஜை", AYUTHA),
            h(2027, 10, 9, "Vijaya Dasami", "விஜயதசமி", VIJAYA),
            h(2027, 10, 28, "Deepavali", "தீபாவளி", DEEPAVALI),
            h(2027, 12, 25, "Christmas", "கிறிஸ்துமஸ்", CHRISTMAS)
    );

    private static Holiday h(int y, int m, int d, String en, String ta, String... aliases) {
        return new Holiday(LocalDate.of(y, m, d), en, ta, false, aliases);
    }

    private static Holiday bank(int y, int m, int d) {
        return new Holiday(LocalDate.of(y, m, d), "Annual closing of bank accounts",
                "வங்கிகளின் ஆண்டுக் கணக்கு முடிப்பு", true, CLOSING);
    }

    private static String[] concat(String[] a, String[] b) {
        String[] r = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }

    public static boolean covers(int year) {
        return year >= FIRST_YEAR && year <= LAST_YEAR;
    }

    /** The holidays on this date (usually zero or one). */
    public static List<Holiday> on(LocalDate date) {
        List<Holiday> r = new ArrayList<>();
        for (Holiday h : ALL) if (h.date.equals(date)) r.add(h);
        return r;
    }

    /** The first public holiday strictly after {@code date} (bank-only days skipped), or null. */
    public static Holiday next(LocalDate date) {
        for (Holiday h : ALL) {
            if (!h.banksOnly && h.date.isAfter(date)) return h;
        }
        return null;
    }

    /** Holidays in the given month, bank-only days included. */
    public static List<Holiday> inMonth(int year, int month) {
        List<Holiday> r = new ArrayList<>();
        for (Holiday h : ALL) if (h.date.getYear() == year && h.date.getMonthValue() == month) r.add(h);
        return r;
    }

    public static int countInYear(int year) {
        int n = 0;
        for (Holiday h : ALL) if (h.date.getYear() == year && !h.banksOnly) n++;
        return n;
    }

    /**
     * The holiday the text names, the next one on or after {@code from} (or the last one when the
     * year is over); null when none matches. The longest alias wins, so "tamil new year" beats
     * "new year".
     */
    public static Holiday named(String text, LocalDate from) {
        String t = " " + text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9' ]", " ").replaceAll("\\s+", " ") + " ";
        String best = null;
        for (Holiday h : ALL) {
            for (String a : h.aliases) {
                if (t.contains(" " + a + " ") && (best == null || a.length() > best.length())) best = a;
            }
        }
        if (best == null) return null;
        Holiday upcoming = null, last = null;
        for (Holiday h : ALL) {
            if (!Arrays.asList(h.aliases).contains(best)) continue;
            last = h;
            if (upcoming == null && !h.date.isBefore(from)) upcoming = h;
        }
        return upcoming != null ? upcoming : last;
    }

    /** Whether State Government offices are closed on this weekday (all Saturdays and Sundays). */
    public static boolean weekendClosure(LocalDate date) {
        DayOfWeek d = date.getDayOfWeek();
        return d == DayOfWeek.SATURDAY || d == DayOfWeek.SUNDAY;
    }
}
