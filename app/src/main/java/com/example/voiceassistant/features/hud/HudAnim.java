package com.example.voiceassistant.features.hud;

import com.example.voiceassistant.features.listenviz.ListenState.S;

/** The shared, allocation-free animation clock of the HUD hero, mic button and bubble: ring angles, smoothed glow, wave history. */
public final class HudAnim {
    public final WaveBuffer wave = new WaveBuffer(64);
    /** Ring-time in seconds (already scaled by the speed multiplier). */
    public float phase;
    public float spinDeg;
    public float time;
    public float level;
    public float glow = 0.45f;
    public float sat = 1f;
    public float speed = 0.6f;
    public float beat;
    public float flash;
    public float scanDeg;
    public HudParams params = HudParams.of(S.IDLE);
    private float waveClock;

    /** Advance by {@code dt} seconds. {@code rawLevel} is the microphone level 0..1 (only non-zero while listening). */
    public void update(float dt, S state, float rawLevel) {
        if (dt < 0f) dt = 0f;
        if (dt > 0.1f) dt = 0.1f;
        HudParams p = HudParams.of(state);
        params = p;
        time += dt;
        float k = Math.min(1f, dt * 6f);
        speed += (p.speed - speed) * k;
        sat += (p.sat - sat) * k;
        level += ((p.useLevel ? rawLevel : 0f) - level) * Math.min(1f, dt * 14f);
        beat = p.beat ? HudParams.beatAt(time) : 0f;
        float targetGlow = p.glow + (p.useLevel ? 0.3f * level : 0f) + (p.beat ? 0.35f * beat : 0f);
        glow += (Math.min(1f, targetGlow) - glow) * Math.min(1f, dt * 10f);
        phase += dt * speed;
        spinDeg = (spinDeg + dt * (p.spin ? 140f : 12f) * (p.speed == 0f ? 0f : 1f)) % 360f;
        scanDeg = (scanDeg + dt * 220f) % 360f;
        flash = p.error ? 0.5f + 0.5f * (float) Math.sin(time * 7f) : 0f;
        // The wave takes a new sample about 30 times a second whatever the frame rate.
        waveClock += dt;
        while (waveClock >= 1f / 30f) {
            waveClock -= 1f / 30f;
            wave.push(sample(p));
        }
    }

    private float sample(HudParams p) {
        if (p.useLevel) return Math.min(1f, 0.12f + level * 1.1f);
        if (p.beat) return 0.15f + 0.8f * beat;
        if (p.scan) return 0.18f + 0.1f * (float) Math.sin(time * 9f);
        return 0f;
    }
}
