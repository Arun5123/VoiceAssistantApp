package com.example.voiceassistant.features.hud;

import com.example.voiceassistant.utils.TextMatcher;

import java.util.regex.Pattern;

/** "use the HUD look" / "use the friendly look". Whole phrases only; the word "look" or "mode" is always needed. */
public final class HudCommands {
    private HudCommands() {}

    public enum Look { HUD, BUDDY }

    private static final Pattern HUD = TextMatcher.keywords("hud look", "use the hud", "switch to the hud", "switch to hud", "hud mode",
            "technical look", "technical hud", "techy look", "use the technical look", "switch to the technical look", "ஹட் தோற்றம்");
    private static final Pattern BUDDY = TextMatcher.keywords("friendly look", "buddy look", "friendly buddy look", "use the friendly look",
            "switch to the friendly look", "use the buddy", "switch to the buddy", "use the mascot", "mascot look", "friendly face look",
            "நட்பு தோற்றம்");

    public static Look parse(String command) {
        if (command == null) return null;
        String c = TextMatcher.normalize(command);
        if (c.isEmpty()) return null;
        if (TextMatcher.contains(c, BUDDY)) return Look.BUDDY;
        if (TextMatcher.contains(c, HUD)) return Look.HUD;
        return null;
    }
}
