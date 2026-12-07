package com.example.voiceassistant.features.hud;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.hudkit.HudKit;
import com.example.voiceassistant.features.listenviz.ListenState.S;

import org.junit.Test;

public class HudTest {

    @Test
    public void ringsAreOrderedInsideTheOuterRadiusAndMixDirections() {
        float prev = 2f;
        boolean cw = false;
        boolean ccw = false;
        for (int i = 0; i < HudGeometry.ringCount(); i++) {
            HudGeometry.Ring r = HudGeometry.ring(i);
            assertTrue(r.radius < prev && r.radius > 0.3f);
            prev = r.radius;
            if (r.speed > 0) cw = true;
            if (r.speed < 0) ccw = true;
        }
        assertTrue(cw && ccw);
    }

    @Test
    public void segmentsStayInsideTheCircleWithoutOverlap() {
        for (int count = 1; count <= 6; count++) {
            float[] a = HudGeometry.segments(count, 30f, 0.8f);
            assertEquals(count * 2, a.length);
            float end = -1f;
            for (int i = 0; i < a.length; i += 2) {
                assertTrue(a[i] >= end);
                assertTrue(a[i + 1] > 0f);
                end = a[i] + a[i + 1];
            }
            assertTrue(end <= 360f);
        }
        assertEquals(0, HudGeometry.segments(0, 10f, 0.5f).length);
    }

    @Test
    public void angleWrapsAndPointsLieOnTheCircle() {
        HudGeometry.Ring r = HudGeometry.ring(1);
        float a = HudGeometry.angle(r, 1000f);
        assertTrue(a >= 0f && a < 360f);
        assertEquals(150f, HudGeometry.py(100f, 50f, 180f), 0.01f);
        assertEquals(150f, HudGeometry.px(100f, 50f, 90f), 0.01f);
        assertEquals(4, HudGeometry.COMPASS.length);
        assertEquals(HudGeometry.COMPASS.length, HudGeometry.GLYPHS.length);
    }

    @Test
    public void lerpEndsAndMiddle() {
        assertEquals(0xFF000000, HudGeometry.lerp(0xFF000000, 0xFFFFFFFF, 0f));
        assertEquals(0xFFFFFFFF, HudGeometry.lerp(0xFF000000, 0xFFFFFFFF, 1f));
        assertEquals(0xFF7F7F7F, HudGeometry.lerp(0xFF000000, 0xFFFFFFFF, 0.5f));
    }

    @Test
    public void everyStateHasParamsAndPausedIsStillAndGrey() {
        for (S s : S.values()) assertNotNull(HudParams.of(s));
        assertEquals(0, HudParams.of(S.PAUSED).frameMs);
        assertEquals(0f, HudParams.of(S.PAUSED).speed, 0f);
        assertTrue(HudParams.of(S.PAUSED).sat < 0.3f);
        assertTrue(HudParams.of(S.LISTENING).speed > HudParams.of(S.IDLE).speed);
        assertTrue(HudParams.of(S.LISTENING).useLevel);
        assertTrue(HudParams.of(S.THINKING).scan && HudParams.of(S.THINKING).spin);
        assertTrue(HudParams.of(S.SPEAKING).beat);
        assertTrue(HudParams.of(S.ERROR).error);
        assertTrue(HudParams.of(S.LISTENING).frameMs <= 17);
        assertEquals(HudParams.of(S.IDLE), HudParams.of(null));
    }

    @Test
    public void waveBufferClampsTapersAndKeepsNewestLast() {
        WaveBuffer w = new WaveBuffer(16);
        w.push(5f);
        w.push(-1f);
        w.push(Float.NaN);
        w.push(0.4f);
        assertEquals(0.4f, w.get(15), 0f);
        assertEquals(0f, w.get(14), 0f);
        assertEquals(0f, WaveBuffer.taper(0, 16), 0f);
        assertEquals(0f, WaveBuffer.taper(15, 16), 0f);
        assertTrue(WaveBuffer.taper(8, 16) > 0.9f);
        for (int i = 0; i < 16; i++) assertTrue(Math.abs(w.height(i, 1.3f, 0.1f)) <= 1f);
        assertEquals(0f, w.height(0, 0.5f, 0.1f), 0f);
    }

    @Test
    public void listeningLevelDrivesTheWaveAndCoreButIdleDoesNot() {
        HudAnim a = new HudAnim();
        for (int i = 0; i < 60; i++) a.update(0.016f, S.LISTENING, 0.9f);
        assertTrue(a.level > 0.7f);
        assertTrue(a.wave.get(a.wave.size() - 1) > 0.5f);
        assertTrue(a.glow > 0.8f);
        HudAnim b = new HudAnim();
        for (int i = 0; i < 60; i++) b.update(0.016f, S.IDLE, 0.9f);
        assertEquals(0f, b.level, 0.001f);
        assertEquals(0f, b.wave.get(b.wave.size() - 1), 0.001f);
        HudAnim p = new HudAnim();
        for (int i = 0; i < 60; i++) p.update(0.016f, S.PAUSED, 0f);
        float phase = p.phase;
        p.update(0.5f, S.PAUSED, 0f);
        assertTrue(p.phase - phase < 0.05f);
        assertTrue(p.sat < 0.4f);
    }

