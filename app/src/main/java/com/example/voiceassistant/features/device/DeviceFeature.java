package com.example.voiceassistant.features.device;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

/**
 * Phone controls and status in the normal pass: ringer, Do Not Disturb, brightness, screenshot,
 * lock, home/back/recents, quick settings, power menu, storage, RAM, phone info, IP address.
 * Phrases the built-ins would grab ("ring mode", "battery health", "which wifi") are in
 * {@link DeviceEarlyFeature}.
 */
public class DeviceFeature implements Feature {
    @Override
    public String id() {
        return "device";
    }

    @Override
    public boolean matches(String command) {
        DeviceCommand cmd = DeviceCommand.parse(command);
        return cmd != null && !cmd.early;
    }

    @Override
    public void handle(Conversation c, String command) {
        DeviceCommand cmd = DeviceCommand.parse(command);
        if (cmd == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        DeviceActions.run(c, cmd);
    }
}
