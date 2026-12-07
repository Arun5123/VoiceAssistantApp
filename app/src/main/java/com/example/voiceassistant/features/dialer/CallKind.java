package com.example.voiceassistant.features.dialer;

/** The states of one call, as the screen sees them. Mapped from android.telecom.Call.STATE_* (kept as plain numbers so JVM tests need no Android). */
public enum CallKind {
    NEW, DIALING, RINGING, ACTIVE, HOLDING, DISCONNECTING, DISCONNECTED, PICK_SIM;

    /** Call.STATE_NEW 0, DIALING 1, RINGING 2, HOLDING 3, ACTIVE 4, DISCONNECTED 7, SELECT_PHONE_ACCOUNT 8, CONNECTING 9, DISCONNECTING 10, SIMULATED_RINGING 13. */
    public static CallKind fromCode(int code) {
        switch (code) {
            case 1:
            case 9:
                return DIALING;
            case 2:
            case 13:
                return RINGING;
            case 3:
                return HOLDING;
            case 4:
                return ACTIVE;
            case 7:
                return DISCONNECTED;
            case 8:
                return PICK_SIM;
            case 10:
                return DISCONNECTING;
            default:
                return NEW;
        }
    }

    public boolean live() {
        return this == ACTIVE || this == HOLDING || this == DIALING || this == RINGING || this == DISCONNECTING;
    }
}
