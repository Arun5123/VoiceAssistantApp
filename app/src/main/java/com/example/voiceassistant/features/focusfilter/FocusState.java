package com.example.voiceassistant.features.focusfilter;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;

/** The focus filter's own period ("focus mode for 2 hours"): on, since when, until when. */
final class FocusState {
    private static final String KEY_ON = "focus_on";
    private static final String KEY_START = "focus_start";
    private static final String KEY_UNTIL = "focus_until";

    final boolean on;
    final long start;
    final long until;

    private FocusState(boolean on, long start, long until) {
        this.on = on;
        this.start = start;
        this.until = until;
    }

    static FocusState load(Context ctx) {
        JsonStore s = JsonStore.of(ctx, MessageLog.STORE);
        return new FocusState(s.flag(KEY_ON, false), s.number(KEY_START, 0), s.number(KEY_UNTIL, 0));
    }

    static void save(Context ctx, boolean on, long start, long until) {
        JsonStore s = JsonStore.of(ctx, MessageLog.STORE);
        s.put(KEY_START, start);
        s.put(KEY_UNTIL, until);
        s.put(KEY_ON, on);
    }

    boolean activeAt(long now) {
        return on && now < until;
    }
}
