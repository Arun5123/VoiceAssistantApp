package com.example.voiceassistant.features.phone;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

/**
 * Everyday phone tasks nothing else covered: hotspot / NFC / airplane mode / battery saver / dark mode /
 * location / casting / VPN switches (opens the right switch; Android won't let apps flip them),
 * settings pages, auto-rotate, screen timeout, volume levels per stream, camera (photo, selfie, video),
 * split screen, uninstall / app info / force stop / clear cache, data usage, clipboard, booking a cab,
 * ordering food and downloads. See {@link PhoneCommand} for what the user can say.
 *
 * <p>Runs in the early pass because some phrases contain built-in keywords ("battery saver" -> BATTERY,
 * "call a cab" -> CALL, "light mode" -> TORCH, "wifi hotspot" -> WIFI, "stop split screen" -> STOP).
 * Every pattern is anchored to the whole utterance, so plain "volume up", "turn on wifi", "call Ravi",
 * "open camera" and "battery" still reach the built-ins (see PhoneRoutingTest).
 */
public class PhoneFeature implements Feature {
    @Override
    public String id() {
        return "phone";
    }

    @Override
    public boolean matches(String command) {
        return PhoneCommand.parse(command) != null;
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        PhoneCommand cmd = PhoneCommand.parse(command);
        if (cmd == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        PhoneActions.run(c, cmd);
    }
}
