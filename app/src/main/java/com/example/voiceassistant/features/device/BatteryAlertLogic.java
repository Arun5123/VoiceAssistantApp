package com.example.voiceassistant.features.device;

/**
 * Decides when to announce "fully charged" and "battery low" (pure Java, unit-tested). Each alert
 * fires once: "full" re-arms once the level drops below 95%, "low" re-arms after the
 * phone is plugged in, so it is said once per discharge.
 */
public final class BatteryAlertLogic {
    private BatteryAlertLogic() {}

    public static final int LOW_PERCENT = 15;
    public static final int FULL_PERCENT = 100;
    private static final int FULL_REARM_PERCENT = 95;

    public enum Alert { NONE, FULL, LOW }

    /** Result: what to say plus the flags to store for the next battery event. */
    public static final class Decision {
        public final Alert alert;
        public final boolean fullAnnounced;
        public final boolean lowAnnounced;

        Decision(Alert alert, boolean fullAnnounced, boolean lowAnnounced) {
            this.alert = alert;
            this.fullAnnounced = fullAnnounced;
            this.lowAnnounced = lowAnnounced;
        }
    }

    public static Decision evaluate(int percent, boolean plugged, boolean fullAnnounced, boolean lowAnnounced) {
        if (percent < 0) return new Decision(Alert.NONE, fullAnnounced, lowAnnounced);
        boolean full = fullAnnounced;
        boolean low = lowAnnounced;
        if (plugged) {
            low = false;
            if (percent >= FULL_PERCENT && !full) return new Decision(Alert.FULL, true, false);
            if (percent < FULL_REARM_PERCENT) full = false;
            return new Decision(Alert.NONE, full, false);
        }
        if (percent < FULL_REARM_PERCENT) full = false;
        if (percent <= LOW_PERCENT && !low) return new Decision(Alert.LOW, full, true);
        return new Decision(Alert.NONE, full, low);
    }

    /** Level as a percent from the battery intent's level/scale extras. */
    public static int percent(int level, int scale) {
        if (level < 0 || scale <= 0) return -1;
        return (int) Math.round(level * 100.0 / scale);
    }
}
