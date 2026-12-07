package com.example.voiceassistant.features.phonehealth;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HealthSpeechTest {

    @Test
    public void sizes() {
        assertEquals("1.5 GB", Sizes.bytes(1536 * Sizes.MB));
        assertEquals("1 GB", Sizes.bytes(Sizes.GB));
        assertEquals("128 GB", Sizes.bytes(128 * Sizes.GB));
        assertEquals("350 MB", Sizes.bytes(350 * Sizes.MB));
        assertEquals("2 hours 10 minutes", Sizes.duration(130 * 60_000L, false));
        assertEquals("1 minute", Sizes.duration(60_000L, false));
    }

    @Test
    public void report() {
        Snapshot s = FixturesTest.snapshot();
        String r = HealthSpeech.report(s, false);
        assertTrue(r, r.contains("Storage is getting tight: only 3 GB free out of 128 GB."));
        assertTrue(r, r.contains("Battery's at 64 percent, health good, 31 degrees."));
        assertTrue(r, r.contains("Chrome has the most, 800 MB"));
        assertTrue(r, r.contains("Instagram the most, 2 hours 10 minutes"));
        assertTrue(r, r.contains("2 apps haven't been opened in over a month."));
        assertTrue(r, r.contains("2 old big downloads in Downloads"));
        assertFalse(r, r.toLowerCase().contains("sir"));
        String ta = HealthSpeech.report(s, true);
        assertTrue(ta, ta.contains("பேட்டரி 64 சதவீதம்"));
    }

    @Test
    public void batteryReportIsHonest() {
        Snapshot s = FixturesTest.snapshot();
        String r = HealthSpeech.batteryReport(s, false);
        assertTrue(r, r.contains("On screen the most today: Instagram 2 hours 10 minutes, Chrome 50 minutes and Spotify 10 minutes."));
        assertTrue(r, r.contains("Running in the background for a long time: Spotify 3 hours."));
        assertTrue(r, r.contains("Android doesn't give other apps exact battery figures"));
        s.usageAccess = false;
        assertTrue(HealthSpeech.batteryReport(s, false).contains("I need Usage access"));
    }

    @Test
    public void unusedReport() {
        String r = HealthSpeech.unusedReport(FixturesTest.snapshot(), false);
        assertEquals("2 apps haven't been opened in over a month: Old Game (never opened) and Candy Crush (4 months).", r);
    }

    @Test
    public void cacheQuestionSaysAndroidBlocksSilentClearing() {
        String q = HealthSpeech.question(FixPlan.Step.APP_CACHES, FixturesTest.snapshot(), false);
        assertTrue(q, q.startsWith("Chrome, Instagram and Spotify hold 1.3 GB of cache."));
        assertTrue(q, q.contains("Android doesn't let any app clear another app's cache silently"));
    }

    @Test
    public void fileList() {
        Snapshot s = FixturesTest.snapshot();
        assertEquals("movie.mkv 1.5 GB and setup.apk 30 MB.", HealthSpeech.fileList(s.oldDownloads(), 5, false));
        assertEquals("movie.mkv 1.5 GB, and 1 more.", HealthSpeech.fileList(s.oldDownloads(), 1, false));
    }

    @Test
    public void filesWithoutPermission() {
        Snapshot s = FixturesTest.snapshot();
        s.filesVisible = false;
        assertTrue(HealthSpeech.filesReport(s, false).contains("Allow feature permissions"));
        s.filesVisible = true;
        s.allMediaVisible = false;
        assertTrue(HealthSpeech.filesReport(s, false).contains("only see photos"));
    }
}
