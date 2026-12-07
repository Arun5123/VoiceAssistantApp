package com.example.voiceassistant.features.sheets;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * App foreground time per day, from raw usage events, split at local midnight; plus the day/week/app roll-ups the sheets show.
 * Pure Java (event type numbers are UsageEvents' constants, written out so this runs on a plain JVM).
 */
public final class UsageMath {
    private UsageMath() {}

    /** UsageEvents.Event types: ACTIVITY_RESUMED / MOVE_TO_FOREGROUND, ACTIVITY_PAUSED / MOVE_TO_BACKGROUND, ACTIVITY_STOPPED. */
    public static final int FOREGROUND = 1, BACKGROUND = 2, SCREEN_OFF = 16, KEYGUARD_SHOWN = 17, STOPPED = 23, SHUTDOWN = 26;
    public static final long HOUR_MS = 3_600_000L;

    public static final class Ev {
        public final String pkg;
        public final int type;
        public final long at;

        public Ev(String pkg, int type, long at) {
            this.pkg = pkg == null ? "" : pkg;
            this.type = type;
            this.at = at;
        }
    }

    /**
     * Foreground milliseconds per local day per package for events in [start, end). One app is in front at a time: a new app coming
     * forward closes the previous one; screen off, keyguard and shutdown close everything; what is still open at {@code end} is
     * closed there. {@code ignored} packages (home screen, system UI, Jarvis) are left out.
     */
    public static Map<LocalDate, Map<String, Long>> perDay(List<Ev> events, long start, long end, ZoneId zone, Set<String> ignored) {
        Map<LocalDate, Map<String, Long>> out = new TreeMap<>();
        if (events == null) return out;
        List<Ev> sorted = new ArrayList<>(events);
        sorted.sort((a, b) -> Long.compare(a.at, b.at));
        String open = null;
        long since = 0;
        for (Ev e : sorted) {
            if (e.at < start || e.at > end) continue;
            switch (e.type) {
                case FOREGROUND:
                    if (e.pkg.equals(open)) break;
                    if (open != null) add(out, open, since, e.at, zone, ignored);
                    open = e.pkg;
                    since = e.at;
                    break;
                case BACKGROUND:
                case STOPPED:
                    if (open != null && open.equals(e.pkg)) {
                        add(out, open, since, e.at, zone, ignored);
                        open = null;
                    }
                    break;
                case SCREEN_OFF:
                case KEYGUARD_SHOWN:
                case SHUTDOWN:
                    if (open != null) {
                        add(out, open, since, e.at, zone, ignored);
                        open = null;
                    }
                    break;
                default:
                    break;
            }
        }
        if (open != null) add(out, open, since, end, zone, ignored);
        return out;
    }

    private static void add(Map<LocalDate, Map<String, Long>> out, String pkg, long from, long to, ZoneId zone, Set<String> ignored) {
        if (to <= from || pkg.isEmpty() || ignored != null && ignored.contains(pkg)) return;
        long cursor = from;
        while (cursor < to) {
            LocalDate day = Instant.ofEpochMilli(cursor).atZone(zone).toLocalDate();
            long midnight = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
            long cut = Math.min(to, midnight);
            out.computeIfAbsent(day, d -> new HashMap<>()).merge(pkg, cut - cursor, Long::sum);
            cursor = cut;
        }
    }

    public static long total(Map<String, Long> day) {
        long t = 0;
        if (day != null) for (long v : day.values()) t += v;
        return t;
    }

    public static double hours(long ms) {
        return ms / (double) HOUR_MS;
    }

    /** Roll-up of a set of days: per-app totals and the grand total. */
    public static final class Rollup {
        public final Map<String, Long> perApp = new HashMap<>();
        public long total;
        public int days;
    }

    /** Sums the days in [from, to). */
    public static Rollup rollup(Map<LocalDate, Map<String, Long>> data, LocalDate from, LocalDate to) {
        Rollup r = new Rollup();
        for (Map.Entry<LocalDate, Map<String, Long>> d : data.entrySet()) {
            if (d.getKey().isBefore(from) || !d.getKey().isBefore(to)) continue;
            r.days++;
            for (Map.Entry<String, Long> a : d.getValue().entrySet()) {
                r.perApp.merge(a.getKey(), a.getValue(), Long::sum);
                r.total += a.getValue();
            }
        }
        return r;
    }

    /** Packages by total time, biggest first, at most {@code n}. */
    public static List<String> topApps(Map<String, Long> perApp, int n) {
        List<Map.Entry<String, Long>> es = new ArrayList<>(perApp.entrySet());
        es.sort((a, b) -> {
            int c = Long.compare(b.getValue(), a.getValue());
            return c != 0 ? c : a.getKey().compareTo(b.getKey());
        });
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Long> e : es) {
            if (out.size() >= n) break;
            out.add(e.getKey());
        }
        return out;
    }

    /** One calendar week (Monday first) of the Weekly sheet. */
    public static final class Week {
        public final LocalDate monday;
        public long total;
        public int days;
        public final Map<String, Long> perApp = new HashMap<>();

        Week(LocalDate m) {
            this.monday = m;
        }

        public double perDay() {
            return days == 0 ? 0 : hours(total) / days;
        }
    }

    /** Weeks with data, oldest first. */
    public static List<Week> weekly(Map<LocalDate, Map<String, Long>> data) {
        TreeMap<LocalDate, Week> by = new TreeMap<>();
        for (Map.Entry<LocalDate, Map<String, Long>> d : data.entrySet()) {
            LocalDate monday = d.getKey().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            Week w = by.computeIfAbsent(monday, Week::new);
            w.days++;
            for (Map.Entry<String, Long> a : d.getValue().entrySet()) {
                w.total += a.getValue();
                w.perApp.merge(a.getKey(), a.getValue(), Long::sum);
            }
        }
        return new ArrayList<>(by.values());
    }

    private static String squash(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    /** The package whose label best matches what was said ("insta" is not accepted below 4 letters; "whatsapp" finds WhatsApp), or null. */
    public static String matchApp(String spoken, Map<String, String> labels) {
        String s = squash(spoken);
        if (s.isEmpty() || labels == null) return null;
        String contains = null, starts = null;
        Set<String> seen = new HashSet<>();
        for (Map.Entry<String, String> e : labels.entrySet()) {
            String l = squash(e.getValue());
            if (l.isEmpty() || !seen.add(e.getKey())) continue;
            if (l.equals(s)) return e.getKey();
            if (s.length() >= 4 && l.startsWith(s) && starts == null) starts = e.getKey();
            if (s.length() >= 4 && (l.contains(s) || s.contains(l) && l.length() >= 4) && contains == null) contains = e.getKey();
        }
        return starts != null ? starts : contains;
    }

    // ------------------------------------------------------------------ history store text

    /** days -> text lines "yyyy-mm-dd TAB pkg TAB ms" and "L TAB pkg TAB label". */
    public static String encode(Map<LocalDate, Map<String, Long>> data, Map<String, String> labels) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> l : labels.entrySet()) {
            sb.append("L\t").append(l.getKey()).append('\t').append(l.getValue().replace('\t', ' ').replace('\n', ' ')).append('\n');
        }
        for (Map.Entry<LocalDate, Map<String, Long>> d : data.entrySet()) {
            for (Map.Entry<String, Long> a : d.getValue().entrySet()) {
                if (a.getValue() < 1000) continue;
                sb.append(d.getKey()).append('\t').append(a.getKey()).append('\t').append(a.getValue()).append('\n');
            }
        }
        return sb.toString();
    }

    public static void decode(String text, Map<LocalDate, Map<String, Long>> data, Map<String, String> labels) {
        if (text == null) return;
        for (String line : text.split("\n")) {
            String[] p = line.split("\t", 3);
            if (p.length != 3) continue;
            try {
                if (p[0].equals("L")) labels.put(p[1], p[2]);
                else data.computeIfAbsent(LocalDate.parse(p[0]), k -> new HashMap<>()).put(p[1], Long.parseLong(p[2]));
            } catch (RuntimeException e) {
                // skip a damaged line
            }
        }
    }

    /** New days replace the stored ones (a recomputed day is more complete); days older than {@code keepFrom} are dropped. */
    public static void merge(Map<LocalDate, Map<String, Long>> stored, Map<LocalDate, Map<String, Long>> fresh, LocalDate keepFrom) {
        stored.putAll(fresh);
        stored.keySet().removeIf(d -> d.isBefore(keepFrom));
    }
}
