package com.example.voiceassistant.features.trader;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * When the trader features wake the phone. Pure Java, all times India time. One alarm serves
 * everything: nothing is booked while there are no price alerts and both briefs are off, and no
 * wake-up ever falls outside a trading day's market hours (plus the few minutes for the closing note).
 */
public final class MarketSchedule {
    private MarketSchedule() {}

    /** Minutes between two price-alert checks. */
    public static final int TICK_MINUTES = 10;
    /** The first check, five minutes into the session, so there is a traded price to look at. */
    static final LocalTime FIRST_TICK = LocalTime.of(9, 20);
    /** The opening note goes out with the first check. */
    public static final LocalTime OPEN_BRIEF = FIRST_TICK;
    /** The closing note, once closing prices have settled. */
    public static final LocalTime CLOSE_BRIEF = LocalTime.of(15, 35);
    /** A note that could not go out on time is still worth sending this long after. */
    static final int BRIEF_GRACE_MINUTES = 60;

    /** What a wake-up should do. */
    public static final class Due {
        public final boolean alerts, openBrief, closeBrief;

        Due(boolean alerts, boolean openBrief, boolean closeBrief) {
            this.alerts = alerts;
            this.openBrief = openBrief;
            this.closeBrief = closeBrief;
        }

        public boolean nothing() {
            return !alerts && !openBrief && !closeBrief;
        }
    }

    /**
     * @param hasAlerts     there is at least one price alert
     * @param openOn        the opening note is switched on; {@code lastOpen} is the day it last went out (may be null)
     * @param closeOn       likewise for the closing note
     */
    public static Due due(LocalDateTime now, NseCalendar cal, boolean hasAlerts, boolean openOn, LocalDate lastOpen,
                          boolean closeOn, LocalDate lastClose) {
        LocalDate day = now.toLocalDate();
        if (!cal.isTradingDay(day)) return new Due(false, false, false);
        LocalTime t = now.toLocalTime();
        boolean alerts = hasAlerts && !t.isBefore(FIRST_TICK) && !t.isAfter(NseCalendar.CLOSE.plusMinutes(4));
        boolean open = openOn && !day.equals(lastOpen) && !t.isBefore(OPEN_BRIEF) && t.isBefore(OPEN_BRIEF.plusMinutes(BRIEF_GRACE_MINUTES));
        boolean close = closeOn && !day.equals(lastClose) && !t.isBefore(CLOSE_BRIEF) && t.isBefore(CLOSE_BRIEF.plusMinutes(BRIEF_GRACE_MINUTES));
        return new Due(alerts, open, close);
    }

    /** The next moment to wake at, strictly after {@code now}; null when nothing is switched on. */
    public static LocalDateTime next(LocalDateTime now, NseCalendar cal, boolean hasAlerts, boolean openOn, boolean closeOn) {
        if (!hasAlerts && !openOn && !closeOn) return null;
        LocalDate day = now.toLocalDate();
        for (int i = 0; i < 40; i++, day = day.plusDays(1)) {
            if (!cal.isTradingDay(day)) continue;
            LocalDateTime best = null;
            if (openOn) best = earlier(best, after(now, day.atTime(OPEN_BRIEF)));
            if (closeOn) best = earlier(best, after(now, day.atTime(CLOSE_BRIEF)));
            if (hasAlerts) best = earlier(best, nextTick(now, day));
            if (best != null) return best;
        }
        return null;
    }

    /** The first ten-minute mark of {@code day}'s session that is after {@code now}; null when the session is over. */
    static LocalDateTime nextTick(LocalDateTime now, LocalDate day) {
        LocalDateTime first = day.atTime(FIRST_TICK);
        if (now.isBefore(first)) return first;
        long minutes = java.time.Duration.between(first, now).toMinutes();
        LocalDateTime t = first.plusMinutes((minutes / TICK_MINUTES + 1) * TICK_MINUTES);
        return t.toLocalTime().isAfter(NseCalendar.CLOSE) || !t.toLocalDate().equals(day) ? null : t;
    }

    private static LocalDateTime after(LocalDateTime now, LocalDateTime t) {
        return t.isAfter(now) ? t : null;
    }

    private static LocalDateTime earlier(LocalDateTime a, LocalDateTime b) {
        if (a == null) return b;
        if (b == null) return a;
        return b.isBefore(a) ? b : a;
    }
}
