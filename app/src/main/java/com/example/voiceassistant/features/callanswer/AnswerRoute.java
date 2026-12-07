package com.example.voiceassistant.features.callanswer;

import java.util.Locale;

/**
 * Decided just before answering: speak to the caller (VOICE) or decline and text them (TEXT). Pure.
 * Order: always-text setting, voice held until phone-tested (unknown numbers, batch 15 D1), silent/vibrate ringer, Do Not Disturb, the owner silenced it, the owner is near, loud surroundings, headset.
 */
public final class AnswerRoute {
    private AnswerRoute() {}

    /** Mic level (dBFS, 0 is the loudest possible) above which the surroundings are too loud for a voice answer: about the level of a loud conversation. */
    public static final double NOISE_THRESHOLD_DBFS = -35.0;
    /** The owner used the phone (unlocked it, or the screen went off after use) this recently: the owner is near. */
    public static final long NEAR_MS = 60_000L;

    public static final int RINGER_SILENT = 0;
    public static final int RINGER_VIBRATE = 1;
    public static final int RINGER_NORMAL = 2;

    public enum Route { VOICE, TEXT }

    public enum Why {
        SMART("smart"), ALWAYS_TEXT("alwaysText"), SILENT_MODE("silentMode"), DND("dnd"), OWNER_SILENCED("ownerSilenced"),
        OWNER_NEAR("ownerNear"), NOISE("noise"), HEADSET("headset"), HEADSET_SPEAKER("headsetSpeaker"), SPEAKER_UNCONFIRMED("speakerUnconfirmed"),
        /** D1 (batch 15): an unknown number, and the owner has not switched voice answering back on. */
        VOICE_HELD("voiceHeldUntilTested");

        final String key;

        Why(String key) {
            this.key = key;
        }
    }

    public static final class Input {
        public AnswerMode mode = AnswerMode.SMART;
        /** True when voice answering is held for this caller ({@link AnswerConfig#voiceHeldFor}). */
        public boolean voiceHeld;
        public int ringerMode = RINGER_NORMAL;
        public boolean dnd;
        public boolean ownerSilenced;
        public boolean ownerNear;
        /** NaN until the mic was sampled. */
        public double noiseDb = Double.NaN;
        public boolean headset;
        public boolean defaultDialer;
    }

    public static final class Decision {
        public final Route route;
        public final Why why;
        /** VOICE only: the flow must confirm the loudspeaker took, else it hangs up and texts instead. */
        public final boolean requireSpeaker;
        public final double noiseDb;

        Decision(Route route, Why why, boolean requireSpeaker, double noiseDb) {
            this.route = route;
            this.why = why;
            this.requireSpeaker = requireSpeaker;
            this.noiseDb = noiseDb;
        }

        /** The voice route used when the text route can't send its SMS (keeps the reason for the diagnostics; private mode still mutes the owner). */
        public static Decision voiceInstead(Decision text) {
            return new Decision(Route.VOICE, text.why, false, text.noiseDb);
        }

        /** "route=voice reason=smart" or "route=text reason=noise noise=-28dB". */
        public String diag() {
            StringBuilder sb = new StringBuilder("route=").append(route == Route.VOICE ? "voice" : "text").append(" reason=").append(why.key);
            if (!Double.isNaN(noiseDb)) sb.append(" noise=").append(Math.round(noiseDb)).append("dB");
            return sb.toString();
        }
    }

    /** Whether the table, with what is known so far, still says VOICE: only then is it worth sampling the mic. */
    public static boolean worthSamplingNoise(Input in) {
        Input c = copy(in);
        c.noiseDb = Double.NaN;
        return decide(c).route == Route.VOICE && in.mode == AnswerMode.SMART && Double.isNaN(in.noiseDb);
    }

    private static Input copy(Input in) {
        Input c = new Input();
        c.mode = in.mode;
        c.voiceHeld = in.voiceHeld;
        c.ringerMode = in.ringerMode;
        c.dnd = in.dnd;
        c.ownerSilenced = in.ownerSilenced;
        c.ownerNear = in.ownerNear;
        c.noiseDb = in.noiseDb;
        c.headset = in.headset;
        c.defaultDialer = in.defaultDialer;
        return c;
    }

    public static Decision decide(Input in) {
        double n = in.noiseDb;
        if (in.mode == AnswerMode.ALWAYS_TEXT) return new Decision(Route.TEXT, Why.ALWAYS_TEXT, false, n);
        if (in.voiceHeld) return new Decision(Route.TEXT, Why.VOICE_HELD, false, n);
        if (in.ringerMode == RINGER_SILENT || in.ringerMode == RINGER_VIBRATE) return new Decision(Route.TEXT, Why.SILENT_MODE, false, n);
        if (in.dnd) return new Decision(Route.TEXT, Why.DND, false, n);
        if (in.ownerSilenced) return new Decision(Route.TEXT, Why.OWNER_SILENCED, false, n);
        if (in.ownerNear) return new Decision(Route.TEXT, Why.OWNER_NEAR, false, n);
        if (!Double.isNaN(n) && n >= NOISE_THRESHOLD_DBFS) return new Decision(Route.TEXT, Why.NOISE, false, n);
        if (in.headset) {
            if (in.defaultDialer) return new Decision(Route.VOICE, Why.HEADSET_SPEAKER, true, n);
            return new Decision(Route.TEXT, Why.HEADSET, false, n);
        }
        return new Decision(Route.VOICE, Why.SMART, false, n);
    }

    /** The owner is near: the screen was on when the ring began, or they used the phone within {@link #NEAR_MS}. {@code sinceUseMs} < 0 means never seen. */
    public static boolean ownerNear(boolean screenOnAtRing, long sinceUseMs) {
        return screenOnAtRing || (sinceUseMs >= 0 && sinceUseMs < NEAR_MS);
    }

    /** dBFS of a mean-square level: 20 * log10(rms / 32768). NaN when there is no signal at all (the mic gave zeros, so it was not really measured). */
    public static double dbfs(double rms) {
        if (rms <= 0.0) return Double.NaN;
        return 20.0 * Math.log10(Math.min(1.0, rms / 32768.0));
    }

    static String lower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }
}
