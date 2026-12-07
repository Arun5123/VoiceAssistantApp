package com.example.voiceassistant.features.device;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.device.BatteryAlertLogic.Alert;
import com.example.voiceassistant.features.device.BatteryAlertLogic.Decision;

import org.junit.Test;

public class DeviceLogicTest {

    @Test
    public void brightnessRoundTrips() {
        assertEquals(BrightnessMath.MAX_LEVEL, BrightnessMath.levelForPercent(100));
        assertEquals(BrightnessMath.MIN_LEVEL, BrightnessMath.levelForPercent(0));
        assertEquals(100, BrightnessMath.percentForLevel(255));
        assertEquals(0, BrightnessMath.percentForLevel(1));
        // Gamma curve: half the slider is far below half the raw level.
        assertTrue(BrightnessMath.levelForPercent(50) < 60);
        for (int p = 0; p <= 100; p += 10) {
            assertTrue("round trip " + p, Math.abs(BrightnessMath.percentForLevel(BrightnessMath.levelForPercent(p)) - p) <= 3);
        }
        int prev = -1;
        for (int p = 0; p <= 100; p++) {
            int l = BrightnessMath.levelForPercent(p);
            assertTrue("monotonic at " + p, l >= prev);
            prev = l;
        }
    }

    @Test
    public void brightnessSteps() {
        assertEquals(70, BrightnessMath.step(50, +1));
        assertEquals(30, BrightnessMath.step(50, -1));
        assertEquals(100, BrightnessMath.step(95, +1));
        assertEquals(0, BrightnessMath.step(10, -1));
    }

    @Test
    public void fullAlertOncePerCharge() {
        Decision d = BatteryAlertLogic.evaluate(99, true, false, false);
        assertEquals(Alert.NONE, d.alert);
        d = BatteryAlertLogic.evaluate(100, true, d.fullAnnounced, d.lowAnnounced);
        assertEquals(Alert.FULL, d.alert);
        d = BatteryAlertLogic.evaluate(100, true, d.fullAnnounced, d.lowAnnounced);
        assertEquals(Alert.NONE, d.alert);
        // Unplug, drain a little, plug back: no repeat until it falls below the re-arm level.
        d = BatteryAlertLogic.evaluate(97, false, d.fullAnnounced, d.lowAnnounced);
        d = BatteryAlertLogic.evaluate(100, true, d.fullAnnounced, d.lowAnnounced);
        assertEquals(Alert.NONE, d.alert);
        d = BatteryAlertLogic.evaluate(90, false, d.fullAnnounced, d.lowAnnounced);
        d = BatteryAlertLogic.evaluate(100, true, d.fullAnnounced, d.lowAnnounced);
        assertEquals(Alert.FULL, d.alert);
    }

    @Test
    public void lowAlertOncePerDischarge() {
        Decision d = BatteryAlertLogic.evaluate(16, false, false, false);
        assertEquals(Alert.NONE, d.alert);
        d = BatteryAlertLogic.evaluate(15, false, d.fullAnnounced, d.lowAnnounced);
        assertEquals(Alert.LOW, d.alert);
        d = BatteryAlertLogic.evaluate(12, false, d.fullAnnounced, d.lowAnnounced);
        assertEquals(Alert.NONE, d.alert);
        d = BatteryAlertLogic.evaluate(13, true, d.fullAnnounced, d.lowAnnounced);
        assertFalse(d.lowAnnounced);
        d = BatteryAlertLogic.evaluate(14, false, d.fullAnnounced, d.lowAnnounced);
        assertEquals(Alert.LOW, d.alert);
        assertEquals(Alert.NONE, BatteryAlertLogic.evaluate(-1, false, false, false).alert);
    }

    @Test
    public void batteryPercent() {
        assertEquals(50, BatteryAlertLogic.percent(50, 100));
        assertEquals(100, BatteryAlertLogic.percent(255, 255));
        assertEquals(-1, BatteryAlertLogic.percent(-1, 100));
    }

    @Test
    public void sizes() {
        assertEquals("23 GB", DeviceText.size(23_412_000_000L, false));
        assertEquals("3.5 GB", DeviceText.size(3_480_000_000L, false));
        assertEquals("812 MB", DeviceText.size(812_000_000L, false));
        assertEquals("64 ஜிபி", DeviceText.size(64_000_000_000L, true));
        assertEquals(75, DeviceText.percentUsed(100, 25));
        assertEquals(0, DeviceText.percentUsed(0, 0));
    }

    @Test
    public void batteryWords() {
        assertEquals("good", DeviceText.health(2, false));
        assertNull(DeviceText.health(1, false));
        assertEquals("32.5", DeviceText.celsius(325));
        assertEquals("30", DeviceText.celsius(300));
        assertEquals(DeviceText.Heat.HOT, DeviceText.heat(460));
        assertEquals(DeviceText.Heat.WARM, DeviceText.heat(420));
        assertEquals(DeviceText.Heat.NORMAL, DeviceText.heat(330));
        assertEquals(DeviceText.Heat.COLD, DeviceText.heat(50));
        assertEquals("4.12", DeviceText.volts(4120));
        assertEquals("4.1", DeviceText.volts(4100));
    }

    @Test
    public void phoneWords() {
        assertEquals("1 October 2026", DeviceText.patchDate("2026-10-01", false));
        assertEquals("2026 அக்டோபர் 1", DeviceText.patchDate("2026-10-01", true));
        assertNull(DeviceText.patchDate("garbage", false));
        assertEquals("16", DeviceText.release("16.0"));
        assertEquals("8.1", DeviceText.release("8.1"));
        assertEquals("5G", DeviceText.generation(20));
        assertEquals("4G", DeviceText.generation(13));
        assertNull(DeviceText.generation(0));
        assertEquals("excellent", DeviceText.signal(4, false));
        assertEquals(4, DeviceText.wifiBars(-50));
        assertEquals(0, DeviceText.wifiBars(-110));
    }

    @Test
    public void networkWords() {
        assertEquals("HomeNet", DeviceText.ssid("\"HomeNet\""));
        assertNull(DeviceText.ssid("<unknown ssid>"));
        assertEquals("110.226.113.203", DeviceText.ipFromJson("{\"ip\":\"110.226.113.203\"}"));
        assertNull(DeviceText.ipFromJson(null));
        assertNull(DeviceText.ipFromJson("<html>"));
        assertEquals("192 dot 168 dot 1 dot 5", DeviceText.speakIp("192.168.1.5", false));
        assertTrue(DeviceText.isPrivateIpv4("192.168.1.5"));
        assertTrue(DeviceText.isPrivateIpv4("172.20.0.1"));
        assertTrue(DeviceText.isPrivateIpv4("100.72.1.1"));
        assertFalse(DeviceText.isPrivateIpv4("110.226.113.203"));
    }
}
