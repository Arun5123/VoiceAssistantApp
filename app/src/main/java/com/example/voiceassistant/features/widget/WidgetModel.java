package com.example.voiceassistant.features.widget;

import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

/**
 * What the home-screen widget shows, worked out from plain data (no Android calls, so it is unit
 * tested): today's date, the next reminder, today's water and when the widget must redraw itself.
 */
final class WidgetModel {
    /** The daily water goal HealthCoach congratulates at. */
    static final int WATER_GOAL = 8;
    private static final long MINUTE = 60_000L;

    /** A reminder that will ring at {@code at} (one-time or the next ring of a repeating one). */
    static final class Reminder {
        final String text;
        final long at;

        Reminder(String text, long at) {
            this.text = text == null ? "" : text.trim();
            this.at = at;
        }
    }

    String date;
    /** "Today 5:30 PM · 2 more" (2 others that day), or the "Next reminder" label when there is none. */
    String reminderWhen;
    /** "Pay the electricity bill", or "Nothing planned". */
    String reminderText;
    String water;
    /** Wall-clock millis when the widget should redraw (just after the reminder rings, or midnight). */
    long refreshAt;

    /** {@code waterToday}: glasses drunk today (see {@link #waterToday}). */
    static WidgetModel build(List<Reminder> reminders, int waterToday, long now, TimeZone tz, boolean tamil) {
        WidgetModel m = new WidgetModel();
        m.date = WidgetText.date(now, tz, tamil);
        Reminder next = next(reminders, now);
        if (next == null) {
            m.reminderWhen = tamil ? "அடுத்த நினைவூட்டல்" : "Next reminder";
            m.reminderText = tamil ? "எதுவும் இல்லை" : "Nothing planned";
        } else {
            m.reminderWhen = WidgetText.when(next.at, now, tz, tamil) + WidgetText.more(moreSameDay(reminders, next, now, tz), tamil);
            m.reminderText = WidgetText.capitalise(next.text.isEmpty() ? (tamil ? "நினைவூட்டல்" : "Reminder") : next.text);
        }
        m.water = WidgetText.water(waterToday, WATER_GOAL, tamil);
        m.refreshAt = refreshAt(next, now, tz);
        return m;
    }

    /** The earliest reminder still to come, or null. */
    static Reminder next(List<Reminder> all, long now) {
        Reminder best = null;
        if (all == null) return null;
        for (Reminder r : all) {
            if (r == null || r.at < now) continue;
            if (best == null || r.at < best.at) best = r;
        }
        return best;
    }

    /** How many other reminders are still to come on the same day as {@code next}. */
    static int moreSameDay(List<Reminder> all, Reminder next, long now, TimeZone tz) {
        long day = epochDay(next.at, tz);
        int n = 0;
        for (Reminder r : all) {
            if (r != null && r != next && r.at >= now && epochDay(r.at, tz) == day) n++;
        }
        return n;
    }

    /** Glasses drunk today: the stored count only counts when it was stored today. */
    static int waterToday(long storedDay, int glasses, long today) {
        return storedDay == today ? Math.max(0, glasses) : 0;
    }

    /** A minute after the next reminder rings (it is gone by then), or a minute after midnight, whichever is first. */
    static long refreshAt(Reminder next, long now, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        c.add(Calendar.DAY_OF_MONTH, 1);
        long at = c.getTimeInMillis() + MINUTE;
        if (next != null) at = Math.min(at, next.at + MINUTE);
        return Math.max(at, now + MINUTE);
    }

    /** Days since 1970-01-01 in {@code tz}, the same day numbers LocalDate.toEpochDay() gives. */
    static long epochDay(long millis, TimeZone tz) {
        return Math.floorDiv(millis + tz.getOffset(millis), 86_400_000L);
    }
}
