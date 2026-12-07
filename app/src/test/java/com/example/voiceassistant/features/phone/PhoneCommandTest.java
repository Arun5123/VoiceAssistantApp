package com.example.voiceassistant.features.phone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class PhoneCommandTest {

    private static String parse(String s) {
        PhoneCommand c = PhoneCommand.parse(s);
        return c == null ? null : c.toString();
    }

    @Test
    public void parsesEveryKind() {
        Map<String, String> cases = new LinkedHashMap<>();
        // toggles
        cases.put("turn on hotspot", "TOGGLE:HOTSPOT+");
        cases.put("turn on the mobile hotspot", "TOGGLE:HOTSPOT+");
        cases.put("switch off wifi hotspot", "TOGGLE:HOTSPOT-");
        cases.put("share my internet with my laptop", "TOGGLE:HOTSPOT+");
        cases.put("enable nfc", "TOGGLE:NFC+");
        cases.put("nfc off", "TOGGLE:NFC-");
        cases.put("turn on airplane mode", "TOGGLE:AIRPLANE+");
        cases.put("put the phone in flight mode", "TOGGLE:AIRPLANE+");
        cases.put("take the phone out of airplane mode", "TOGGLE:AIRPLANE-");
        cases.put("turn on battery saver", "TOGGLE:BATTERY_SAVER+");
        cases.put("turn off power saving mode", "TOGGLE:BATTERY_SAVER-");
        cases.put("save battery", "TOGGLE:BATTERY_SAVER+");
        cases.put("turn on dark mode", "TOGGLE:DARK_MODE+");
        cases.put("switch to light mode", "TOGGLE:DARK_MODE-");
        cases.put("night mode on", "TOGGLE:DARK_MODE+");
        cases.put("turn on location", "TOGGLE:LOCATION+");
        cases.put("turn off gps", "TOGGLE:LOCATION-");
        cases.put("open location settings", "TOGGLE:LOCATION");
        cases.put("hotspot settings", "TOGGLE:HOTSPOT");
        cases.put("cast my screen to the tv", "TOGGLE:CAST+");
        cases.put("turn on screen mirroring", "TOGGLE:CAST+");
        cases.put("turn on vpn", "TOGGLE:VPN+");
        cases.put("is airplane mode on", "TOGGLE_STATUS:AIRPLANE");
        cases.put("is my location on", "TOGGLE_STATUS:LOCATION");
        cases.put("is dark mode enabled", "TOGGLE_STATUS:DARK_MODE");
        cases.put("am i on vpn", "TOGGLE_STATUS:VPN");
        cases.put("is battery saver on", "TOGGLE_STATUS:BATTERY_SAVER");
        // settings pages
        cases.put("open display settings", "SETTINGS_PAGE:DISPLAY");
        cases.put("sound settings", "SETTINGS_PAGE:SOUND");
        cases.put("open battery settings", "SETTINGS_PAGE:BATTERY");
        cases.put("open developer options", "SETTINGS_PAGE:DEVELOPER");
        cases.put("take me to accessibility settings", "SETTINGS_PAGE:ACCESSIBILITY");
        cases.put("open data usage settings", "SETTINGS_PAGE:DATA_USAGE");
        cases.put("change my wallpaper", "SETTINGS_PAGE:WALLPAPER");
        cases.put("open date and time settings", "SETTINGS_PAGE:DATE_TIME");
        cases.put("open keyboard settings", "SETTINGS_PAGE:KEYBOARD");
        // rotate
        cases.put("turn on auto rotate", "ROTATE_ON");
        cases.put("auto rotation off", "ROTATE_OFF");
        cases.put("lock the screen rotation", "ROTATE_OFF");
        cases.put("is auto rotate on", "ROTATE_STATUS");
        // timeout
        cases.put("set screen timeout to 2 minutes", "TIMEOUT_SET(120)");
        cases.put("screen timeout 30 seconds", "TIMEOUT_SET(30)");
        cases.put("keep the screen on for 10 minutes", "TIMEOUT_SET(600)");
        cases.put("keep the screen on longer", "TIMEOUT_ASK");
        cases.put("what's my screen timeout", "TIMEOUT_STATUS");
        // volume
        cases.put("set the volume to 40 percent", "VOLUME_SET:MEDIA(40%)");
        cases.put("volume 70%", "VOLUME_SET:MEDIA(70%)");
        cases.put("ring volume to 5", "VOLUME_SET:RING(5)");
        cases.put("set alarm volume to max", "VOLUME_SET:ALARM(100%)");
        cases.put("max volume", "VOLUME_SET:MEDIA(100%)");
        cases.put("full ringtone volume", "VOLUME_SET:RING(100%)");
        cases.put("alarm volume up", "VOLUME_STEP:ALARM(1)");
        cases.put("decrease the ringtone volume", "VOLUME_STEP:RING(-1)");
        cases.put("what's the volume", "VOLUME_STATUS:null");
        cases.put("what is the alarm volume", "VOLUME_STATUS:ALARM");
        // camera
        cases.put("take a photo", "PHOTO");
        cases.put("click a picture", "PHOTO");
        cases.put("take a selfie", "SELFIE");
        cases.put("open the front camera", "SELFIE");
        cases.put("record a video", "VIDEO");
        // split
        cases.put("split screen", "SPLIT_SCREEN");
        cases.put("exit split screen", "SPLIT_SCREEN");
        // apps
        cases.put("uninstall candy crush", "UNINSTALL \"candy crush\"");
        cases.put("remove the facebook app from my phone", "UNINSTALL \"facebook\"");
        cases.put("app info for whatsapp", "APP_INFO \"whatsapp\"");
        cases.put("open instagram app info", "APP_INFO \"instagram\"");
        cases.put("force stop chrome", "FORCE_STOP \"chrome\"");
        cases.put("clear the cache of youtube", "CLEAR_CACHE \"youtube\"");
        cases.put("clear chrome cache", "CLEAR_CACHE \"chrome\"");
        // data
        cases.put("how much mobile data have i used today", "DATA_USAGE:mobile:TODAY");
        cases.put("how much data did i use this month", "DATA_USAGE:mobile:MONTH");
        cases.put("wifi data usage this week", "DATA_USAGE:wifi:WEEK");
        cases.put("data usage", "DATA_USAGE:mobile:null");
        // clipboard
        cases.put("what's on my clipboard", "CLIP_READ");
        cases.put("read my clipboard", "CLIP_READ");
        cases.put("copy that", "CLIP_COPY_REPLY");
        cases.put("copy your answer", "CLIP_COPY_REPLY");
        cases.put("copy my location", "CLIP_COPY_LOCATION");
        cases.put("copy my number", "CLIP_COPY_NUMBER");
        cases.put("clear the clipboard", "CLIP_CLEAR");
        // cab & food
        cases.put("book a cab to the airport", "CAB \"airport\"");
        cases.put("call a cab", "CAB");
        cases.put("get me an auto", "CAB");
        cases.put("book an uber to central station", "CAB \"central station\" @uber");
        cases.put("book a cab on ola", "CAB @ola");
        cases.put("i need a taxi", "CAB");
        cases.put("order food", "FOOD");
        cases.put("order biryani on swiggy", "FOOD \"biryani\" @swiggy");
        cases.put("order pizza", "FOOD \"pizza\"");
        cases.put("order paneer butter masala from zomato", "FOOD \"paneer butter masala\" @zomato");
        // downloads
        cases.put("show my downloads", "DOWNLOADS");
        cases.put("open downloads", "DOWNLOADS");
        List<String> bad = new ArrayList<>();
        for (Map.Entry<String, String> e : cases.entrySet()) {
            String got = parse(e.getKey());
            if (!e.getValue().equals(got)) bad.add("\"" + e.getKey() + "\" -> " + got + " (want " + e.getValue() + ")");
        }
        if (!bad.isEmpty()) fail(String.join("\n", bad));
    }

    @Test
    public void leavesOtherThingsAlone() {
        String[] notOurs = {
                "what is a hotspot", "how do i turn on hotspot", "how to take a selfie", "what is nfc",
                "volume up", "volume down", "mute", "turn up the volume", "louder",
                "turn on wifi", "turn on bluetooth", "turn on mobile data", "turn on the torch", "turn off the light",
                "battery", "battery health", "how much battery is left",
                "open camera", "open settings", "open whatsapp", "open whatsapp settings",
                "call ravi", "call amma", "send a message to ravi",
                "take a screenshot", "lock the phone", "go home", "recent apps", "how much storage is left",
                "turn on do not disturb", "silent mode", "brightness to 50 percent",
                "share my location with ravi", "where am i", "what is my location", "navigate to the airport",
                "remind me to book a cab at 6 pm", "set an alarm for 6 am", "set a timer for 5 minutes",
                "play some music", "what's the weather", "read my notifications",
                "show photos from last sunday", "scan this qr code", "read this text with the camera",
                "add milk to my shopping list", "i spent 200 rupees on food", "how much did i spend on food this month",
                "delete the last expense", "remove milk from my list", "clear my notes", "clear the cache",
                "copy", "what did i ask you earlier", "save a new contact ravi 98765 43210",
                "book a table for two", "order a new phone cover on amazon", "uninstall", "split the bill",
                "what is the meaning of hotspot", "location of the eiffel tower", "keep calm",
                "turn off the screen", "screen off", "what time is it", "good night"
        };
        List<String> bad = new ArrayList<>();
        for (String s : notOurs) {
            String got = parse(s);
            if (got != null) bad.add("\"" + s + "\" -> " + got);
        }
        if (!bad.isEmpty()) fail(String.join("\n", bad));
    }

    @Test
    public void durations() {
        assertEquals(120, PhoneCommand.seconds("2 minutes"));
        assertEquals(30, PhoneCommand.seconds("half a minute"));
        assertEquals(15, PhoneCommand.seconds("15 seconds"));
        assertEquals(300, PhoneCommand.seconds("five minutes"));
        assertEquals(60, PhoneCommand.seconds("one min"));
        assertEquals(0, PhoneCommand.seconds("longer"));
    }

    @Test
    public void bareNumbersAboveFifteenArePercent() {
        PhoneCommand c = PhoneCommand.parse("volume to 60");
        assertEquals(60, c.value);
        assertEquals(true, c.percent);
        c = PhoneCommand.parse("set media volume to 8");
        assertEquals(8, c.value);
        assertEquals(false, c.percent);
    }

    @Test
    public void nullAndEmpty() {
        assertNull(PhoneCommand.parse(null));
        assertNull(PhoneCommand.parse(""));
        assertNull(PhoneCommand.parse("jarvis"));
    }
}
