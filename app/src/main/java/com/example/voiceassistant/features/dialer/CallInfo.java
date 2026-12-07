package com.example.voiceassistant.features.dialer;

/** One call as the screen needs it (immutable). */
public final class CallInfo {
    public final String key;
    public final CallKind kind;
    public final String number;
    public final String name;
    public final boolean incoming;
    /** Epoch millis when the call became ACTIVE, 0 until then. */
    public final long connectedAt;
    public final boolean canHold;

    public CallInfo(String key, CallKind kind, String number, String name, boolean incoming, long connectedAt, boolean canHold) {
        this.key = key == null ? "" : key;
        this.kind = kind == null ? CallKind.NEW : kind;
        this.number = number == null ? "" : number;
        this.name = name == null ? "" : name;
        this.incoming = incoming;
        this.connectedAt = connectedAt;
        this.canHold = canHold;
    }

    public CallInfo withKind(CallKind k, long now) {
        long at = connectedAt;
        if (k == CallKind.ACTIVE && at == 0) at = now;
        return new CallInfo(key, k, number, name, incoming, at, canHold);
    }

    /** The name, else the number, else a blank for the caller to replace with its own "unknown". */
    public String title() {
        return !name.trim().isEmpty() ? name.trim() : number.trim();
    }
}
