package com.example.voiceassistant.features.health;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Late-night phone use from screen sessions (pure Java). A night belongs to the evening it starts
 * on; it runs from the user's bedtime (11:30 PM unless they said otherwise; a bedtime after
 * midnight counts on the next day) to 5 AM. Jarvis can't see sleep itself, only the phone: the
 * last app closed after bedtime is "you were on your phone till 1:40 AM".
 */
final class SleepMath {
    private SleepMath() {}

    /** Default bedtime when the user hasn't said one ("my bedtime is 11"). */
    static final int DEFAULT_BED_HOUR = 23;
    static final int DEFAULT_BED_MINUTE = 30;
    /** Night windows end at 5 AM. */
    static final int NIGHT_END_HOUR = 5;
    /** Use within this long after bedtime, or less than {@link #MIN_LATE_MS} in total, isn't "late". */
    static final long GRACE_MS = 15 * 60_000L;
    static final long MIN_LATE_MS = 5 * 60_000L;
    /** A glance at a notification or the clock (under this) doesn't move "last use". */
    static final long GLANCE_MS = 30_000L;
    /** The morning check only speaks up when last use was at least this long after bedtime. */
    static final long MORNING_MS = 30 * 60_000L;
    /** Sessions are read from this long before bedtime, so an app opened at 11 and used past bedtime counts. */
    static final long LOOK_BACK_MS = 3 * 3600_000L;

    static final class Night {
        final LocalDate evening;
        final long bedAt;
        final long end;
        /** Milliseconds on the phone after bedtime. */
        long afterBedMs;
        /** When the phone was last used after bedtime, or -1. */
        long lastUse = -1;
        /** The app used most after bedtime, or null. */
        String topApp;
        long topAppMs;

        Night(LocalDate evening, long bedAt, long end) {
            this.evening = evening;
            this.bedAt = bedAt;
            this.end = end;
        }

        boolean late() {
            return lastUse > bedAt + GRACE_MS && afterBedMs >= MIN_LATE_MS;
        }

        /** Minutes from bedtime to last use (0 when not late). */
        long minutesLate() {
            return late() ? (lastUse - bedAt) / 60_000L : 0;
        }
    }

    /** Bedtime on the night that starts on {@code evening}: a time before noon is after midnight, on the next day. */
    static long bedAt(LocalDate evening, int hour, int minute, ZoneId zone) {
        LocalDate day = hour < 12 ? evening.plusDays(1) : evening;
        return day.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli();
    }

    /** End of that night's window: 5 AM the next day (6 hours after a very late bedtime). */
    static long nightEnd(LocalDate evening, long bedAt, ZoneId zone) {
        long end = evening.plusDays(1).atTime(NIGHT_END_HOUR, 0).atZone(zone).toInstant().toEpochMilli();
        return Math.max(end, bedAt + 6 * 3600_000L);
    }

    /** The evening of "last night": yesterday's (before 5 AM that night is still going on). */
    static LocalDate lastEvening(LocalDateTime now) {
        return now.toLocalDate().minusDays(1);
    }

    /**
     * The night starting on {@code evening} from sessions (already without launcher / system UI /
     * Jarvis). Sessions are clipped to the window and to {@code now}.
     */
    static Night night(List<ScreenTimeMath.Session> sessions, LocalDate evening, int bedHour, int bedMinute, ZoneId zone, long now) {
        long bed = bedAt(evening, bedHour, bedMinute, zone);
        Night n = new Night(evening, bed, Math.min(nightEnd(evening, bed, zone), Math.max(bed, now)));
        Map<String, Long> perApp = new HashMap<>();
        for (ScreenTimeMath.Session s : sessions) {
            long from = Math.max(s.from, n.bedAt);
            long to = Math.min(s.to, n.end);
            if (to <= from) continue;
            n.afterBedMs += to - from;
            perApp.merge(s.pkg, to - from, Long::sum);
            if (to - from >= GLANCE_MS && to > n.lastUse) n.lastUse = to;
        }
        for (Map.Entry<String, Long> e : perApp.entrySet()) {
            if (e.getValue() > n.topAppMs) {
                n.topAppMs = e.getValue();
                n.topApp = e.getKey();
            }
        }
        return n;
    }

    /** The last {@code count} nights, most recent first (last night = yesterday's evening). */
    static List<Night> nights(List<ScreenTimeMath.Session> sessions, LocalDateTime now, int count, int bedHour, int bedMinute, ZoneId zone) {
        List<Night> out = new ArrayList<>();
        long nowMs = now.atZone(zone).toInstant().toEpochMilli();
        LocalDate last = lastEvening(now);
        for (int i = 0; i < count; i++) out.add(night(sessions, last.minusDays(i), bedHour, bedMinute, zone, nowMs));
        return out;
    }

    /** Where to start reading usage events for these nights. */
    static long queryStart(LocalDateTime now, int count, int bedHour, int bedMinute, ZoneId zone) {
        LocalDate first = lastEvening(now).minusDays(count - 1);
        return bedAt(first, bedHour, bedMinute, zone) - LOOK_BACK_MS;
    }

    /** A week of nights in a few numbers. */
    static final class Week {
        int nights;
        int lateNights;
        /** Average minutes past bedtime on the late nights. */
        long avgMinutesLate;
        Night latest;
        String topApp;
    }

    static Week week(Collection<Night> nights) {
        Week w = new Week();
        long sumLate = 0;
        Map<String, Long> apps = new HashMap<>();
        for (Night n : nights) {
            w.nights++;
            if (!n.late()) continue;
            w.lateNights++;
            sumLate += n.minutesLate();
            if (w.latest == null || n.minutesLate() > w.latest.minutesLate()) w.latest = n;
            if (n.topApp != null) apps.merge(n.topApp, n.topAppMs, Long::sum);
        }
        w.avgMinutesLate = w.lateNights == 0 ? 0 : sumLate / w.lateNights;
        long best = 0;
        for (Map.Entry<String, Long> e : apps.entrySet()) {
            if (e.getValue() > best) {
                best = e.getValue();
                w.topApp = e.getKey();
            }
        }
        return w;
    }

    /** Hour and minute of a moment, local time. */
    static int[] clock(long millis, ZoneId zone) {
        LocalDateTime t = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone);
        return new int[]{t.getHour(), t.getMinute()};
    }

    /** {hour, minute} {@code minutes} after {hour, minute}, wrapping past midnight. */
    static int[] plusMinutes(int hour, int minute, long minutes) {
        long total = ((hour * 60L + minute + minutes) % 1440 + 1440) % 1440;
        return new int[]{(int) (total / 60), (int) (total % 60)};
    }

    /** The default wind-down time: half an hour before bedtime. */
    static int[] windDownFor(int bedHour, int bedMinute) {
        return plusMinutes(bedHour, bedMinute, -30);
    }
}
