package com.example.voiceassistant.features.health;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.health.HealthCommands.Cmd;
import com.example.voiceassistant.features.health.HealthCommands.Kind;

import org.junit.Test;

/** Parsing of the sleep coach, screen-time week and step goal commands. */
public class CoachCommandsTest {
    private static Kind kind(String s) {
        Cmd c = HealthCommands.parse(s);
        return c == null ? null : c.kind;
    }

    @Test
    public void sleepReport() {
        Cmd c = HealthCommands.parse("how did i sleep");
        assertEquals(Kind.SLEEP_REPORT, c.kind);
        assertTrue(c.aboutSleep);
        assertFalse(c.week);
        assertEquals(Kind.SLEEP_REPORT, kind("how did i sleep last night"));
        assertEquals(Kind.SLEEP_REPORT, kind("what time did i go to bed"));
        assertEquals(Kind.SLEEP_REPORT, kind("my sleep report"));
        Cmd w = HealthCommands.parse("how late was i on my phone this week");
        assertEquals(Kind.SLEEP_REPORT, w.kind);
        assertTrue(w.week);
        assertFalse(w.aboutSleep);
        assertTrue(HealthCommands.parse("how has my sleep been lately").week);
        assertTrue(HealthCommands.isEarly(Kind.SLEEP_REPORT));
    }

    @Test
    public void bedtimeAndWindDown() {
        Cmd b = HealthCommands.parse("my bedtime is 11");
        assertEquals(Kind.BEDTIME_SET, b.kind);
        assertArrayEquals(new int[]{23, 0}, b.clock);
        assertArrayEquals(new int[]{22, 30}, HealthCommands.parse("i usually go to bed at 10:30 pm").clock);
        assertArrayEquals(new int[]{0, 0}, HealthCommands.parse("my bedtime is midnight").clock);

        Cmd w = HealthCommands.parse("remind me to wind down at 11");
        assertEquals(Kind.WIND_DOWN_ON, w.kind);
        assertArrayEquals(new int[]{23, 0}, w.clock);
        Cmd d = HealthCommands.parse("set a wind down reminder");
        assertEquals(Kind.WIND_DOWN_ON, d.kind);
        assertNull(d.clock);
        assertEquals(Kind.WIND_DOWN_OFF, kind("stop the wind down reminder"));
        assertEquals(Kind.SLEEP_COACH_OFF, kind("turn off the sleep coach"));
        assertEquals(Kind.SLEEP_COACH_ON, kind("turn on the sleep coach"));
        // The plain bedtime reminder is unchanged.
        assertEquals(Kind.BEDTIME_ON, kind("remind me to sleep at 11 pm"));
    }

    @Test
    public void screenTimeWeek() {
        Cmd t = HealthCommands.parse("how much screen time today");
        assertEquals(Kind.SCREEN_TIME, t.kind);
        assertFalse(t.week);
        Cmd w = HealthCommands.parse("how much screen time this week");
        assertEquals(Kind.SCREEN_TIME, w.kind);
        assertTrue(w.week);
        assertNull(w.app);
        Cmd y = HealthCommands.parse("screen time yesterday");
        assertTrue(y.yesterday);
        assertFalse(y.week);
    }

    @Test
    public void stepGoal() {
        Cmd g = HealthCommands.parse("set my step goal to 8000");
        assertEquals(Kind.STEP_GOAL_SET, g.kind);
        assertEquals(8000, g.goal);
        assertEquals(10000, HealthCommands.parse("set my daily step goal to 10k").goal);
        assertEquals(6000, HealthCommands.parse("i want to walk 6000 steps a day").goal);
        assertEquals(-1, HealthCommands.parse("set a step goal").goal);
        assertEquals(0, HealthCommands.parse("remove my step goal").goal);
        assertEquals(Kind.STEP_GOAL_ASK, kind("what's my step goal"));
        assertEquals(Kind.STEP_NUDGE_OFF, kind("stop step reminders"));
        assertEquals(Kind.STEP_NUDGE_ON, kind("turn on walk reminders"));
        assertEquals(Kind.STEPS_WEEK, kind("how many steps this week"));
        assertEquals(Kind.STEPS_WEEK, kind("weekly step summary"));
        // Today's count and general questions keep their old meaning.
        assertEquals(Kind.STEPS, kind("how many steps today"));
        assertNull(kind("how many steps are in a mile"));
        assertNotEquals(Kind.STEP_GOAL_SET, kind("what are the steps to set a goal"));
    }
}
