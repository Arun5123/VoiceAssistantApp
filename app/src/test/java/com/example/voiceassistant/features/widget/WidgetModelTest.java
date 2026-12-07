package com.example.voiceassistant.features.widget;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

/** What the widget shows: the next reminder, today's water and when it redraws. */
public class WidgetModelTest {
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");
    private static final long MIN = 60_000L;

    /** 2026-10-31 (a Saturday) at h:m in India. */
    private static long at(int day, int h, int m) {
        Calendar c = Calendar.getInstance(IST);
        c.clear();
        c.set(2026, Calendar.OCTOBER, 1, h, m, 0);
        c.add(Calendar.DAY_OF_MONTH, day - 1);
        return c.getTimeInMillis();
    }

    private static WidgetModel.Reminder r(String text, long at) {
        return new WidgetModel.Reminder(text, at);
    }

    @Test
    public void picksTheEarliestReminderStillToCome() {
        long now = at(31, 15, 0);
        WidgetModel.Reminder past = r("old one", at(31, 14, 0));
        WidgetModel.Reminder later = r("call amma", at(31, 20, 0));
        WidgetModel.Reminder soon = r("pay the bill", at(31, 17, 30));
        assertSame(soon, WidgetModel.next(Arrays.asList(past, later, soon), now));
        assertNull(WidgetModel.next(Arrays.asList(past), now));
        assertNull(WidgetModel.next(new ArrayList<>(), now));
        assertNull(WidgetModel.next(null, now));
    }

    @Test
    public void countsOthersOnTheSameDay() {
        long now = at(31, 9, 0);
        WidgetModel.Reminder a = r("a", at(31, 10, 0));
        List<WidgetModel.Reminder> all = Arrays.asList(a, r("b", at(31, 18, 0)), r("c", at(31, 23, 59)),
                r("tomorrow", at(32, 0, 30)), r("gone", at(31, 8, 0)));
        assertEquals(2, WidgetModel.moreSameDay(all, a, now, IST));
    }

    @Test
    public void buildsTheWholeWidget() {
        long now = at(31, 15, 0);
        List<WidgetModel.Reminder> all = Arrays.asList(r("pay the electricity bill", at(31, 17, 30)), r("call amma", at(31, 20, 0)));
        WidgetModel m = WidgetModel.build(all, 3, now, IST, false);
        assertEquals("Saturday, 31 October", m.date);
        assertEquals("Today 5:30 PM · 1 more", m.reminderWhen);
        assertEquals("Pay the electricity bill", m.reminderText);
        assertEquals("💧 3 of 8 glasses", m.water);
        assertEquals(at(31, 17, 31), m.refreshAt);
    }

    @Test
    public void nothingPlanned() {
        WidgetModel m = WidgetModel.build(new ArrayList<>(), 0, at(31, 15, 0), IST, false);
        assertEquals("Next reminder", m.reminderWhen);
        assertEquals("Nothing planned", m.reminderText);
        assertEquals("💧 0 of 8 glasses", m.water);
        // redraw just after midnight for the new date and water count
        assertEquals(at(32, 0, 1), m.refreshAt);
    }

    @Test
    public void tamilWidget() {
        long now = at(31, 15, 0);
        WidgetModel m = WidgetModel.build(Arrays.asList(r("மருந்து", at(32, 8, 0))), 9, now, IST, true);
        assertEquals("சனி, 31 அக்டோபர்", m.date);
        assertEquals("நாளை காலை 8", m.reminderWhen);
        assertEquals("மருந்து", m.reminderText);
        assertEquals("💧 9 குவளை · இலக்கு எட்டியது!", m.water);
        assertEquals("எதுவும் இல்லை", WidgetModel.build(null, 0, now, IST, true).reminderText);
    }

    @Test
    public void emptyReminderTextStillSaysSomething() {
        long now = at(31, 15, 0);
        assertEquals("Reminder", WidgetModel.build(Arrays.asList(r(null, at(31, 16, 0))), 0, now, IST, false).reminderText);
    }

    @Test
    public void waterOnlyCountsWhenStoredToday() {
        assertEquals(4, WidgetModel.waterToday(20_392, 4, 20_392));
        assertEquals(0, WidgetModel.waterToday(20_391, 4, 20_392));
        assertEquals(0, WidgetModel.waterToday(-1, 0, 20_392));
        assertEquals(0, WidgetModel.waterToday(20_392, -2, 20_392));
    }

    @Test
    public void refreshesAfterTheReminderOrMidnightButNeverInThePast() {
        long now = at(31, 23, 0);
        assertEquals(at(32, 0, 1), WidgetModel.refreshAt(r("x", at(32, 9, 0)), now, IST));
        assertEquals(at(31, 23, 31), WidgetModel.refreshAt(r("x", at(31, 23, 30)), now, IST));
        assertEquals(now + MIN, WidgetModel.refreshAt(r("x", now - 5 * MIN), now, IST));
    }

    @Test
    public void epochDayMatchesLocalDate() {
        long noon = at(31, 12, 0);
        assertEquals(java.time.LocalDate.of(2026, 10, 31).toEpochDay(), WidgetModel.epochDay(noon, IST));
        // 1 AM in India is still the previous day in UTC, but it's the 31st here
        assertEquals(java.time.LocalDate.of(2026, 10, 31).toEpochDay(), WidgetModel.epochDay(at(31, 1, 0), IST));
    }
}
