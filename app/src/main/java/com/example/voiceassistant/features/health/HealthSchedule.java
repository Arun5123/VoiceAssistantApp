package com.example.voiceassistant.features.health;

import java.time.LocalDateTime;
import java.time.LocalTime;

/** When the next water, eye-break, bedtime and step-snapshot alarms should fire. */
final class HealthSchedule {
    private HealthSchedule() {}

    /** Water reminders only between 8 AM and 9 PM. */
    static final LocalTime WATER_START = LocalTime.of(8, 0);
    static final LocalTime WATER_END = LocalTime.of(21, 0);
    static final LocalTime STEP_SNAPSHOT = LocalTime.of(0, 5);

    /**
     * Next water reminder: {@code intervalMinutes} after {@code from}, moved to 8 AM when that falls
     * before the window and to 8 AM tomorrow when it falls after 9 PM.
     */
    static LocalDateTime nextWater(LocalDateTime from, int intervalMinutes) {
        LocalDateTime next = from.plusMinutes(Math.max(1, intervalMinutes)).withSecond(0).withNano(0);
        LocalDateTime start = next.toLocalDate().atTime(WATER_START);
        LocalDateTime end = next.toLocalDate().atTime(WATER_END);
        if (next.isBefore(start)) return start;
        if (next.isAfter(end)) return start.plusDays(1);
        return next;
    }

    /** True when a (possibly late) water alarm still falls inside the reminder window. */
    static boolean inWaterWindow(LocalTime t) {
        return !t.isBefore(WATER_START) && !t.isAfter(WATER_END.plusMinutes(15));
    }

    /** Next eye break, or null when it would come after {@code until}. */
    static LocalDateTime nextEyeBreak(LocalDateTime from, int intervalMinutes, LocalDateTime until) {
        LocalDateTime next = from.plusMinutes(Math.max(1, intervalMinutes));
        return next.isAfter(until.plusMinutes(1)) ? null : next;
    }

    /** Next occurrence of {@code hour:minute} strictly after {@code now}. */
    static LocalDateTime nextDaily(LocalDateTime now, int hour, int minute) {
        LocalDateTime at = now.toLocalDate().atTime(hour, minute);
        return at.isAfter(now) ? at : at.plusDays(1);
    }
}
