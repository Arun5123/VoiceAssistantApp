package com.example.voiceassistant.features.trader;

import com.example.voiceassistant.features.invest.MiniJson;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * NSE's equity trading calendar: holidays, trading hours and derivative expiry days. Pure Java.
 * <ul>
 *   <li>2026: NSE's own list ({@code nseindia.com/api/holiday-master?type=trading}, segment CM), read on
 *       13 November 2026.</li>
 *   <li>2027: NSE had not published its list on that day. Only three holidays that fall on the same
 *       date every year (or follow from Easter) and on a weekday are bundled, marked "expected".
 *       {@link #merged} replaces them with the official list once the phone has fetched it.</li>
 *   <li>Expiry days (rule since 1 September 2025): Nifty 50 weekly on Tuesday, NSE monthly contracts
 *       on the last Tuesday, Sensex weekly on Thursday, BSE monthly on the last Thursday; a holiday
 *       moves the expiry to the trading day before.</li>
 * </ul>
 */
public final class NseCalendar {
    public static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    public static final LocalTime OPEN = LocalTime.of(9, 15);
    public static final LocalTime CLOSE = LocalTime.of(15, 30);
    /** When the bundled lists were read from NSE. */
    public static final LocalDate AS_OF = LocalDate.of(2026, 11, 13);

    private static final String[][] BUNDLED = {
            {"2026-01-15", "Municipal Corporation Election, Maharashtra"}, {"2026-01-26", "Republic Day"},
            {"2026-02-15", "Mahashivratri"}, {"2026-03-03", "Holi"}, {"2026-03-21", "Ramzan Eid"},
            {"2026-03-26", "Ram Navami"}, {"2026-03-31", "Mahavir Jayanti"}, {"2026-04-03", "Good Friday"},
            {"2026-04-14", "Ambedkar Jayanti"}, {"2026-05-01", "Maharashtra Day"}, {"2026-05-28", "Bakri Eid"},
            {"2026-06-26", "Muharram"}, {"2026-08-15", "Independence Day"}, {"2026-09-14", "Ganesh Chaturthi"},
            {"2026-10-02", "Gandhi Jayanti"}, {"2026-10-20", "Dussehra"}, {"2026-11-08", "Diwali Laxmi Pujan"},
            {"2026-11-10", "Diwali Balipratipada"}, {"2026-11-24", "Guru Nanak Jayanti"}, {"2026-12-25", "Christmas"},
    };
    /** Not from NSE: fixed-date holidays NSE has kept every year, and Good Friday (Easter is 28 March 2027). */
    private static final String[][] EXPECTED = {
            {"2027-01-26", "Republic Day"}, {"2027-03-26", "Good Friday"}, {"2027-04-14", "Ambedkar Jayanti"},
    };

    private final TreeMap<LocalDate, String> holidays = new TreeMap<>();
    /** Years whose list came from NSE itself. */
    private final Set<Integer> official = new HashSet<>();

    private NseCalendar() {}

    /** The bundled calendar only. */
    public static NseCalendar bundled() {
        NseCalendar c = new NseCalendar();
        for (String[] h : BUNDLED) c.holidays.put(LocalDate.parse(h[0]), h[1]);
        c.official.add(2026);
        for (String[] h : EXPECTED) c.holidays.put(LocalDate.parse(h[0]), h[1]);
        return c;
    }

    /**
     * The bundled calendar with a fetched list laid over it ({@link #encode} text). A fetched year
     * replaces the bundled one whole, since NSE's list is the authority (it also adds holidays
     * declared at short notice).
     */
    public static NseCalendar merged(String fetched) {
        NseCalendar c = bundled();
        Map<LocalDate, String> extra = decode(fetched);
        Set<Integer> years = new HashSet<>();
        for (LocalDate d : extra.keySet()) years.add(d.getYear());
        for (int y : years) {
            c.holidays.keySet().removeIf(d -> d.getYear() == y);
            c.official.add(y);
        }
        c.holidays.putAll(extra);
        return c;
    }

    // ------------------------------------------------------------------ NSE's list

    private static final DateTimeFormatter NSE_DAY = DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH);

    /** The equity (CM) holidays from NSE's holiday-master reply; empty when it isn't that reply. */
    public static Map<LocalDate, String> parse(String json) {
        Map<LocalDate, String> out = new TreeMap<>();
        for (Object o : MiniJson.arr(MiniJson.parse(json), "CM")) {
            try {
                LocalDate d = LocalDate.parse(MiniJson.str(o, "tradingDate").trim(), NSE_DAY);
                String name = MiniJson.str(o, "description").replace("*", "").replaceAll("\\s+", " ").trim();
                out.put(d, name.isEmpty() ? "Holiday" : name);
            } catch (RuntimeException ignored) {
                // a row without a readable date
            }
        }
        return out;
    }

    public static String encode(Map<LocalDate, String> holidays) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<LocalDate, String> e : holidays.entrySet()) {
            sb.append(e.getKey()).append('\t').append(e.getValue().replace('\t', ' ').replace('\n', ' ')).append('\n');
        }
        return sb.toString();
    }

    static Map<LocalDate, String> decode(String text) {
        Map<LocalDate, String> out = new TreeMap<>();
        if (text == null) return out;
        for (String line : text.split("\n")) {
            String[] p = line.split("\t");
            if (p.length < 2) continue;
            try {
                out.put(LocalDate.parse(p[0]), p[1]);
            } catch (RuntimeException ignored) {
                // skip a damaged line
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ days and hours

    /** The holiday's name, or null on a day that isn't one. */
    public String holiday(LocalDate d) {
        return holidays.get(d);
    }

    /** True when the year's holidays come from NSE (not only "expected" ones, or none). */
    public boolean official(int year) {
        return official.contains(year);
    }

    /** True when at least something is known about the year. */
    public boolean covers(int year) {
        return official(year) || !holidaysIn(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31)).isEmpty();
    }

    public static boolean weekend(LocalDate d) {
        return d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY;
    }

    public boolean isTradingDay(LocalDate d) {
        return !weekend(d) && !holidays.containsKey(d);
    }

    /** Whether the normal session is running at this moment (India time). */
    public boolean isOpen(LocalDateTime ist) {
        LocalTime t = ist.toLocalTime();
        return isTradingDay(ist.toLocalDate()) && !t.isBefore(OPEN) && t.isBefore(CLOSE);
    }

    /** The first trading day on or after {@code d}. */
    public LocalDate tradingDayFrom(LocalDate d) {
        LocalDate x = d;
        for (int i = 0; i < 30 && !isTradingDay(x); i++) x = x.plusDays(1);
        return x;
    }

    /** The last trading day on or before {@code d}. */
    public LocalDate tradingDayUpTo(LocalDate d) {
        LocalDate x = d;
        for (int i = 0; i < 30 && !isTradingDay(x); i++) x = x.minusDays(1);
        return x;
    }

    /** Holidays from {@code from} to {@code to}, both included, in date order (weekend ones too). */
    public List<Map.Entry<LocalDate, String>> holidaysIn(LocalDate from, LocalDate to) {
        if (to.isBefore(from)) return new ArrayList<>();
        return new ArrayList<>(holidays.subMap(from, true, to, true).entrySet());
    }

    /** The next holiday on a weekday, on or after {@code from}; null when none is known. */
    public Map.Entry<LocalDate, String> nextHoliday(LocalDate from) {
        for (Map.Entry<LocalDate, String> e : holidays.tailMap(from, true).entrySet()) {
            if (!weekend(e.getKey())) return e;
        }
        return null;
    }

    // ------------------------------------------------------------------ expiry days

    /** Whose contracts: NSE's (Nifty, Bank Nifty, stocks) or BSE's (Sensex, Bankex). */
    public enum Exchange {
        NSE(DayOfWeek.TUESDAY), BSE(DayOfWeek.THURSDAY);

        final DayOfWeek day;

        Exchange(DayOfWeek day) {
            this.day = day;
        }
    }

    /** The next weekly expiry on or after {@code from}. */
    public LocalDate weeklyExpiry(Exchange x, LocalDate from) {
        LocalDate d = from.with(TemporalAdjusters.nextOrSame(x.day));
        LocalDate e = tradingDayUpTo(d);
        // A holiday pulled this week's expiry to a day already gone: take next week's.
        return e.isBefore(from) ? tradingDayUpTo(d.plusWeeks(1)) : e;
    }

    public LocalDate monthlyExpiry(Exchange x, YearMonth month) {
        return tradingDayUpTo(month.atEndOfMonth().with(TemporalAdjusters.lastInMonth(x.day)));
    }

    /** The next monthly expiry on or after {@code from}. */
    public LocalDate nextMonthlyExpiry(Exchange x, LocalDate from) {
        LocalDate e = monthlyExpiry(x, YearMonth.from(from));
        return e.isBefore(from) ? monthlyExpiry(x, YearMonth.from(from).plusMonths(1)) : e;
    }
}
