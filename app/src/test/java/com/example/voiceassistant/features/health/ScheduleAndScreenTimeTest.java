package com.example.voiceassistant.features.health;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ScheduleAndScreenTimeTest {
    private static LocalDateTime at(int d, int h, int m) {
        return LocalDateTime.of(2026, 10, d, h, m);
    }

    @Test
    public void waterWindow() {
        assertEquals(at(31, 16, 10), HealthSchedule.nextWater(at(31, 14, 10), 120));
        assertEquals(at(31, 8, 0), HealthSchedule.nextWater(at(31, 3, 0), 120));
        assertEquals(at(31, 21, 0), HealthSchedule.nextWater(at(31, 19, 0), 120));
        assertEquals(LocalDateTime.of(2026, 11, 1, 8, 0), HealthSchedule.nextWater(at(31, 20, 0), 120));
        assertTrue(HealthSchedule.inWaterWindow(at(31, 21, 5).toLocalTime()));
    }

    @Test
    public void eyesAndDaily() {
        LocalDateTime until = at(31, 12, 0);
        assertEquals(at(31, 10, 20), HealthSchedule.nextEyeBreak(at(31, 10, 0), 20, until));
        assertEquals(at(31, 12, 0), HealthSchedule.nextEyeBreak(at(31, 11, 40), 20, until));
        assertNull(HealthSchedule.nextEyeBreak(at(31, 11, 50), 20, until));
        assertEquals(at(31, 23, 0), HealthSchedule.nextDaily(at(31, 22, 0), 23, 0));
        assertEquals(LocalDateTime.of(2026, 11, 1, 23, 0), HealthSchedule.nextDaily(at(31, 23, 0), 23, 0));
    }

    private static ScreenTimeMath.Event ev(String pkg, String cls, int type, long min) {
        return new ScreenTimeMath.Event(pkg, cls, type, min * 60_000);
    }

    @Test
    public void foregroundTime() {
        List<ScreenTimeMath.Event> e = new ArrayList<>();
        e.add(ev("yt", "Main", ScreenTimeMath.ACTIVITY_RESUMED, 10));
        // switching screens inside YouTube: pause A, resume B, stop A
        e.add(ev("yt", "Main", ScreenTimeMath.ACTIVITY_PAUSED, 20));
        e.add(ev("yt", "Player", ScreenTimeMath.ACTIVITY_RESUMED, 20));
        e.add(ev("yt", "Main", ScreenTimeMath.ACTIVITY_STOPPED, 21));
        e.add(ev("wa", "Chat", ScreenTimeMath.ACTIVITY_RESUMED, 40)); // WhatsApp replaces YouTube
        e.add(ev("yt", "Player", ScreenTimeMath.ACTIVITY_PAUSED, 40));
        e.add(ev(null, "", ScreenTimeMath.SCREEN_NON_INTERACTIVE, 45));
        e.add(ev("ig", "Feed", ScreenTimeMath.ACTIVITY_RESUMED, 50));
        Map<String, Long> m = ScreenTimeMath.foreground(e, 0, 60 * 60_000, true);
        assertEquals(30 * 60_000L, (long) m.get("yt"));
        assertEquals(5 * 60_000L, (long) m.get("wa"));
        assertEquals(10 * 60_000L, (long) m.get("ig"));
        assertEquals(45 * 60_000L, ScreenTimeMath.total(m));
        assertEquals("yt", ScreenTimeMath.ranked(m).get(0).getKey());
        Map<String, Long> closed = ScreenTimeMath.foreground(e, 0, 60 * 60_000, false);
        assertNull(closed.get("ig"));
    }

    @Test
    public void durationsAndMatching() {
        assertEquals("1 hour 5 minutes", ScreenTimeMath.duration(65 * 60_000, false));
        assertEquals("2 hours", ScreenTimeMath.duration(120 * 60_000, false));
        assertEquals("40 minutes", ScreenTimeMath.duration(40 * 60_000, false));
        assertEquals("less than a minute", ScreenTimeMath.duration(20_000, false));
        assertEquals("1 மணி 5 நிமிடம்", ScreenTimeMath.duration(65 * 60_000, true));
        Map<String, String> labels = new HashMap<>();
        labels.put("com.google.android.youtube", "YouTube");
        labels.put("com.google.android.apps.youtube.music", "YouTube Music");
        labels.put("com.instagram.android", "Instagram");
        labels.put("com.whatsapp", "WhatsApp");
        assertEquals("com.google.android.youtube", ScreenTimeMath.bestMatch("youtube", labels));
        assertEquals("com.google.android.apps.youtube.music", ScreenTimeMath.bestMatch("youtube music", labels));
        assertEquals("com.instagram.android", ScreenTimeMath.bestMatch("insta gram", labels));
        assertEquals("com.instagram.android", ScreenTimeMath.bestMatch("instagramm", labels));
        assertEquals("com.whatsapp", ScreenTimeMath.bestMatch("whatsapp", labels));
        assertNull(ScreenTimeMath.bestMatch("the train", labels));
    }

    @Test
    public void texts() {
        assertEquals("every 2 hours", HealthText.every(120, false));
        assertEquals("every hour", HealthText.every(60, false));
        assertEquals("every 20 minutes", HealthText.every(20, false));
        assertEquals("11 PM", HealthText.clock(23, 0, false));
        assertEquals("10:30 PM", HealthText.clock(22, 30, false));
        assertEquals("midnight", HealthText.clock(0, 0, false));
        String logged = HealthText.waterLogged(2, "bottle", 5, false);
        assertTrue(logged, logged.contains("2 glasses") && logged.contains("5 glasses") && logged.contains("3 more"));
        assertTrue(HealthText.waterLogged(1, "glass", 8, false).contains("reached your goal"));
        assertTrue(HealthText.waterStatus(0, false, 120, false).contains("haven't logged"));
        assertEquals(1 + 3 * HealthText.BREATH_ROUNDS + 1, HealthText.breathing(false).size());
        assertEquals(0, HealthText.breathing(true).get(HealthText.breathing(true).size() - 1).pauseMs);
        assertTrue(HealthText.steps(12345, false, "", false).contains("12,345"));
    }
}
