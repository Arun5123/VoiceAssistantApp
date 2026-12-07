package com.example.voiceassistant.features.friend;

/**
 * When Jarvis must stay quiet: driving, busy or in a meeting, focus, a call, Do Not Disturb, an
 * auto-reply session, the screen off while it would be speaking, and the night. Pure; {@link FriendGate}
 * fills in the state from the phone.
 */
final class GateRules {
    private GateRules() {}

    static final class State {
        boolean driving, busy, focus, inCall, dnd, autoReply, notIdle, nudgesOff;
        int hour = 12;
    }

    /** Why not, or null when it is fine to speak. {@code nightOk}: the late-night nudge itself may use the night hours. */
    static String blocker(State s, boolean nightOk) {
        if (s.inCall) return "call";
        if (s.driving) return "driving";
        if (s.busy) return "busy";
        if (s.focus) return "focus";
        if (s.autoReply) return "auto-reply";
        if (s.dnd) return "dnd";
        if (s.notIdle) return "not idle";
        if (!nightOk && (s.hour >= 23 || s.hour < 7)) return "night";
        return null;
    }
}
