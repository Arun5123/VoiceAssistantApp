package com.example.voiceassistant.features.device;

import com.example.voiceassistant.utils.Conversation;

/**
 * The device phrases that must run before the built-ins: "battery health/temperature" and
 * "battery alerts" (the BATTERY built-in only says the percent), "which wifi am I on" /
 * "connected to wifi" (the WIFI built-in opens the Wi-Fi panel), "network status", "ring mode"
 * (the CALL built-in hears "ring") and "open the notification panel" (the notification reader).
 */
public class DeviceEarlyFeature extends DeviceFeature {
    @Override
    public String id() {
        return "device_status";
    }

    @Override
    public boolean matches(String command) {
        DeviceCommand cmd = DeviceCommand.parse(command);
        return cmd != null && cmd.early;
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        super.handle(c, command);
    }
}
