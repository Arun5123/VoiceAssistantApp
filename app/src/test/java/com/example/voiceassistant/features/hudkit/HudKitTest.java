package com.example.voiceassistant.features.hudkit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HudKitTest {

    @Test
    public void stillWhenMotionIsOffOrPowerIsLow() {
        assertEquals(HudKit.STILL, HudKit.frameMs(true, false, true, 90));
        assertEquals(HudKit.STILL, HudKit.frameMs(false, true, true, 90));
        assertEquals(HudKit.STILL, HudKit.frameMs(false, false, false, 19));
    }

    @Test
    public void slowOnBatteryFasterWhileCharging() {
        assertEquals(HudKit.MS_BATTERY, HudKit.frameMs(false, false, false, 20));
        assertEquals(HudKit.MS_BATTERY, HudKit.frameMs(false, false, false, -1));
        assertEquals(HudKit.MS_CHARGING, HudKit.frameMs(false, false, true, 5));
        assertTrue(HudKit.MS_CHARGING < HudKit.MS_BATTERY);
    }

    @Test
    public void bracketIsAFifthOfTheShortSideWithinLimits() {
        assertEquals(20f, HudKit.bracket(100f, 300f, 8f, 40f), 0.001f);
        assertEquals(8f, HudKit.bracket(20f, 300f, 8f, 40f), 0.001f);
        assertEquals(40f, HudKit.bracket(1000f, 1000f, 8f, 40f), 0.001f);
        // Never longer than half the short side, so the four brackets never cross.
        assertEquals(3f, HudKit.bracket(6f, 100f, 8f, 40f), 0.001f);
    }

    @Test
    public void textOnBrightFillsIsDarkOtherwiseWhite() {
        assertEquals(0xFF03101C, HudKit.onAccent(HudKit.CYAN));
        assertEquals(0xFF03101C, HudKit.onAccent(HudKit.GREEN));
        assertEquals(0xFFFFFFFF, HudKit.onAccent(HudKit.RED));
        assertEquals(0xFFFFFFFF, HudKit.onAccent(HudKit.CYAN_DIM));
    }

    @Test
    public void waveStaysInRangeAndQuietWaveIsLow() {
        for (int i = 0; i <= 200; i++) {
            float x = i / 200f;
            for (float t = 0; t < 10; t += 0.37f) {
                float live = HudKit.wave(x, t, true);
                float quiet = HudKit.wave(x, t, false);
                assertTrue(live >= -1f && live <= 1f);
                assertTrue(Math.abs(quiet) <= 0.06f + 1e-6f);
            }
        }
        assertEquals(0f, HudKit.wave(0f, 3f, true), 1e-5f);
        assertEquals(0f, HudKit.wave(1f, 3f, true), 1e-3f);
    }

    @Test
    public void ringAngleWrapsBothWays() {
        assertEquals(30f, HudKit.ringAngle(10f, 3f), 0.001f);
        assertEquals(330f, HudKit.ringAngle(-10f, 3f), 0.001f);
        assertEquals(0f, HudKit.ringAngle(36f, 10f), 0.001f);
    }

    @Test
    public void withAlphaKeepsColour() {
        assertEquals(0x802FE6FF, HudKit.withAlpha(HudKit.CYAN, 128));
        assertEquals(0x002FE6FF, HudKit.withAlpha(HudKit.CYAN, -5));
    }

    @Test
    public void stillWithTheScreenOff() {
        assertEquals(HudKit.STILL, HudKit.frameMs(false, false, false, true, 90));
        assertEquals(HudKit.MS_CHARGING, HudKit.frameMs(false, false, true, true, 90));
        assertEquals(HudKit.MS_BATTERY, HudKit.frameMs(false, false, true, false, 50));
        assertEquals(HudKit.STILL, HudKit.frameMs(false, false, true, false, 10));
        assertEquals(HudKit.STILL, HudKit.frameMs(false, true, true, true, 90));
    }

    @Test
    public void paceIsStillWhenEitherSideIsStill() {
        assertEquals(HudKit.STILL, HudKit.paceMs(HudKit.STILL, 16));
        assertEquals(HudKit.STILL, HudKit.paceMs(HudKit.MS_CHARGING, 0));
        assertEquals(HudKit.STILL, HudKit.paceMs(HudKit.MS_BATTERY, 0));
    }

    @Test
    public void paceIsAtMost15FpsOnBattery() {
        assertEquals(HudKit.MS_BATTERY, HudKit.paceMs(HudKit.MS_BATTERY, 16));
        assertEquals(HudKit.MS_BATTERY, HudKit.paceMs(HudKit.MS_BATTERY, 40));
        assertEquals(100, HudKit.paceMs(HudKit.MS_BATTERY, 100));
    }

    @Test
    public void paceIs30To60FpsWhileCharging() {
        assertEquals(HudKit.MS_FAST, HudKit.paceMs(HudKit.MS_CHARGING, 16));
        assertEquals(HudKit.MS_FAST, HudKit.paceMs(HudKit.MS_CHARGING, 5));
        assertEquals(20, HudKit.paceMs(HudKit.MS_CHARGING, 20));
        assertEquals(HudKit.MS_CHARGING, HudKit.paceMs(HudKit.MS_CHARGING, 40));
        assertEquals(HudKit.MS_CHARGING, HudKit.paceMs(HudKit.MS_CHARGING, 33));
    }

    @Test
    public void batteryPercentFromLevelAndScale() {
        assertEquals(19, HudKit.batteryPct(19, 100));
        assertEquals(50, HudKit.batteryPct(128, 256));
        assertEquals(-1, HudKit.batteryPct(-1, 100));
        assertEquals(-1, HudKit.batteryPct(50, 0));
        assertEquals(100, HudKit.batteryPct(120, 100));
    }
}
