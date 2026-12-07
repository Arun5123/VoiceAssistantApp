package com.example.voiceassistant.features.routines;

import static com.example.voiceassistant.features.routines.RecurrenceParserTest.IST;
import static com.example.voiceassistant.features.routines.RecurrenceParserTest.NOW;
import static com.example.voiceassistant.features.routines.RecurrenceParserTest.at;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.Calendar;

public class RecurrenceTest {
    @Test
    public void dailyNext() {
        assertEquals(at(2026, Calendar.OCTOBER, 31, 8, 0), Recurrence.daily(8, 0).first(NOW, IST));
        assertEquals(at(2026, Calendar.OCTOBER, 30, 20, 0), Recurrence.daily(20, 0).first(NOW, IST));
    }

    @Test
    public void weeklyNext() {
        // Friday 10:15 -> next Monday 9 AM.
        Recurrence monday = Recurrence.weekly(Recurrence.bit(Calendar.MONDAY), 9, 0);
        assertEquals(at(2026, Calendar.NOVEMBER, 2, 9, 0), monday.first(NOW, IST));
        // Weekdays 7 PM: still today (Friday).
        Recurrence weekdays = Recurrence.weekly(Recurrence.MON_TO_FRI, 19, 0);
        assertEquals(at(2026, Calendar.OCTOBER, 30, 19, 0), weekdays.first(NOW, IST));
        // After Friday's ring: skip the weekend.
        assertEquals(at(2026, Calendar.NOVEMBER, 2, 19, 0),
                weekdays.nextAfter(0, at(2026, Calendar.OCTOBER, 30, 19, 0), IST));
        // Friday 9 AM already passed today -> next week.
        assertEquals(at(2026, Calendar.NOVEMBER, 6, 9, 0),
                Recurrence.weekly(Recurrence.bit(Calendar.FRIDAY), 9, 0).first(NOW, IST));
    }

    @Test
    public void monthlyNextAndShortMonths() {
        assertEquals(at(2026, Calendar.NOVEMBER, 5, 9, 0), Recurrence.monthly(5, 9, 0).first(NOW, IST));
        assertEquals(at(2026, Calendar.OCTOBER, 31, 9, 0), Recurrence.monthly(31, 9, 0).first(NOW, IST));
        // November has 30 days: the 31st rings on the 30th.
        assertEquals(at(2026, Calendar.NOVEMBER, 30, 9, 0),
                Recurrence.monthly(31, 9, 0).nextAfter(0, at(2026, Calendar.OCTOBER, 31, 9, 0), IST));
        assertEquals(at(2027, Calendar.FEBRUARY, 28, 9, 0),
                Recurrence.monthly(30, 9, 0).nextAfter(0, at(2027, Calendar.JANUARY, 30, 9, 0), IST));
    }

    @Test
    public void intervalStaysInWindow() {
        Recurrence every3h = Recurrence.interval(180, -1, -1);
        long first = every3h.first(NOW, IST);
        assertEquals(at(2026, Calendar.OCTOBER, 30, 13, 15), first);
        long t = every3h.nextAfter(first, first, IST);
        assertEquals(at(2026, Calendar.OCTOBER, 30, 16, 15), t);
        t = every3h.nextAfter(t, t, IST);
        assertEquals(at(2026, Calendar.OCTOBER, 30, 19, 15), t);
        // 22:15 is past 10 PM -> 8 AM tomorrow, then every 3 hours from there.
        t = every3h.nextAfter(t, t, IST);
        assertEquals(at(2026, Calendar.OCTOBER, 31, 8, 0), t);
        assertEquals(at(2026, Calendar.OCTOBER, 31, 11, 0), every3h.nextAfter(t, t, IST));
    }

    @Test
    public void intervalLateNightAndStartTime() {
        Recurrence hourly = Recurrence.interval(60, -1, -1);
        assertEquals(at(2026, Calendar.OCTOBER, 31, 8, 0), hourly.first(at(2026, Calendar.OCTOBER, 30, 23, 0), IST));
        assertEquals(at(2026, Calendar.OCTOBER, 30, 22, 0), hourly.first(at(2026, Calendar.OCTOBER, 30, 21, 0), IST));
        Recurrence from9 = Recurrence.interval(120, 9, 0);
        assertEquals(at(2026, Calendar.OCTOBER, 30, 11, 0), from9.first(NOW, IST));
        // After 10 PM the series restarts at the spoken start time, not 8 AM.
        assertEquals(at(2026, Calendar.OCTOBER, 31, 9, 0), from9.first(at(2026, Calendar.OCTOBER, 30, 22, 30), IST));
        assertEquals(at(2026, Calendar.OCTOBER, 31, 9, 0), from9.first(at(2026, Calendar.OCTOBER, 31, 7, 0), IST));
    }

    @Test
    public void intervalAfterLongGapStartsFresh() {
        Recurrence every2h = Recurrence.interval(120, -1, -1);
        long old = at(2026, Calendar.OCTOBER, 20, 10, 0);
        assertEquals(at(2026, Calendar.OCTOBER, 30, 12, 15), every2h.nextAfter(old, NOW, IST));
    }

    @Test
    public void encodeDecode() {
        Recurrence r = Recurrence.weekly(Recurrence.MON_TO_FRI, 19, 30);
        assertEquals(r, Recurrence.decode(r.encode()));
        assertEquals(Recurrence.interval(45, -1, -1), Recurrence.decode(Recurrence.interval(45, -1, -1).encode()));
        assertNull(Recurrence.decode("garbage"));
        assertNull(Recurrence.decode("YEARLY;0;0;0;1;1"));
    }

    @Test
    public void descriptions() {
        assertEquals("every day at 8 AM", Recurrence.daily(8, 0).describe());
        assertEquals("every weekday at 7 PM", Recurrence.weekly(Recurrence.MON_TO_FRI, 19, 0).describe());
        assertEquals("every Monday and Thursday at 9:30 AM",
                Recurrence.weekly(Recurrence.bit(Calendar.MONDAY) | Recurrence.bit(Calendar.THURSDAY), 9, 30).describe());
        assertEquals("on the 5th of every month at 9 AM", Recurrence.monthly(5, 9, 0).describe());
        assertEquals("on the 22nd of every month at 12 PM", Recurrence.monthly(22, 12, 0).describe());
        assertEquals("every 3 hours between 8 AM and 10 PM", Recurrence.interval(180, -1, -1).describe());
        assertEquals("every half an hour between 8 AM and 10 PM", Recurrence.interval(30, -1, -1).describe());
        assertEquals("every day at 8 AM", Recurrence.weekly(Recurrence.ALL_DAYS, 8, 0).describe());
        assertEquals("தினமும் காலை 8 மணிக்கு", Recurrence.daily(8, 0).describeTamil());
        assertEquals("ஒவ்வொரு மாதமும் 5ஆம் தேதி காலை 9 மணிக்கு", Recurrence.monthly(5, 9, 0).describeTamil());
        assertEquals("திங்கள் முதல் வெள்ளி வரை தினமும் இரவு 7 மணிக்கு",
                Recurrence.weekly(Recurrence.MON_TO_FRI, 19, 0).describeTamil());
        assertEquals("காலை 8 மணி முதல் இரவு 10 மணி வரை ஒவ்வொரு 3 மணி நேரத்திற்கும்",
                Recurrence.interval(180, -1, -1).describeTamil());
    }
}
