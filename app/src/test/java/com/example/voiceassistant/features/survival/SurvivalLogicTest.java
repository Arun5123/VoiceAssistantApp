package com.example.voiceassistant.features.survival;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class SurvivalLogicTest {
    private static final ZoneId Z = ZoneId.of("Asia/Kolkata");

    private static long at(int day, int h, int m) {
        return ZonedDateTime.of(2026, 11, day, h, m, 0, 0, Z).toInstant().toEpochMilli();
    }

    private static ExitRecord rec(long ts, int reason) {
        return new ExitRecord(ts, reason, 125, "x");
    }

    @Test
    public void heartbeatIsStaleAfterThreeMissedBeats() {
        long now = at(14, 12, 0);
        assertFalse(SurvivalLogic.heartbeatStale(now - 60_000, now));
        assertFalse(SurvivalLogic.heartbeatStale(now - 180_000, now));
        assertTrue(SurvivalLogic.heartbeatStale(now - 181_000, now));
        assertTrue("never beat", SurvivalLogic.heartbeatStale(0, now));
    }

    @Test
    public void classifiesExitReasons() {
        assertTrue(SurvivalLogic.unexpectedReason(SurvivalLogic.USER_REQUESTED));
        assertTrue(SurvivalLogic.unexpectedReason(SurvivalLogic.LOW_MEMORY));
        assertTrue(SurvivalLogic.unexpectedReason(SurvivalLogic.CRASH));
        assertTrue(SurvivalLogic.unexpectedReason(SurvivalLogic.OTHER));
        assertFalse(SurvivalLogic.unexpectedReason(SurvivalLogic.PACKAGE_UPDATED));
        assertFalse(SurvivalLogic.unexpectedReason(SurvivalLogic.EXIT_SELF));
        assertFalse(SurvivalLogic.unexpectedReason(SurvivalLogic.PERMISSION_CHANGE));
    }

    @Test
    public void aCachedProcessKillIsNotAListeningStop() {
        assertTrue(SurvivalLogic.listeningStop(new ExitRecord(1, SurvivalLogic.LOW_MEMORY, 125, "")));
        assertTrue(SurvivalLogic.listeningStop(new ExitRecord(1, SurvivalLogic.USER_REQUESTED, 100, "")));
        assertFalse("cached", SurvivalLogic.listeningStop(new ExitRecord(1, SurvivalLogic.LOW_MEMORY, 400, "")));
        assertFalse("update", SurvivalLogic.listeningStop(new ExitRecord(1, SurvivalLogic.PACKAGE_UPDATED, 125, "")));
        assertFalse(SurvivalLogic.listeningStop(null));
    }

    @Test
    public void countsStopsTodayAndOverThreeDays() {
        List<ExitRecord> l = Arrays.asList(rec(at(12, 7, 34), 10), rec(at(13, 11, 24), 10), rec(at(13, 19, 51), 10),
                rec(at(14, 9, 0), 3), new ExitRecord(at(14, 9, 5), 3, 400, ""), rec(at(14, 9, 6), 16));
        long now = at(14, 12, 0);
        assertEquals(1, SurvivalLogic.stopsToday(l, now, Z));
        assertEquals(4, SurvivalLogic.stopsWithin(l, now, 3L * 24 * 3600 * 1000));
        assertEquals(at(14, 9, 0), SurvivalLogic.lastListeningStop(l).timestamp);
        assertNull(SurvivalLogic.lastListeningStop(Collections.emptyList()));
    }

    @Test
    public void watchdogRestartsOnlyWhenItShould() {
        assertEquals(SurvivalLogic.Action.NOTHING, SurvivalLogic.watchdogAction(false, false, true));
        assertEquals(SurvivalLogic.Action.NOTHING, SurvivalLogic.watchdogAction(true, true, true));
        assertEquals(SurvivalLogic.Action.TRY_RESTART, SurvivalLogic.watchdogAction(true, false, true));
        assertEquals(SurvivalLogic.Action.NOTIFY_ONLY, SurvivalLogic.watchdogAction(true, false, false));
    }

    @Test
    public void oneNotificationPerStop() {
        long episode = SurvivalLogic.episodeKey(at(14, 10, 0));
        assertTrue(SurvivalLogic.shouldNotify(episode, 0));
        assertFalse("same stop again", SurvivalLogic.shouldNotify(episode, episode));
        assertTrue("a later stop", SurvivalLogic.shouldNotify(SurvivalLogic.episodeKey(at(14, 18, 0)), episode));
        assertEquals(1L, SurvivalLogic.episodeKey(0));
    }

    @Test
    public void bannerNamesTheTimeAndHidesWhenDismissedOrOld() {
        List<ExitRecord> l = Collections.singletonList(rec(at(14, 14, 10), SurvivalLogic.USER_REQUESTED));
        long now = at(14, 15, 0);
        assertEquals("Stopped by Samsung at 14:10, tap to fix", SurvivalLogic.banner(l, 0, now, Z, false));
        assertTrue(SurvivalLogic.banner(l, 0, now, Z, true).contains("14:10"));
        assertNull("dismissed", SurvivalLogic.banner(l, at(14, 14, 10), now, Z, false));
        assertNull("older than a day", SurvivalLogic.banner(l, 0, at(15, 15, 0), Z, false));
        assertNull("none", SurvivalLogic.banner(Collections.emptyList(), 0, now, Z, false));
        assertEquals("Closed by Android to free memory at 14:10, tap to fix",
                SurvivalLogic.banner(Collections.singletonList(rec(at(14, 14, 10), 3)), 0, now, Z, false));
        assertTrue(SurvivalLogic.banner(Collections.singletonList(rec(at(14, 14, 10), 4)), 0, now, Z, false).contains("crashed"));
        assertNull("a newer stop shows again after a dismissal",
                SurvivalLogic.banner(l, at(14, 14, 11), now, Z, false));
    }

    @Test
    public void whyDidYouStopIsHonest() {
        long now = at(14, 15, 0);
        assertEquals("I haven't recorded any unexpected stop.", SurvivalLogic.whyStopped(new ArrayList<>(), now, Z, false));
        List<ExitRecord> l = Collections.singletonList(rec(at(14, 14, 10), SurvivalLogic.USER_REQUESTED));
        String en = SurvivalLogic.whyStopped(l, now, Z, false);
        assertTrue(en, en.contains("14:10") && en.contains("on request") && en.contains("can't tell which"));
        String ta = SurvivalLogic.whyStopped(l, now, Z, true);
        assertTrue(ta, ta.contains("14:10") && ta.contains("Samsung"));
        List<ExitRecord> many = Arrays.asList(rec(at(12, 7, 34), 10), rec(at(13, 11, 24), 10), rec(at(14, 14, 10), 3));
        String m = SurvivalLogic.whyStopped(many, now, Z, false);
        assertTrue(m, m.contains("free memory") && m.contains("3 stops in the last three days") && m.contains("Unrestricted"));
        assertTrue(SurvivalLogic.whyStopped(many, now, Z, true).contains("3"));
        assertFalse(en.toLowerCase().contains("sir"));
    }

    @Test
    public void tileAndListeningAnswers() {
        assertEquals(SurvivalLogic.Listen.STOPPED, SurvivalLogic.tile(false, false));
        assertEquals(SurvivalLogic.Listen.STOPPED, SurvivalLogic.tile(false, true));
        assertEquals(SurvivalLogic.Listen.PAUSED, SurvivalLogic.tile(true, true));
        assertEquals(SurvivalLogic.Listen.LISTENING, SurvivalLogic.tile(true, false));
        assertEquals("Listening", SurvivalLogic.tileLabel(SurvivalLogic.Listen.LISTENING, false));
        assertTrue(SurvivalLogic.listeningAnswer(SurvivalLogic.Listen.LISTENING, "hey jarvis", false).contains("hey jarvis"));
        assertTrue(SurvivalLogic.listeningAnswer(SurvivalLogic.Listen.PAUSED, "", false).contains("paused"));
        assertTrue(SurvivalLogic.listeningAnswer(SurvivalLogic.Listen.STOPPED, null, true).contains("நின்று"));
    }

    @Test
    public void healthReportListsEveryItem() {
        SurvivalLogic.Facts f = new SurvivalLogic.Facts();
        f.running = true;
        f.uptimeMs = 3 * 3600_000L + 5 * 60_000L;
        f.mic = true;
        f.overlay = true;
        f.batteryUnrestricted = false;
        f.stopsToday = 2;
        f.lastStop = rec(at(14, 14, 10), 10);
        f.lastError = "NullPointerException: x";
        String en = SurvivalLogic.healthReport(f, Z, false);
        assertTrue(en, en.contains("Listening") && en.contains("3 hours 5 minutes") && en.contains("14:10 (stopped on request")
                && en.contains("today: 2") && en.contains("accessibility off") && en.contains("overlay on")
                && en.contains("battery restricted") && en.contains("Last error: NullPointerException") && en.contains("unrestricted"));
        f.running = false;
        f.uptimeMs = -1;
        f.lastError = null;
        String stopped = SurvivalLogic.healthReport(f, Z, false);
        assertTrue(stopped, stopped.contains("Status: Stopped") && stopped.contains("No errors logged"));
        assertNotNull(SurvivalLogic.healthReport(f, Z, true));
        assertEquals("1 minute", SurvivalLogic.duration(61_000, false));
        assertEquals("1 hour 0 minutes", SurvivalLogic.duration(3600_000, false));
    }
}
