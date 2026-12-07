package com.example.voiceassistant.features.health;

/**
 * Turns raw TYPE_STEP_COUNTER readings (steps since the last reboot) into steps for today.
 *
 * <p>The sensor never resets at midnight and does reset on reboot, so we keep: the day being counted,
 * the counter value at the start of that day ({@code base}), steps carried over from before a
 * reboot ({@code carried}) and the last reading. Readings come from each query, service start and a
 * 00:05 alarm, so the day boundary is approximate.
 */
final class StepLedger {
    /** A day's count that starts later than this (minutes after midnight) is reported as partial. */
    static final int LATE_START_MINUTES = 60;

    long day = -1;        // epoch day being counted, -1 = never read
    long base;            // counter value when this day's count started
    long carried;         // steps counted today before a reboot
    long last = -1;       // last raw reading
    int startMinute;      // minute of the day the count started (0 = from about midnight)
    long prevDay = -1;    // the previous counted day
    long prevTotal = -1;  // steps counted on prevDay

    /** Records a reading taken at {@code minuteOfDay} on {@code epochDay}; returns today's steps so far. */
    long update(long epochDay, int minuteOfDay, long counter) {
        if (counter < 0) return epochDay == day ? today() : 0;
        if (day < 0) {
            // First reading ever: we can only count from now on.
            day = epochDay;
            base = counter;
            carried = 0;
            startMinute = minuteOfDay;
        } else if (epochDay > day) {
            boolean rebooted = counter < last;
            if (epochDay == day + 1) {
                // Steps since the last reading are mostly yesterday's when this is the 00:05 snapshot.
                prevDay = day;
                prevTotal = carried + Math.max(0, (rebooted ? last : counter) - base);
            } else {
                prevDay = epochDay - 1;
                prevTotal = -1; // the phone was not read yesterday
            }
            day = epochDay;
            base = counter;
            carried = 0;
            startMinute = minuteOfDay <= LATE_START_MINUTES ? 0 : minuteOfDay;
        } else if (epochDay == day && counter < last) {
            // Rebooted during the day: the counter restarted at 0.
            carried += Math.max(0, last - base);
            base = 0;
        } else if (epochDay < day) {
            return today(); // clock went backwards: ignore
        }
        last = counter;
        return today();
    }

    long today() {
        if (last < 0) return 0;
        return carried + Math.max(0, last - base);
    }

    /** True when today's count did not start around midnight. */
    boolean partial() {
        return startMinute > LATE_START_MINUTES;
    }

    /** Steps yesterday as far as we know, or -1. */
    long yesterday(long epochDay) {
        if (day == epochDay && prevDay == epochDay - 1) return prevTotal;
        return -1;
    }
}
