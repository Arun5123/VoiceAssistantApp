package com.example.voiceassistant.features.health;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Pure analysis behind the sleep coach (late-night phone use) and the step goal. */
public class SleepAndStepsMathTest {
    private static final ZoneId Z = ZoneOffset.UTC;
    private static final LocalDate EVE = LocalDate.of(2026, 11, 9); // a Monday

    private static long at(LocalDate d, int h, int m) {
        return d.atTime(h, m).atZone(Z).toInstant().toEpochMilli();
    }

    private static ScreenTimeMath.Session s(String pkg, long from, long to) {
        return new ScreenTimeMath.Session(pkg, from, to);
    }

    private static final Map<String, String> LABELS = new HashMap<>();

    static {
        LABELS.put("com.instagram.android", "Instagram");
        LABELS.put("com.whatsapp", "WhatsApp");
        LABELS.put("com.android.something", "com.android.something");
    }

    @Test
    public void lateNightFoundWithTopApp() {
        LocalDate next = EVE.plusDays(1);
        List<ScreenTimeMath.Session> sessions = new ArrayList<>();
        sessions.add(s("com.whatsapp", at(EVE, 22, 0), at(EVE, 22, 30)));           // before bedtime
        sessions.add(s("com.instagram.android", at(EVE, 23, 0), at(next, 1, 10)));   // across bedtime
        sessions.add(s("com.whatsapp", at(next, 1, 20), at(next, 1, 40)));
        sessions.add(s("com.whatsapp", at(next, 3, 0), at(next, 3, 0) + 10_000));   // a glance at the clock
        long now = at(next, 8, 35);
        SleepMath.Night n = SleepMath.night(sessions, EVE, 23, 30, Z, now);
        assertTrue(n.late());
        assertEquals(at(next, 1, 40), n.lastUse);
        assertEquals("com.instagram.android", n.topApp);
        assertEquals(130, n.minutesLate());
        String text = SleepText.lastNight(n, LABELS, 23, 30, Z, false);
        assertTrue(text, text.startsWith("You were on your phone till 1:40"));
        assertTrue(text, text.contains("mostly Instagram"));
        assertTrue(text, text.contains("bedtime"));
    }

    @Test
    public void onTimeNightIsNotLate() {
        List<ScreenTimeMath.Session> sessions = Collections.singletonList(
                s("com.instagram.android", at(EVE, 22, 0), at(EVE, 23, 35))); // 5 min past, within the grace
        SleepMath.Night n = SleepMath.night(sessions, EVE, 23, 30, Z, at(EVE.plusDays(1), 8, 0));
        assertFalse(n.late());
        assertEquals(0, n.minutesLate());
        assertTrue(SleepText.lastNight(n, LABELS, 23, 30, Z, false).contains("off your phone"));
    }

    @Test
    public void bedtimeAfterMidnightIsNextDay() {
        assertEquals(at(EVE.plusDays(1), 0, 30), SleepMath.bedAt(EVE, 0, 30, Z));
        assertEquals(at(EVE, 23, 0), SleepMath.bedAt(EVE, 23, 0, Z));
        assertEquals(EVE, SleepMath.lastEvening(LocalDateTime.of(2026, 11, 10, 8, 35)));
        assertArrayEquals(new int[]{23, 0}, SleepMath.windDownFor(23, 30));
        assertArrayEquals(new int[]{23, 30}, SleepMath.windDownFor(0, 0));
        assertArrayEquals(new int[]{1, 10}, SleepMath.plusMinutes(23, 30, 100));
    }

    @Test
    public void weekPattern() {
        LocalDateTime now = LocalDateTime.of(2026, 11, 10, 9, 0);
        List<ScreenTimeMath.Session> sessions = new ArrayList<>();
        // Late on three of the last seven nights: 00:30, 01:30 (latest, Saturday 7th) and 00:30.
        sessions.add(s("com.instagram.android", at(LocalDate.of(2026, 11, 9), 23, 40), at(LocalDate.of(2026, 11, 10), 0, 30)));
        sessions.add(s("com.instagram.android", at(LocalDate.of(2026, 11, 7), 23, 40), at(LocalDate.of(2026, 11, 8), 1, 30)));
        sessions.add(s("com.whatsapp", at(LocalDate.of(2026, 11, 5), 23, 40), at(LocalDate.of(2026, 11, 6), 0, 30)));
        List<SleepMath.Night> nights = SleepMath.nights(sessions, now, 7, 23, 30, Z);
        assertEquals(7, nights.size());
        assertEquals(LocalDate.of(2026, 11, 9), nights.get(0).evening);
        SleepMath.Week w = SleepMath.week(nights);
        assertEquals(3, w.lateNights);
        assertEquals(LocalDate.of(2026, 11, 7), w.latest.evening);
        assertEquals("com.instagram.android", w.topApp);
        String text = SleepText.week(w, LABELS, 23, 30, Z, false);
        assertTrue(text, text.contains("3 nights"));
        assertTrue(text, text.contains("Saturday"));
        assertTrue(text, text.contains("Instagram"));
        assertTrue(SleepMath.queryStart(now, 7, 23, 30, Z) < at(LocalDate.of(2026, 11, 3), 23, 30));
    }

