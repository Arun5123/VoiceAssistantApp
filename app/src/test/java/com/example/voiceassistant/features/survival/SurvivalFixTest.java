package com.example.voiceassistant.features.survival;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Collections;
import java.util.List;

/** Batch 12 wave A fixes for the survival workstream (one test per confirmed finding). */
public class SurvivalFixTest {
    private static final ZoneId Z = ZoneId.of("Asia/Kolkata");

    private static long at(int day, int h, int m) {
        return ZonedDateTime.of(2026, 11, day, h, m, 0, 0, Z).toInstant().toEpochMilli();
    }

    private static ExitRecord rec(long ts, int reason) {
        return new ExitRecord(ts, reason, 125, "x");
    }

    // ---------------------------------------------------------------- 1. reboot with start-on-boot off

    @Test
    public void aRebootWithStartOnBootOffBooksNoWatchdog() {
        assertFalse("default: start on boot off", SurvivalLogic.restartAfterBoot(true, false, false));
        assertTrue(SurvivalLogic.restartAfterBoot(true, false, true));
        assertTrue("an update always restarts", SurvivalLogic.restartAfterBoot(true, true, false));
        assertFalse("switched off", SurvivalLogic.restartAfterBoot(false, true, true));
    }

    // ---------------------------------------------------------------- 2. no exception message is ever spoken

    @Test
    public void lastErrorIsOnlyTheClassName() {
        long now = at(14, 15, 0);
        String log = "=== 2026-11-14 14:10:05 thread main | Android 14 | SM-X\n"
                + "java.lang.IllegalStateException: Could not execute method for android:onClick\n"
                + "\tat android.view.View.performClick(View.java:7000)\n"
                + "Caused by: java.lang.NumberFormatException: For input string: \"9876543210\"\n"
                + "\tat java.lang.Integer.parseInt(Integer.java:615)\n"
                + "\t... 12 more\n\n";
        SurvivalLogic.LastError e = SurvivalLogic.lastError(log, now, Z);
        assertEquals("NumberFormatException", e.name);
        assertEquals(at(14, 14, 10) + 5000, e.at);
        SurvivalLogic.Facts f = new SurvivalLogic.Facts();
        f.now = now;
        f.lastError = e.name;
        f.lastErrorAt = e.at;
        for (boolean ta : new boolean[]{false, true}) {
            String r = SurvivalLogic.healthReport(f, Z, ta);
            assertFalse(r, r.contains("9876") || r.contains("input string") || r.contains("onClick"));
            assertTrue(r, r.contains("NumberFormatException"));
        }
        // A message that looks like a URL or tel: never leaks either, and odd lines give no name at all.
        assertEquals("IllegalArgumentException",
                SurvivalLogic.lastError("java.lang.IllegalArgumentException: tel:+919876543210 https://x.y/?q=me\n", now, Z).name);
        assertEquals("OutOfMemoryError", SurvivalLogic.lastError("java.lang.OutOfMemoryError\n", now, Z).name);
        assertNull(SurvivalLogic.lastError("\tat com.x.ErrorHandler.run(ErrorHandler.java:3)\n", now, Z));
        assertNull(SurvivalLogic.lastError("", now, Z));
        assertNull(SurvivalLogic.lastError(null, now, Z));
    }

    @Test
    public void anOldErrorIsNotReportedAsCurrent() {
        long now = at(14, 15, 0);
        SurvivalLogic.Facts f = new SurvivalLogic.Facts();
        f.now = now;
        f.lastError = "NullPointerException";
        f.lastErrorAt = at(1, 9, 0); // thirteen days ago
        String en = SurvivalLogic.healthReport(f, Z, false);
        assertFalse(en, en.contains("NullPointerException"));
        assertTrue(en, en.contains("No errors in the last"));
        f.lastErrorAt = at(13, 9, 0);
        en = SurvivalLogic.healthReport(f, Z, false);
        assertTrue(en, en.contains("NullPointerException") && en.contains("2026-11-13"));
        f.lastErrorAt = at(14, 9, 5);
        en = SurvivalLogic.healthReport(f, Z, false);
        assertTrue(en, en.contains("today at 09:05"));
    }

    // ---------------------------------------------------------------- 3 & 8. the one-time wizard

    @Test
    public void wizardIsOfferedOnceAfterTheMicIsGranted() {
        assertTrue(SurvivalLogic.offerWizard(true, 0L, 0L));
        assertFalse("mic not granted yet", SurvivalLogic.offerWizard(false, 0L, 0L));
        assertFalse("already done", SurvivalLogic.offerWizard(true, 5L, 0L));
        assertFalse("already shown once", SurvivalLogic.offerWizard(true, 0L, 5L));
    }

    @Test
    public void healthCheckSaysWhereTheBatterySettingIs() {
        SurvivalLogic.Facts f = new SurvivalLogic.Facts();
        f.running = true;
        f.notifications = true;
        f.batteryUnrestricted = false;
        assertTrue(SurvivalLogic.healthReport(f, Z, false).contains("Settings > Keep Jarvis listening"));
        assertTrue(SurvivalLogic.healthReport(f, Z, true).contains("Settings > Jarvis-ஐ விழித்திருக்க வைக்கவும்"));
    }

    // ---------------------------------------------------------------- 4. paused or active listening off

