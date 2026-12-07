package com.example.voiceassistant.features.dialer;

/** Audio route choice for the in-call speaker / Bluetooth / earpiece buttons. Route numbers are android.telecom.CallAudioState's. */
public final class AudioRoutes {
    private AudioRoutes() {}

    public static final int EARPIECE = 1;
    public static final int BLUETOOTH = 2;
    public static final int WIRED_HEADSET = 4;
    public static final int SPEAKER = 8;

    /** Which route the speaker button asks for: speaker off goes to the best quiet route (Bluetooth, wired, else earpiece). */
    public static int speakerToggle(int current, int supportedMask) {
        if (current != SPEAKER) return SPEAKER;
        return bestQuiet(supportedMask);
    }

    public static int bestQuiet(int supportedMask) {
        if ((supportedMask & BLUETOOTH) != 0) return BLUETOOTH;
        if ((supportedMask & WIRED_HEADSET) != 0) return WIRED_HEADSET;
        return EARPIECE;
    }

    /** The route button cycles through the supported routes in a fixed order: earpiece/wired, Bluetooth, speaker. */
    public static int next(int current, int supportedMask) {
        int[] order = {EARPIECE, WIRED_HEADSET, BLUETOOTH, SPEAKER};
        int start = 0;
        for (int i = 0; i < order.length; i++) if (order[i] == current) start = i;
        for (int step = 1; step <= order.length; step++) {
            int r = order[(start + step) % order.length];
            if ((supportedMask & r) != 0) return r;
        }
        return current;
    }

    /** More than the earpiece and the speaker to choose from: the screen shows a route button instead of just a speaker button. */
    public static boolean hasHeadsetRoute(int supportedMask) {
        return (supportedMask & (BLUETOOTH | WIRED_HEADSET)) != 0;
    }

    /** The proximity sensor should blank the screen only on the earpiece. */
    public static boolean proximityApplies(int route) {
        return route == EARPIECE;
    }

    public static String label(int route, boolean ta) {
        switch (route) {
            case SPEAKER:
                return ta ? "ஸ்பீக்கர்" : "Speaker";
            case BLUETOOTH:
                return "Bluetooth";
            case WIRED_HEADSET:
                return ta ? "ஹெட்செட்" : "Headset";
            default:
                return ta ? "காது ஸ்பீக்கர்" : "Earpiece";
        }
    }
}
