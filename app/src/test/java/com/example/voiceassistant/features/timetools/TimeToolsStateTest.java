package com.example.voiceassistant.features.timetools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TimeToolsStateTest {
    private static final long MIN = 60_000L;

    @Test
    public void stopwatchCommands() {
        assertEquals(StopwatchState.Action.START, StopwatchState.parse("start a stopwatch", false));
        assertEquals(StopwatchState.Action.START, StopwatchState.parse("start the stop watch", false));
        assertEquals(StopwatchState.Action.STOP, StopwatchState.parse("stop the stopwatch", true));
        assertEquals(StopwatchState.Action.PAUSE, StopwatchState.parse("pause the stopwatch", true));
        assertEquals(StopwatchState.Action.RESUME, StopwatchState.parse("resume stopwatch", true));
        assertEquals(StopwatchState.Action.RESET, StopwatchState.parse("restart the stopwatch", true));
        assertEquals(StopwatchState.Action.STATUS, StopwatchState.parse("what's the stopwatch at", true));
        assertEquals(StopwatchState.Action.STATUS, StopwatchState.parse("how long has it been", true));
        assertNull(StopwatchState.parse("how long has it been", false));
        assertNull(StopwatchState.parse("how long has it been since diwali", true));
        assertNull(StopwatchState.parse("open the stopwatch app", false));
        assertNull(StopwatchState.parse("what is a stopwatch", false));
        assertNull(StopwatchState.parse("who invented the stopwatch", true));
        assertEquals(StopwatchState.Action.STATUS, StopwatchState.parse("what time is on the stopwatch", true));
        assertNull(StopwatchState.parse("set a timer for 5 minutes", true));
    }

    @Test
    public void stopwatchMaths() {
        StopwatchState s = StopwatchState.idle().start(1_000);
        assertTrue(s.running());
        assertEquals(5_000, s.elapsed(6_000));
        StopwatchState p = s.pause(6_000);
        assertTrue(p.paused());
        assertEquals(5_000, p.elapsed(100_000));
        StopwatchState r = p.resume(10_000);
        assertEquals(7_000, r.elapsed(12_000));
        assertFalse(r.stop().active);
        assertEquals("1 hour, 5 minutes and 3 seconds", SpokenDates.durationEn(3903));
        assertEquals("1 second", SpokenDates.durationEn(1));
        assertEquals("2 minutes", SpokenDates.durationEn(120));
        assertEquals("1 மணி நேரம் 5 நிமிடம் 3 வினாடி", SpokenDates.durationTa(3903));
    }

    @Test
    public void focusCommands() {
        assertEquals(FocusPlan.Action.START, FocusPlan.parse("start a focus session"));
        assertEquals(FocusPlan.Action.START, FocusPlan.parse("start pomodoro"));
        assertEquals(FocusPlan.Action.START, FocusPlan.parse("help me focus"));
        assertEquals(FocusPlan.Action.START, FocusPlan.parse("turn on focus mode"));
        assertEquals(FocusPlan.Action.STOP, FocusPlan.parse("stop focus mode"));
        assertEquals(FocusPlan.Action.STOP, FocusPlan.parse("end the pomodoro"));
        assertEquals(FocusPlan.Action.STATUS, FocusPlan.parse("how much time is left in my focus session"));
        assertNull(FocusPlan.parse("focus the camera"));
        assertNull(FocusPlan.parse("what is focus"));
        assertNull(FocusPlan.parse("set a timer for 25 minutes"));
    }

    @Test
    public void focusLengths() {
        int[] d = FocusPlan.customLengths("start a focus session");
        assertEquals(25, d[0]);
        assertEquals(5, d[1]);
        assertEquals(4, d[2]);
        int[] c = FocusPlan.customLengths("start a 50 minute focus session with a 10 minute break for two rounds");
        assertEquals(50, c[0]);
        assertEquals(10, c[1]);
        assertEquals(2, c[2]);
    }

    @Test
    public void focusPhases() {
        FocusPlan plan = new FocusPlan(0, 25, 5, 4);
        assertEquals(115 * MIN, plan.totalMillis());
        FocusPlan.Phase p = plan.phaseAt(10 * MIN);
        assertEquals(FocusPlan.PhaseKind.FOCUS, p.kind);
        assertEquals(1, p.round);
        assertEquals(25 * MIN, p.endsAt);
        p = plan.phaseAt(26 * MIN);
        assertEquals(FocusPlan.PhaseKind.BREAK, p.kind);
        assertEquals(30 * MIN, p.endsAt);
        p = plan.phaseAt(31 * MIN);
        assertEquals(FocusPlan.PhaseKind.FOCUS, p.kind);
        assertEquals(2, p.round);
        assertEquals(FocusPlan.PhaseKind.DONE, plan.phaseAt(115 * MIN).kind);
        assertEquals(-1, plan.nextBoundary(200 * MIN));
        assertEquals(25 * MIN, plan.nextBoundary(0));
        assertTrue(plan.announcement(25 * MIN + 1000).english.startsWith("Round 1 done"));
        assertTrue(plan.announcement(30 * MIN + 1000).english.startsWith("Break's over. Round 2 of 4"));
        assertTrue(plan.announcement(115 * MIN + 1000).english.contains("All 4 rounds are complete"));
        assertEquals("Round 1 of 4: 15 minutes of focus left.", plan.status(10 * MIN).english);
    }
}
