package com.example.voiceassistant.features.karaoke;

/** Pure rule: heavy karaoke work waits when the battery is low and the phone is not charging. */
public final class BatteryGate {
    private BatteryGate() {
    }

    public static final int MIN_PERCENT = 20;

    public static boolean shouldPause(int percent, boolean charging) {
        return !charging && percent >= 0 && percent < MIN_PERCENT;
    }
}
