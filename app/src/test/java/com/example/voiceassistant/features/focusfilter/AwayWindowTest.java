package com.example.voiceassistant.features.focusfilter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class AwayWindowTest {
    private static final long H = 3_600_000L, MIN = 60_000L;
    private static final long NOW = 100 * H;

    private static AwayWindow.Period p(String k, long start, long end) {
        return new AwayWindow.Period(k, start, end);
    }

    @Test
    public void latestStretchWins() {
        List<AwayWindow.Period> l = new ArrayList<>();
        l.add(p(AwayWindow.DRIVING, NOW - 5 * H, NOW - 4 * H));
        l.add(p(AwayWindow.MEETING, NOW - 2 * H, NOW - H));
        assertEquals(NOW - 2 * H, AwayWindow.pick(l, AwayWindow.HINT_ANY, NOW).start);
    }

    @Test
    public void shortScreenOffDoesNotCount() {
        List<AwayWindow.Period> l = new ArrayList<>();
        l.add(p(AwayWindow.DRIVING, NOW - 5 * H, NOW - 4 * H));
        l.add(p(AwayWindow.SCREEN_OFF, NOW - 20 * MIN, NOW - 5 * MIN));
        assertEquals(AwayWindow.DRIVING, AwayWindow.pick(l, AwayWindow.HINT_ANY, NOW).kind);
        l.add(p(AwayWindow.SCREEN_OFF, NOW - 50 * MIN, 0)); // still off: hands-free
        assertEquals(AwayWindow.SCREEN_OFF, AwayWindow.pick(l, AwayWindow.HINT_ANY, NOW).kind);
    }

    @Test
    public void hintNarrowsIt() {
        List<AwayWindow.Period> l = new ArrayList<>();
        l.add(p(AwayWindow.DRIVING, NOW - 5 * H, NOW - 4 * H));
        l.add(p(AwayWindow.MEETING, NOW - 2 * H, NOW - H));
        l.add(p(AwayWindow.SCREEN_OFF, NOW - 12 * H, NOW - 5 * H));
        assertEquals(AwayWindow.DRIVING, AwayWindow.pick(l, AwayWindow.HINT_DRIVING, NOW).kind);
        assertEquals(AwayWindow.MEETING, AwayWindow.pick(l, AwayWindow.HINT_MEETING, NOW).kind);
        assertEquals(NOW - 12 * H, AwayWindow.pick(l, AwayWindow.HINT_SLEEP, NOW).start);
    }

    @Test
    public void oldNewsFallsBackToToday() {
        List<AwayWindow.Period> l = new ArrayList<>();
        l.add(p(AwayWindow.MEETING, NOW - 30 * H, NOW - 29 * H));
        assertNull(AwayWindow.pick(l, AwayWindow.HINT_ANY, NOW));
        assertNull(AwayWindow.pick(new ArrayList<>(), AwayWindow.HINT_ANY, NOW));
        // but "while I was driving" still finds yesterday's drive
        l.add(p(AwayWindow.DRIVING, NOW - 20 * H, NOW - 19 * H));
        assertEquals(AwayWindow.DRIVING, AwayWindow.pick(l, AwayWindow.HINT_DRIVING, NOW).kind);
    }

    @Test
    public void hints() {
        assertEquals(AwayWindow.HINT_DRIVING, AwayWindow.hintOf("what happened while i was driving"));
        assertEquals(AwayWindow.HINT_MEETING, AwayWindow.hintOf("what did i miss while i was in the meeting"));
        assertEquals(AwayWindow.HINT_SLEEP, AwayWindow.hintOf("what happened while i was asleep"));
        assertEquals(AwayWindow.HINT_SLEEP, AwayWindow.hintOf("what did i miss while i was having a nap"));
        assertEquals(AwayWindow.HINT_ANY, AwayWindow.hintOf("what did i miss"));
    }
}