    @Test
    public void notListeningWhenTheWakeWordIsOff() {
        // Paused, asked from a bubble tap while the service is BUSY: the paused flag decides, not the state.
        assertEquals(SurvivalLogic.Listen.PAUSED, SurvivalLogic.tile(true, true, true));
        assertEquals(SurvivalLogic.Listen.PAUSED, SurvivalLogic.tile(true, true, false));
        assertEquals(SurvivalLogic.Listen.TAP_ONLY, SurvivalLogic.tile(true, false, false));
        assertEquals(SurvivalLogic.Listen.LISTENING, SurvivalLogic.tile(true, false, true));
        assertEquals(SurvivalLogic.Listen.STOPPED, SurvivalLogic.tile(false, false, true));
        String en = SurvivalLogic.listeningAnswer(SurvivalLogic.Listen.TAP_ONLY, "Hey Jarvis", false);
        assertTrue(en, en.contains("wake word is off") && en.contains("active listening") && !en.startsWith("Yes"));
        String ta = SurvivalLogic.listeningAnswer(SurvivalLogic.Listen.TAP_ONLY, "Hey Jarvis", true);
        assertTrue(ta, ta.contains("Settings") && !ta.equals(en));
        SurvivalLogic.Facts f = new SurvivalLogic.Facts();
        f.running = true;
        f.notifications = true;
        f.activeListening = false;
        assertFalse(SurvivalLogic.healthReport(f, Z, false).contains("Status: Listening"));
        f.activeListening = true;
        f.paused = true;
        assertTrue(SurvivalLogic.healthReport(f, Z, false).contains("Status: Paused"));
    }

    // ---------------------------------------------------------------- 5. notifications off

    @Test
    public void healthCheckSaysWhenItCannotWarn() {
        SurvivalLogic.Facts f = new SurvivalLogic.Facts();
        f.running = true;
        f.batteryUnrestricted = true;
        f.notifications = false;
        String en = SurvivalLogic.healthReport(f, Z, false);
        assertTrue(en, en.contains("can't warn you"));
        String ta = SurvivalLogic.healthReport(f, Z, true);
        assertTrue(ta, ta.contains("அறிவிப்பு"));
        f.notifications = true;
        assertFalse(SurvivalLogic.healthReport(f, Z, false).contains("can't warn you"));
    }

    // ---------------------------------------------------------------- 6. old stops and Tamil reasons

    @Test
    public void anOldStopCarriesItsDateAndTamilHasNoEnglishToken() {
        long now = at(14, 15, 0);
        SurvivalLogic.Facts f = new SurvivalLogic.Facts();
        f.now = now;
        f.notifications = true;
        f.lastStop = rec(at(6, 14, 10), SurvivalLogic.USER_REQUESTED);
        String en = SurvivalLogic.healthReport(f, Z, false);
        assertTrue(en, en.contains("14:10 on 2026-11-06"));
        String ta = SurvivalLogic.healthReport(f, Z, true);
        assertTrue(ta, ta.contains("2026-11-06"));
        assertFalse(ta, ta.contains("user-requested"));
        f.lastStop = rec(at(14, 14, 10), SurvivalLogic.LOW_MEMORY);
        assertFalse(SurvivalLogic.healthReport(f, Z, false).contains(" on 2026"));
        assertFalse(SurvivalLogic.healthReport(f, Z, true).contains("low-memory"));
        String why = SurvivalLogic.whyStopped(Collections.singletonList(rec(at(14, 14, 10), SurvivalLogic.SIGNALED)), now, Z, true);
        assertFalse(why, why.contains("signaled"));
    }

    // ---------------------------------------------------------------- 7. "why did you stop" after a cut-off reply

    @Test
    public void bareWhyDidYouStopIsAmbiguous() {
        for (String p : new String[]{"why did you stop", "why are you not answering", "why did you just stop", "why are you silent",
                "why are you not responding"}) {
            assertEquals(p, SurvivalCommand.Kind.WHY_MAYBE, SurvivalCommand.parse(p));
        }
        for (String p : new String[]{"why did you stop listening", "why did you go off", "why did you die", "what killed you",
                "why were you off", "when did you stop"}) {
            assertEquals(p, SurvivalCommand.Kind.WHY, SurvivalCommand.parse(p));
        }
    }

    @Test
    public void aCutOffReplyIsNotAnsweredWithTheKillHistory() {
        long now = at(14, 15, 0);
        List<ExitRecord> old = Collections.singletonList(rec(at(6, 9, 12), SurvivalLogic.USER_REQUESTED));
        String cut = SurvivalLogic.whyMaybe(old, now, now - 60_000, Z, false);
        assertFalse(cut, cut.contains("I last stopped"));
        assertTrue(cut, cut.contains("interrupted"));
        assertFalse(SurvivalLogic.whyMaybe(old, now, now - 60_000, Z, true).contains("I last stopped"));
        String none = SurvivalLogic.whyMaybe(old, now, 0L, Z, false);
        assertFalse(none, none.contains("I last stopped") || none.contains("haven't recorded"));
        assertTrue(none, none.contains("say it again"));
        // A real stop in the last few hours is still explained.
        List<ExitRecord> recent = Collections.singletonList(rec(at(14, 13, 0), SurvivalLogic.LOW_MEMORY));
        assertTrue(SurvivalLogic.whyMaybe(recent, now, 0L, Z, false).contains("I last stopped at 13:00"));
        // ... unless a reply was cut off after it.
        assertTrue(SurvivalLogic.whyMaybe(recent, now, now - 30_000, Z, false).contains("interrupted"));
    }
}
