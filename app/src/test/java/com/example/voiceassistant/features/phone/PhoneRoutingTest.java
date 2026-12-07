package com.example.voiceassistant.features.phone;

import static org.junit.Assert.fail;

import com.example.voiceassistant.answers.QueryRewriter;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.FeatureRegistry;
import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Routing for the phone feature against the real registry: its phrases must reach PhoneFeature
 * (no earlier feature steals them), and common commands owned by other features or the built-ins
 * must never match it.
 */
public class PhoneRoutingTest {

    /** Same steps as SpeechProcessor before routing: normalize, " dot " to ".", then clean. */
    private static String prepare(String spoken) {
        String normalized = TextMatcher.normalize(spoken.replaceAll("(?<=\\d),(?=\\d)", "")).replace(" dot ", ".");
        return QueryRewriter.clean(normalized);
    }

    private static String firstMatch(String command) {
        for (boolean early : new boolean[] {true, false}) {
            for (Feature f : FeatureRegistry.all()) {
                if (f.overridesBuiltIns() != early) continue;
                if (f.matches(command)) return f.getClass().getSimpleName();
            }
        }
        return null;
    }

    private static final String[] OURS = {
            "Turn on hotspot", "Can you turn on the mobile hotspot please", "switch off wi-fi hotspot",
            "enable NFC", "turn on airplane mode", "put the phone in flight mode", "turn on battery saver",
            "turn on dark mode", "switch to light mode", "turn on location", "turn off GPS", "is my location on",
            "is airplane mode on", "cast my screen to the TV", "turn on VPN",
            "open display settings", "open sound settings", "open battery settings", "developer options",
            "change my wallpaper", "turn on auto rotate", "lock the screen rotation", "set screen timeout to 2 minutes",
            "keep the screen on longer", "set the volume to 40 percent", "max volume", "ring volume to 5",
            "alarm volume up", "what's the volume", "take a photo", "take a selfie", "record a video",
            "split screen", "exit split screen", "uninstall Candy Crush", "app info for WhatsApp", "force stop Chrome",
            "clear the cache of YouTube", "how much mobile data have I used today", "data usage this month",
            "what's on my clipboard", "copy that", "copy my location", "copy my number", "clear the clipboard",
            "book a cab to the airport", "call a cab", "get me an auto", "order food", "order biryani on Swiggy",
            "show my downloads",
    };

    /** Owned by other features or the built-ins: PhoneFeature must not match any of them. */
    private static final String[] OTHERS = {
            "volume up", "volume down", "mute", "turn up the volume", "louder", "increase the volume",
            "turn on wifi", "turn off wifi", "turn on bluetooth", "turn on mobile data", "turn on the torch",
            "turn off the light", "battery", "battery health", "how much battery is left", "battery alerts on",
            "open camera", "open settings", "open WhatsApp", "open YouTube", "call Ravi", "call Amma",
            "send a message to Ravi", "send a WhatsApp to Priya saying I'm late", "take a screenshot",
            "lock the phone", "go home", "go back", "recent apps", "how much storage is left", "how much RAM is free",
            "turn on do not disturb", "silent mode", "vibrate mode", "brightness to 50 percent", "is the internet working",
            "which wifi am I on", "share my location with Ravi", "where am I", "what's my location", "navigate to the airport",
            "how far is the airport", "remind me to book a cab at 6 pm", "set an alarm for 6 am", "set a timer for 5 minutes",
            "play some music", "pause the music", "next song", "what's the weather", "read my notifications",
            "show photos from last Sunday", "scan this QR code", "read this text with the camera", "add milk to my shopping list",
            "I spent 200 rupees on food", "how much did I spend on food this month", "delete the last expense",
            "remove milk from my shopping list", "clear my notes", "read my notes", "save a new contact Ravi 98765 43210",
            "what is Ravi's number", "pay 500 rupees to Ravi", "what did I miss", "read my emails", "what time is it",
            "what's the date", "good night", "who am I", "what is my mobile number", "my mobile number is 98765 43210",
            "what is a hotspot", "how do I turn on hotspot", "how to take a selfie", "what is NFC", "stop", "cancel",
            "start the stopwatch", "stop the stopwatch", "start recording", "record a voice note", "translate hello to Tamil",
            "turn on driving mode", "I'm in a meeting", "read this screen", "what's on my screen", "help",
            "tell me a joke", "what's the news", "send my location to my emergency contacts", "SOS",
    };

    @Test
    public void phonePhrasesReachPhoneFeature() {
        List<String> bad = new ArrayList<>();
        for (String s : OURS) {
            String c = prepare(s);
            String got = firstMatch(c);
            if (!"PhoneFeature".equals(got)) bad.add("\"" + s + "\" (" + c + ") -> " + got);
        }
        if (!bad.isEmpty()) fail("Not routed to PhoneFeature:\n" + String.join("\n", bad));
    }

    @Test
    public void otherCommandsAreNotStolen() {
        PhoneFeature phone = new PhoneFeature();
        List<String> bad = new ArrayList<>();
        for (String s : OTHERS) {
            String c = prepare(s);
            if (phone.matches(c)) bad.add("\"" + s + "\" (" + c + ") -> " + PhoneCommand.parse(c));
        }
        if (!bad.isEmpty()) fail("PhoneFeature stole:\n" + String.join("\n", bad));
    }
}