    @Test
    public void latencyIsMeasuredFromEndOfSpeechToFirstReplyOnly() {
        long[] now = {1000L};
        HudLatency l = new HudLatency(() -> now[0]);
        assertEquals(-1L, l.lastMs());
        assertEquals("--", HudLatency.format(l.lastMs()));
        l.firstReply(); // typed command: nothing pending
        assertEquals(-1L, l.lastMs());
        l.endOfSpeech();
        now[0] = 1840L;
        l.firstReply();
        assertEquals(840L, l.lastMs());
        now[0] = 5000L;
        l.firstReply(); // a second reply in the same turn does not count
        assertEquals(840L, l.lastMs());
        l.endOfSpeech();
        now[0] = 5000L + HudLatency.MAX_MS + 1;
        l.firstReply();
        assertEquals(840L, l.lastMs());
        l.endOfSpeech();
        l.cancel();
        now[0] += 10;
        l.firstReply();
        assertEquals(840L, l.lastMs());
        assertEquals("840ms", HudLatency.format(840));
        assertEquals("12s", HudLatency.format(12_400));
    }

    @Test
    public void statusLineShowsTheRealStage() {
        assertEquals("LISTENING…", HudStage.lines(S.LISTENING, HudStage.Hint.NONE, null, false)[0]);
        assertEquals("PROCESSING INTENT…", HudStage.lines(S.THINKING, HudStage.Hint.ROUTING, null, false)[0]);
        assertEquals("FETCHING WEB…", HudStage.lines(S.THINKING, HudStage.Hint.WEB, null, false)[0]);
        assertEquals("THINKING…", HudStage.lines(S.THINKING, HudStage.Hint.NONE, null, false)[0]);
        assertEquals("SPEAKING", HudStage.lines(S.SPEAKING, HudStage.Hint.NONE, null, false)[0]);
        assertEquals("MIC PAUSED", HudStage.lines(S.PAUSED, HudStage.Hint.NONE, null, false)[0]);
        assertEquals("say Hey Jarvis", HudStage.lines(S.WAKE_WORD_STANDBY, HudStage.Hint.NONE, null, false)[1]);
        assertEquals("say Computer", HudStage.lines(S.WAKE_WORD_STANDBY, HudStage.Hint.NONE, "Computer", false)[1]);
        for (S s : S.values()) {
            for (boolean ta : new boolean[]{false, true}) {
                String[] t = HudStage.lines(s, HudStage.Hint.NONE, null, ta);
                assertTrue(!t[0].isEmpty() && !t[1].isEmpty());
                assertFalse(t[0].contains("%") || t[1].contains("{"));
            }
        }
    }

    @Test
    public void headerHasRealValuesOnly() {
        String h = HudStage.header("2.0.0", true, -1L, S.IDLE, 0f);
        assertEquals("JARVIS v2.0.0 // ONLINE\nLATENCY: --\nVAD: IDLE", h);
        assertTrue(HudStage.header("2.0.0", false, 840L, S.LISTENING, 0.5f).endsWith("VAD: ACTIVE"));
        assertTrue(HudStage.header("2.0.0", false, 840L, S.LISTENING, 0.5f).contains("OFFLINE\nLATENCY: 840ms"));
        assertTrue(HudStage.header("2.0.0", true, 0L, S.LISTENING, 0.01f).endsWith("VAD: IDLE"));
        assertFalse(HudStage.vadActive(S.SPEAKING, 0.9f));
    }

    @Test
    public void lookPhrases() {
        assertEquals(HudCommands.Look.HUD, HudCommands.parse("use the HUD look"));
        assertEquals(HudCommands.Look.HUD, HudCommands.parse("switch to the technical look"));
        assertEquals(HudCommands.Look.BUDDY, HudCommands.parse("use the friendly look"));
        assertEquals(HudCommands.Look.BUDDY, HudCommands.parse("use the buddy look"));
        assertNull(HudCommands.parse("how do I look"));
        assertNull(HudCommands.parse("use a female voice"));
        assertNull(HudCommands.parse("be friendly"));
        assertNull(HudCommands.parse(null));
    }

    /** P12: frames per state under each power policy (main HUD). */
    @Test
    public void heroFrameRatePerStateFollowsThePowerPolicy() {
        for (S s : S.values()) {
            int own = HudParams.of(s).frameMs;
            assertEquals(s.name(), HudKit.STILL, HudKit.paceMs(HudKit.STILL, own));
            int battery = HudKit.paceMs(HudKit.MS_BATTERY, own);
            int charging = HudKit.paceMs(HudKit.MS_CHARGING, own);
            if (own <= 0) {
                assertEquals(s.name(), HudKit.STILL, battery);
                assertEquals(s.name(), HudKit.STILL, charging);
            } else {
                assertTrue(s.name(), battery >= HudKit.MS_BATTERY);
                assertTrue(s.name(), charging >= HudKit.MS_FAST && charging <= HudKit.MS_CHARGING);
            }
        }
        assertEquals(HudKit.MS_FAST, HudKit.paceMs(HudKit.MS_CHARGING, HudParams.of(S.LISTENING).frameMs));
        assertEquals(HudKit.MS_CHARGING, HudKit.paceMs(HudKit.MS_CHARGING, HudParams.of(S.IDLE).frameMs));
        assertEquals(HudKit.MS_BATTERY, HudKit.paceMs(HudKit.MS_BATTERY, HudParams.of(S.SPEAKING).frameMs));
        assertEquals(HudKit.STILL, HudKit.paceMs(HudKit.MS_CHARGING, HudParams.of(S.PAUSED).frameMs));
    }
}
