package com.example.voiceassistant.features.tamil;

import java.time.DayOfWeek;

/**
 * Rahu kalam, Yamagandam, Kuligai and Abhijit muhurtham for one day.
 *
 * The daytime (sunrise to sunset) is split into eight equal parts and each weekday gives one part to
 * each period. Part numbers, counted from sunrise (verified 30 Oct 2026 against jathaka.com
 * "Rahu Kalam and Yamagandam, explained simply" and the fixed 6 AM-6 PM charts on panchangam.com and
 * prokerala.com, e.g. Sunday Rahu 4:30-6 PM, Monday Rahu 7:30-9 AM; and against that day's Bengaluru
 * timings, Friday Rahu 10:36-12:03, Yama 2:59-4:26, Gulika 7:40-9:08):
 *
 * <pre>
 *            Sun Mon Tue Wed Thu Fri Sat
 *   Rahu      8   2   7   5   6   4   3
 *   Yama      5   4   3   2   1   7   6
 *   Kuligai   7   6   5   4   3   2   1
 * </pre>
 *
 * Abhijit muhurtham is the 8th of the 15 daytime muhurthams (the one around local noon). Drik
 * Panchang and most Tamil almanacs do not count it on Wednesdays.
 */
public final class Panchang {
    private Panchang() {}

    public enum Kind { RAHU, YAMA, KULIGAI, ABHIJIT }

    /** A window of time in epoch milliseconds. */
    public static final class Window {
        public final Kind kind;
        public final long start;
        public final long end;

        Window(Kind kind, long start, long end) {
            this.kind = kind;
            this.start = start;
            this.end = end;
        }

        public boolean contains(long t) {
            return t >= start && t < end;
        }
    }

    // Indexed by DayOfWeek.getValue() % 7 (Sunday = 0).
    private static final int[] RAHU = {8, 2, 7, 5, 6, 4, 3};
    private static final int[] YAMA = {5, 4, 3, 2, 1, 7, 6};
    private static final int[] KULIGAI = {7, 6, 5, 4, 3, 2, 1};

    /** The 1-based eighth of the day for the period, or 0 for Abhijit. */
    public static int part(Kind kind, DayOfWeek day) {
        int i = day.getValue() % 7;
        switch (kind) {
            case RAHU: return RAHU[i];
            case YAMA: return YAMA[i];
            case KULIGAI: return KULIGAI[i];
            default: return 0;
        }
    }

    /** The window for this day, or null for Abhijit on Wednesday. */
    public static Window window(Kind kind, DayOfWeek day, long sunrise, long sunset) {
        long length = sunset - sunrise;
        if (kind == Kind.ABHIJIT) {
            if (day == DayOfWeek.WEDNESDAY) return null;
            return new Window(kind, sunrise + Math.round(length * 7 / 15.0), sunrise + Math.round(length * 8 / 15.0));
        }
        int p = part(kind, day);
        return new Window(kind, sunrise + Math.round(length * (p - 1) / 8.0), sunrise + Math.round(length * p / 8.0));
    }
}
