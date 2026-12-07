package com.example.voiceassistant.features.karaoke;

/**
 * Quick karaoke: removes what is identical in both channels (usually the lead voice) with (L-R)/2 on both sides, and keeps the
 * mono content below ~150 Hz (bass, kick) with a low-pass on the mid signal so the track does not go thin. Pure Java, stateful per song.
 */
public final class CentreCancel {
    private final float alpha;
    private float lp1;
    private float lp2;
    private double midEnergy;
    private double sideEnergy;

    public CentreCancel(int sampleRate) {
        this(sampleRate, 150f);
    }

    public CentreCancel(int sampleRate, float keepBelowHz) {
        double rc = 1.0 / (2 * Math.PI * keepBelowHz);
        double dt = 1.0 / Math.max(8000, sampleRate);
        this.alpha = (float) (dt / (rc + dt));
    }

    /** Processes interleaved stereo 16-bit samples in place ({@code count} samples = count/2 frames). */
    public void process(short[] interleaved, int count) {
        for (int i = 0; i + 1 < count; i += 2) {
            float l = interleaved[i];
            float r = interleaved[i + 1];
            float mid = (l + r) * 0.5f;
            float side = (l - r) * 0.5f;
            lp1 += alpha * (mid - lp1);
            lp2 += alpha * (lp1 - lp2);
            midEnergy += (double) mid * mid;
            sideEnergy += (double) side * side;
            float o = side + lp2;
            short s = (short) Math.max(-32768, Math.min(32767, Math.round(o)));
            interleaved[i] = s;
            interleaved[i + 1] = s;
        }
    }

    /** True when the song so far is (almost) mono: nothing would be left after cancelling. */
    public boolean looksMono() {
        if (midEnergy <= 0) return true;
        return sideEnergy < midEnergy * 1e-4;
    }
}
