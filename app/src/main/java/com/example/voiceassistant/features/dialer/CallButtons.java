package com.example.voiceassistant.features.dialer;

/** Which in-call buttons are usable for a call in a given state. Pure. */
public final class CallButtons {
    public final boolean answer;
    public final boolean decline;
    public final boolean mute;
    public final boolean speaker;
    public final boolean keypad;
    public final boolean hold;
    public final boolean swap;
    public final boolean end;
    /** The hold button shows "Resume" instead of "Hold". */
    public final boolean holdIsResume;

    private CallButtons(boolean answer, boolean decline, boolean mute, boolean speaker, boolean keypad, boolean hold, boolean swap, boolean end, boolean resume) {
        this.answer = answer;
        this.decline = decline;
        this.mute = mute;
        this.speaker = speaker;
        this.keypad = keypad;
        this.hold = hold;
        this.swap = swap;
        this.end = end;
        this.holdIsResume = resume;
    }

    /** {@code hasHeldOther}: another call is on hold (so swap is possible). */
    public static CallButtons forCall(CallKind kind, boolean canHold, boolean hasHeldOther) {
        if (kind == null) return new CallButtons(false, false, false, false, false, false, false, false, false);
        switch (kind) {
            case RINGING:
                return new CallButtons(true, true, false, false, false, false, false, false, false);
            case DIALING:
                return new CallButtons(false, false, true, true, false, false, false, true, false);
            case ACTIVE:
                return new CallButtons(false, false, true, true, true, canHold, hasHeldOther, true, false);
            case HOLDING:
                return new CallButtons(false, false, false, true, false, canHold, false, true, true);
            case PICK_SIM:
                return new CallButtons(false, false, false, false, false, false, false, true, false);
            case DISCONNECTING:
            case DISCONNECTED:
            case NEW:
            default:
                return new CallButtons(false, false, false, false, false, false, false, false, false);
        }
    }
}
