package com.example.voiceassistant.features.dialer;

import java.util.ArrayList;
import java.util.List;

/**
 * The list of calls and the rules for which one the screen shows. Pure state machine.
 * Foreground call: a lone ringing call; else the active one; else a dialing one; else a held one; else one that is ending.
 * Waiting call: a ringing call while another call is active, held or dialing.
 */
public final class CallBook {
    private final List<CallInfo> calls = new ArrayList<>();

    /** Adds or replaces by key (first sight keeps arrival order). */
    public synchronized void upsert(CallInfo c) {
        for (int i = 0; i < calls.size(); i++) {
            if (calls.get(i).key.equals(c.key)) {
                calls.set(i, c);
                return;
            }
        }
        calls.add(c);
    }

    public synchronized void remove(String key) {
        for (int i = 0; i < calls.size(); i++) {
            if (calls.get(i).key.equals(key)) {
                calls.remove(i);
                return;
            }
        }
    }

    public synchronized void clear() {
        calls.clear();
    }

    public synchronized int size() {
        return calls.size();
    }

    public synchronized boolean isEmpty() {
        return calls.isEmpty();
    }

    public synchronized List<CallInfo> all() {
        return new ArrayList<>(calls);
    }

    public synchronized CallInfo get(String key) {
        for (CallInfo c : calls) if (c.key.equals(key)) return c;
        return null;
    }

    private CallInfo first(CallKind k) {
        for (CallInfo c : calls) if (c.kind == k) return c;
        return null;
    }

    /** The call whose screen is up. */
    public synchronized CallInfo primary() {
        CallInfo c = first(CallKind.ACTIVE);
        if (c == null) c = first(CallKind.DIALING);
        if (c == null) c = first(CallKind.PICK_SIM);
        if (c == null) c = first(CallKind.RINGING);
        if (c == null) c = first(CallKind.HOLDING);
        if (c == null) c = first(CallKind.DISCONNECTING);
        if (c == null) c = first(CallKind.NEW);
        if (c == null && !calls.isEmpty()) c = calls.get(0);
        return c;
    }

    /** A ringing call that is the only live call: the full incoming screen. */
    public synchronized CallInfo incoming() {
        CallInfo r = first(CallKind.RINGING);
        if (r == null) return null;
        for (CallInfo c : calls) {
            if (c != r && (c.kind == CallKind.ACTIVE || c.kind == CallKind.HOLDING || c.kind == CallKind.DIALING)) return null;
        }
        return r;
    }

    /** A ringing call while another call is going. */
    public synchronized CallInfo waiting() {
        CallInfo r = first(CallKind.RINGING);
        if (r == null) return null;
        return incoming() == null ? r : null;
    }

    public synchronized CallInfo held() {
        return first(CallKind.HOLDING);
    }

    public synchronized CallInfo ringing() {
        return first(CallKind.RINGING);
    }

    /** Any call that is not over (the proximity sensor, the keep-alive notification). */
    public synchronized boolean anyLive() {
        for (CallInfo c : calls) if (c.kind.live()) return true;
        return false;
    }
}
