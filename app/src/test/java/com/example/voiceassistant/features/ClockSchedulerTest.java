package com.example.voiceassistant.features;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.trader.MarketSchedule;
import com.example.voiceassistant.features.trader.NseCalendar;
import com.example.voiceassistant.utils.JarvisClock;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Calendar;

/**
 * The scheduler decisions on the fake clock: on a weekend "now" is set to Monday 09:20 and the market logic that the
 * real alarm would run sees a trading day (QA could never test this on a Saturday). Pure logic only; the phone half is
 * scripts/jv.sh time + tick. The fake clock's controls are debug-only: they are reached through DialogueHarness.Clock,
 * and the class is skipped in the release unit tests.
 */
public class ClockSchedulerTest {
    @Before
    public void debugVariantOnly() {
        Assume.assumeTrue("release variant: no fake clock", DialogueHarness.Clock.available());
    }

    @After
    public void realTimeAgain() {
        DialogueHarness.Clock.clear();
    }

    private static void at(String iso) {
        DialogueHarness.Clock.setForTests(LocalDateTime.parse(iso).atZone(NseCalendar.IST).toInstant().toEpochMilli());
    }

    private static MarketSchedule.Due due(boolean alerts, boolean open, LocalDate lastOpen, boolean close, LocalDate lastClose) {
        return MarketSchedule.due(JarvisClock.now(NseCalendar.IST), NseCalendar.bundled(), alerts, open, lastOpen, close, lastClose);
    }

    @Test
    public void theClockReportsTheFakeMoment() {
        at("2026-11-16T09:20:00");
        assertEquals(LocalDateTime.of(2026, 11, 16, 9, 20), JarvisClock.now(NseCalendar.IST).withSecond(0).withNano(0));
        assertEquals(LocalDate.of(2026, 11, 16), JarvisClock.today(NseCalendar.IST));
        assertEquals(Calendar.MONDAY, JarvisClock.calendar(java.util.TimeZone.getTimeZone("Asia/Kolkata")).get(Calendar.DAY_OF_WEEK));
        long fake = JarvisClock.millis();
        DialogueHarness.Clock.clear();
        assertTrue("real time again", Math.abs(JarvisClock.millis() - System.currentTimeMillis()) < 1000);
        assertTrue(fake != JarvisClock.millis());
    }

    @Test
    public void mondayOpenBriefAndFirstAlertCheckAreDueAt0920() {
        at("2026-11-16T09:20:30");
        MarketSchedule.Due d = due(true, true, null, true, null);
        assertTrue("alerts are checked from 9:20", d.alerts);
        assertTrue("the 9:20 opening brief", d.openBrief);
        assertFalse("the closing brief is not due yet", d.closeBrief);
    }

    @Test
    public void mondayCloseBriefIsDueAt1535AndNotTwice() {
        at("2026-11-16T15:35:10");
        assertTrue(due(false, false, null, true, null).closeBrief);
        assertFalse("already sent today", due(false, false, null, true, LocalDate.of(2026, 11, 16)).closeBrief);
        at("2026-11-16T09:19:00");
        assertFalse("nothing before 9:20", due(true, true, null, true, null).alerts);
    }

    @Test
    public void aSaturdayHasNothingDueAndTheNextWakeIsMonday0920() {
        at("2026-11-14T09:20:30");
        assertTrue(due(true, true, null, true, null).nothing());
        LocalDateTime next = MarketSchedule.next(JarvisClock.now(NseCalendar.IST), NseCalendar.bundled(), true, true, true);
        assertNotNull(next);
        assertEquals(LocalDateTime.of(2026, 11, 16, 9, 20), next);
    }

    @Test
    public void theMorningCheckInWindowFollowsTheFakeHour() {
        at("2026-11-16T09:20:00");
        assertTrue(inWindow(JarvisClock.calendar().get(Calendar.HOUR_OF_DAY)));
        at("2026-11-16T15:00:00");
        assertFalse(inWindow(JarvisClock.calendar().get(Calendar.HOUR_OF_DAY)));
    }

    /** MorningText.inUnlockWindow is package-private. */
    private static boolean inWindow(int hour) {
        try {
            java.lang.reflect.Method m = Class.forName("com.example.voiceassistant.features.morning.MorningText").getDeclaredMethod("inUnlockWindow", int.class);
            m.setAccessible(true);
            return (Boolean) m.invoke(null, hour);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    public void thePhoneRuleRefusesThePast() {
        assertFalse(DialogueHarness.Clock.setTestTime(System.currentTimeMillis() - 60_000));
        assertFalse(DialogueHarness.Clock.isActive());
        assertTrue(DialogueHarness.Clock.setTestTime(System.currentTimeMillis() + 3_600_000));
        assertTrue(DialogueHarness.Clock.isActive());
        assertTrue(JarvisClock.millis() > System.currentTimeMillis() + 3_500_000);
    }
}
