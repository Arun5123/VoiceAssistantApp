package com.example.voiceassistant.features.easy;

/**
 * Batch 17 (P16b): which reply language to use when simple mode or the owner changes it (pure Java, JVM-tested).
 * <ul>
 *   <li>Simple mode on: replies switch to Tamil, unless the owner chose the language himself (then nothing changes).</li>
 *   <li>Simple mode off: the language goes back to what it was, but only if simple mode set it.</li>
 *   <li>The owner's own choice ("reply in English", Settings) always wins and is remembered as his.</li>
 * </ul>
 * Speech speed follows the same idea: simple mode slows the voice, and turning it off restores the old speed only if
 * nobody changed the speed in between.
 */
public final class ReplyLanguage {
    private ReplyLanguage() {}

    /** Who set the current reply language. NONE: the app default, or an older install that never recorded it. */
    public enum Source {
        NONE, OWNER, SIMPLE;

        public String key() {
            return this == OWNER ? "owner" : this == SIMPLE ? "simple" : "";
        }

        public static Source of(String key) {
            if ("owner".equals(key)) return OWNER;
            if ("simple".equals(key)) return SIMPLE;
            return NONE;
        }
    }

    /** The reply language, who set it, and (when simple mode set it) what it was before. */
    public static final class State {
        public final boolean tamil;
        public final Source source;
        public final boolean tamilBefore;

        public State(boolean tamil, Source source, boolean tamilBefore) {
            this.tamil = tamil;
            this.source = source == null ? Source.NONE : source;
            this.tamilBefore = tamilBefore;
        }

        public boolean sameAs(State o) {
            return o != null && tamil == o.tamil && source == o.source && tamilBefore == o.tamilBefore;
        }

        @Override
        public String toString() {
            return (tamil ? "ta" : "en") + "/" + source + "/before=" + (tamilBefore ? "ta" : "en");
        }
    }

    /** Simple mode was turned on. */
    public static State simpleOn(State s) {
        if (s.source == Source.OWNER) return s; // the owner chose; never override
        if (s.tamil) return s; // already Tamil (by default or by simple mode): nothing to restore later
        return new State(true, Source.SIMPLE, false);
    }

    /** Simple mode was turned off. */
    public static State simpleOff(State s) {
        if (s.source != Source.SIMPLE) return s; // the owner set it (or nobody did): keep it
        return new State(s.tamilBefore, Source.NONE, s.tamilBefore);
    }

    /**
     * The owner set the language. {@code spoken}: said out loud ("reply in English"), always his choice. Not spoken (the
     * Settings screen saves every field on each save): only a real change counts, so saving Settings while simple mode
     * has Tamil on does not turn simple mode's Tamil into the owner's choice.
     */
    public static State owner(State s, boolean wantTamil, boolean spoken) {
        if (!spoken && wantTamil == s.tamil) return s;
        return new State(wantTamil, Source.OWNER, wantTamil);
    }

    // ---------------------------------------------------------------- speech speed

    /** The speed simple mode uses. */
    public static final float SIMPLE_RATE = 0.8f;

    /** The rate to set when simple mode turns on, or a negative number to leave it (already this slow or slower). */
    public static float slowerRate(float current) {
        return current > SIMPLE_RATE + 0.001f ? SIMPLE_RATE : -1f;
    }

    /**
     * The rate to restore when simple mode turns off, or a negative number to leave it: only when simple mode slowed the
     * voice and the speed is still the one it set (the owner did not say "faster" or "slower" in between).
     */
    public static float restoreRate(boolean slowed, float current, float before) {
        if (!slowed) return -1f;
        if (Math.abs(current - SIMPLE_RATE) > 0.001f) return -1f;
        return before > 0f ? before : 1.0f;
    }
}
