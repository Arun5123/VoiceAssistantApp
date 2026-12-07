package com.example.voiceassistant.features.schedmsg;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;

public class SchedWhenTest {
    /** Tuesday 10 Nov 2026, 2:07 PM, phone's time zone. */
    private static long now() {
        Calendar c = Calendar.getInstance();
        c.set(2026, Calendar.NOVEMBER, 10, 14, 7, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private static Calendar cal(long at) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(at);
        return c;
    }

    @Test
    public void inDaysKeepsDaytimeClock() {
        Calendar c = cal(SchedWhen.resolve("in 3 days", now()));
        assertEquals(13, c.get(Calendar.DAY_OF_MONTH));
        assertEquals(14, c.get(Calendar.HOUR_OF_DAY));
        assertEquals(10, c.get(Calendar.MINUTE));
    }

    @Test
    public void tomorrowAtNine() {
        Calendar c = cal(SchedWhen.resolve("tomorrow at 9", now()));
        assertEquals(11, c.get(Calendar.DAY_OF_MONTH));
        assertEquals(9, c.get(Calendar.HOUR_OF_DAY));
    }

    @Test
    public void weekdayDefaultsToTen() {
        Calendar c = cal(SchedWhen.resolve("on friday", now()));
        assertEquals(Calendar.FRIDAY, c.get(Calendar.DAY_OF_WEEK));
        assertEquals(13, c.get(Calendar.DAY_OF_MONTH));
        assertEquals(10, c.get(Calendar.HOUR_OF_DAY));
    }

    @Test
    public void partsOfDay() {
        assertEquals(18, cal(SchedWhen.resolve("tomorrow evening", now())).get(Calendar.HOUR_OF_DAY));
        Calendar t = cal(SchedWhen.resolve("tonight", now()));
        assertEquals(10, t.get(Calendar.DAY_OF_MONTH));
        assertEquals(20, t.get(Calendar.HOUR_OF_DAY));
    }

    @Test
    public void hoursAndClock() {
        assertEquals(now() + 2 * 3_600_000L, SchedWhen.resolve("in 2 hours", now()));
        Calendar c = cal(SchedWhen.resolve("at 6 pm", now()));
        assertEquals(10, c.get(Calendar.DAY_OF_MONTH));
        assertEquals(18, c.get(Calendar.HOUR_OF_DAY));
    }

    @Test
    public void nextWeekAndNothing() {
        Calendar c = cal(SchedWhen.resolve("next week", now()));
        assertEquals(17, c.get(Calendar.DAY_OF_MONTH));
        assertEquals(-1, SchedWhen.resolve("whenever", now()));
        assertEquals(-1, SchedWhen.resolve("", now()));
        assertTrue(SchedWhen.resolve("in a couple of days", now()) > now());
    }
}