    @Test
    public void systemPackagesAreNotNamed() {
        assertNull(SleepText.label("com.android.something", LABELS));
        assertEquals("WhatsApp", SleepText.label("com.whatsapp", LABELS));
        assertTrue(SleepText.windOffer(23, 0, false).contains("wind-down reminder at 11"));
    }

    @Test
    public void stepGoalParsing() {
        assertEquals(8000, StepGoal.parseGoal("set my step goal to 8000"));
        assertEquals(8000, StepGoal.parseGoal("8,000"));
        assertEquals(10000, StepGoal.parseGoal("10k"));
        assertEquals(7500, StepGoal.parseGoal("7.5 thousand"));
        assertEquals(-1, StepGoal.parseGoal("lots"));
        assertEquals(null, CoachActions.goalProblem(8000, false));
        assertTrue(CoachActions.goalProblem(80, false) != null);
        assertTrue(CoachActions.goalSetText(8000, false).contains("8,000"));
    }

    @Test
    public void eveningNudge() {
        assertTrue(StepGoal.shouldNudge(4200, 8000));
        assertFalse(StepGoal.shouldNudge(4800, 8000)); // exactly 60%
        assertFalse(StepGoal.shouldNudge(1000, 0));
        assertEquals(40, StepGoal.walkMinutes(4200, 8000));
        assertEquals(5, StepGoal.walkMinutes(7990, 8000));
        String n = StepGoal.nudge(4200, 8000, false);
        assertTrue(n, n.startsWith("You're at 4,200 steps"));
        assertTrue(n, n.contains("40 minute walk would get you to your 8,000 goal"));
        assertTrue(StepGoal.nudge(500, 12000, false).contains("An hour's walk"));
        assertEquals(" That's 52% of your 8,000 goal.", StepGoal.progress(4200, 8000, false));
        assertTrue(StepGoal.progress(9000, 8000, false).contains("reached"));
        assertEquals("", StepGoal.progress(9000, 0, false));
        String today = HealthText.steps(4200, false, "", false, 8000);
        assertTrue(today, today.endsWith("That's 52% of your 8,000 goal."));
    }

    @Test
    public void weeklySummary() {
        long today = LocalDate.of(2026, 11, 15).toEpochDay(); // Sunday
        Map<Long, Long> h = new HashMap<>();
        h.put(today, 3000L);
        h.put(today - 1, 9000L);  // Saturday, best
        h.put(today - 2, 8000L);
        h.put(today - 3, 4000L);
        h.put(today - 9, 20000L); // outside the week
        StepGoal.Week w = StepGoal.week(h, today, 8000);
        assertEquals(4, w.days);
        assertEquals(24000, w.total);
        assertEquals(6000, w.average);
        assertEquals(2, w.hit);
        assertEquals(9000, w.best);
        String text = StepGoal.weekText(w, today, 8000, false);
        assertTrue(text, text.contains("24,000 steps"));
        assertTrue(text, text.contains("on 2 days"));
        assertTrue(text, text.contains("Saturday"));
        assertTrue(text, text.contains("only have counts for 4"));
        assertTrue(StepGoal.weekText(StepGoal.week(new HashMap<>(), today, 8000), today, 8000, false).contains("don't have"));
    }

    @Test
    public void bedtimeSetReply() {
        String t = CoachActions.bedtimeSetText(new int[]{23, 0}, false, false);
        assertTrue(t, t.contains("bedtime is 11"));
        assertTrue(t, t.contains("wind-down reminder at 10:30"));
        assertTrue(CoachActions.bedtimeSetText(new int[]{11, 0}, false, false).contains("daytime"));
    }
}
