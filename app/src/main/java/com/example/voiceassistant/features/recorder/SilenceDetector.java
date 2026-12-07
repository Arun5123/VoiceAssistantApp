package com.example.voiceassistant.features.recorder;

/**
 * Decides when a recording should stop, from MediaRecorder.getMaxAmplitude() samples (0..32767)
 * taken every ~200 ms. Stops ~3 s after speech goes quiet, after a while if nothing was said at
 * all, and at the hard limit.
 */
public final class SilenceDetector {
    public enum Verdict { CONTINUE, QUIET_AFTER_SPEECH, NOTHING_HEARD, MAX_LENGTH }

    public static final long QUIET_MS = 3_000;
    public static final long NOTHING_HEARD_MS = 10_000;
    public static final long MAX_MS = 5 * 60_000;

    /** Above this counts as speech; quiet rooms sit well below, a normal voice near the phone well above. */
    static final int SPEECH_LEVEL = 1_800;
    /** Two loud samples in a row, so a single tap or click doesn't count as speech. */
    static final int SPEECH_SAMPLES = 2;

    private boolean heardSpeech;
    private int loudRun;
    private long lastLoudAt = -1;

    /** Feed one sample; {@code elapsedMs} is the time since recording started. */
    public Verdict feed(int amplitude, long elapsedMs) {
        if (elapsedMs >= MAX_MS) return Verdict.MAX_LENGTH;
        if (amplitude >= SPEECH_LEVEL) {
            loudRun++;
            if (loudRun >= SPEECH_SAMPLES) heardSpeech = true;
            lastLoudAt = elapsedMs;
        } else {
            loudRun = 0;
        }
        if (heardSpeech) {
            return elapsedMs - lastLoudAt >= QUIET_MS ? Verdict.QUIET_AFTER_SPEECH : Verdict.CONTINUE;
        }
        return elapsedMs >= NOTHING_HEARD_MS ? Verdict.NOTHING_HEARD : Verdict.CONTINUE;
    }

    public boolean heardSpeech() {
        return heardSpeech;
    }

    /** Length worth keeping: the trailing silence that triggered the stop is trimmed from the spoken length. */
    public static long spokenLengthMs(long elapsedMs, Verdict verdict) {
        if (verdict == Verdict.QUIET_AFTER_SPEECH) return Math.max(1_000, elapsedMs - QUIET_MS + 500);
        return elapsedMs;
    }
}
