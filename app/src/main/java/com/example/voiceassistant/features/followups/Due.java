package com.example.voiceassistant.features.followups;

import java.time.LocalDateTime;

/**
 * When a promise falls due: {@link #at} is the deadline. {@link #timed} is true when a clock time
 * was given ("by 5 pm", "in 2 hours"); a bare day ("by Friday") means that day's evening (7 PM).
 * {@link #vague} marks "soon" / "later" / "asap" / no time at all, which Jarvis guesses.
 */
public final class Due {
    public final LocalDateTime at;
    public final boolean timed;
    public final boolean vague;

    public Due(LocalDateTime at, boolean timed, boolean vague) {
        this.at = at;
        this.timed = timed;
        this.vague = vague;
    }

    /** When to check whether the promise was kept: half an hour after a clock-time deadline. */
    public LocalDateTime checkAt() {
        return timed && !vague ? at.plusMinutes(30) : at;
    }

    @Override
    public String toString() {
        return at + (timed ? " timed" : "") + (vague ? " vague" : "");
    }
}
