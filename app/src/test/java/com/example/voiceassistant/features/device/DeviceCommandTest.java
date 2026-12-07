package com.example.voiceassistant.features.device;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.device.DeviceCommand.Kind;

import org.junit.Test;

public class DeviceCommandTest {

    private static void kind(String command, Kind expected) {
        DeviceCommand cmd = DeviceCommand.parse(command);
        assertTrue("no match: " + command, cmd != null);
        assertEquals(command, expected, cmd.kind);
    }

    private static boolean early(String command) {
        return DeviceCommand.parse(command).early;
    }

    @Test
    public void ringer() {
        kind("silent mode", Kind.RINGER_SILENT);
        kind("put my phone on silent", Kind.RINGER_SILENT);
        kind("vibrate mode", Kind.RINGER_VIBRATE);
        kind("put the phone on vibrate", Kind.RINGER_VIBRATE);
        kind("normal mode", Kind.RINGER_NORMAL);
        kind("ring mode", Kind.RINGER_NORMAL);
        kind("turn off silent mode", Kind.RINGER_NORMAL);
        kind("is my phone on silent", Kind.RINGER_QUERY);
        assertTrue("ring is a CALL keyword", early("ring mode"));
        assertFalse(early("silent mode"));
    }

    @Test
    public void dnd() {
        kind("turn on do not disturb", Kind.DND_ON);
        kind("turn off dnd", Kind.DND_OFF);
        kind("is do not disturb on", Kind.DND_QUERY);
        assertTrue("stop is a STOP keyword", early("stop dnd"));
        assertFalse(early("turn on do not disturb"));
    }

    @Test
    public void brightness() {
        DeviceCommand c = DeviceCommand.parse("brightness 50 percent");
        assertEquals(Kind.BRIGHT_SET, c.kind);
        assertEquals(50, c.value);
        assertEquals(30, DeviceCommand.parse("set brightness to 30").value);
        kind("increase brightness", Kind.BRIGHT_UP);
        kind("decrease brightness", Kind.BRIGHT_DOWN);
        kind("screen is too dark", Kind.BRIGHT_UP);
        kind("maximum brightness", Kind.BRIGHT_MAX);
        kind("brightness 100 percent", Kind.BRIGHT_MAX);
        kind("minimum brightness", Kind.BRIGHT_MIN);
        kind("turn on auto brightness", Kind.BRIGHT_AUTO_ON);
        kind("turn off adaptive brightness", Kind.BRIGHT_AUTO_OFF);
        kind("what is the brightness", Kind.BRIGHT_QUERY);
        assertTrue(DeviceCommand.parse("increase brightness").changesSettings());
    }

    @Test
    public void systemActions() {
        kind("take a screenshot", Kind.SCREENSHOT);
        kind("screenshot", Kind.SCREENSHOT);
        kind("lock my phone", Kind.LOCK);
        kind("lock the screen", Kind.LOCK);
        kind("go home", Kind.HOME);
        kind("go back", Kind.BACK);
        kind("show recent apps", Kind.RECENTS);
        kind("open notifications", Kind.NOTIFICATION_PANEL);
        kind("open quick settings", Kind.QUICK_SETTINGS);
        kind("power menu", Kind.POWER_MENU);
        assertTrue(early("open notifications"));
        assertFalse(DeviceCommand.parse("take a screenshot").changesSettings());
    }

    @Test
    public void status() {
        kind("how much storage is left", Kind.STORAGE);
        kind("how much ram", Kind.RAM);
        kind("phone info", Kind.PHONE_INFO);
        kind("which android version", Kind.ANDROID_VERSION);
        kind("battery health", Kind.BATTERY_HEALTH);
        kind("battery temperature", Kind.BATTERY_TEMP);
        kind("am i connected to the internet", Kind.INTERNET);
        kind("network status", Kind.NETWORK_STATUS);
        kind("which wifi am i on", Kind.WIFI_NAME);
        kind("what's my ip", Kind.IP);
        kind("what's my ip address", Kind.IP);
        assertTrue(early("battery health"));
        assertTrue(early("battery temperature"));
        assertTrue(early("am i connected to the internet"));
        assertTrue(early("network status"));
        assertTrue(early("which wifi am i on"));
        assertFalse(early("how much storage is left"));
        assertFalse(early("phone info"));
    }

    @Test
    public void batteryAlerts() {
        kind("turn on battery alerts", Kind.ALERTS_ON);
        kind("turn off battery alerts", Kind.ALERTS_OFF);
        kind("stop battery notifications", Kind.ALERTS_OFF);
        kind("are battery alerts on", Kind.ALERTS_STATUS);
        assertTrue(early("turn on battery alerts"));
    }

    @Test
    public void leavesOtherCommandsAlone() {
        assertNull(DeviceCommand.parse("battery"));
        assertNull(DeviceCommand.parse("what's the battery level"));
        assertNull(DeviceCommand.parse("turn on wifi"));
        assertNull(DeviceCommand.parse("call amma"));
        assertNull(DeviceCommand.parse("remind me to put my phone on silent at 9 pm"));
        assertNull(DeviceCommand.parse("how do i take a screenshot"));
        assertNull(DeviceCommand.parse("open my screenshots"));
        assertNull(DeviceCommand.parse("google drive storage"));
        assertNull(DeviceCommand.parse("volume up"));
        assertNull(DeviceCommand.parse("turn on the torch"));
        assertNull(DeviceCommand.parse("read my notifications"));
        assertNull(DeviceCommand.parse("speak in normal voice mode"));
        assertNull(DeviceCommand.parse("what is the weather"));
        assertNull(DeviceCommand.parse("open whatsapp"));
        assertNull(DeviceCommand.parse(null));
    }

    @Test
    public void reviewFixes() {
        kind("why is my phone so hot", Kind.BATTERY_TEMP);
        assertTrue(early("why is my phone so hot"));
        assertNull(DeviceCommand.parse("why is the sky blue"));
        kind("which network am i on", Kind.WIFI_NAME);
        kind("what wifi am i connected to", Kind.WIFI_NAME);
        assertNull(DeviceCommand.parse("which network is best in chennai"));
        assertNull(DeviceCommand.parse("what is the brightness of the sun"));
        kind("what is the brightness of the screen", Kind.BRIGHT_QUERY);
        assertNull(DeviceCommand.parse("what is the ip address of google"));
        assertNull(DeviceCommand.parse("take me home"));
        kind("go to the home screen", Kind.HOME);
    }
}
