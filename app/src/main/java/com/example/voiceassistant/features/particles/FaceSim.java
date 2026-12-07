package com.example.voiceassistant.features.particles;

import com.example.voiceassistant.features.listenviz.ListenState.S;

/**
 * Spring simulation of the mascot's dots in screen pixels. All arrays are allocated once; {@link #step} allocates nothing.
 * {@code pos} is interleaved x,y so a bucket can be passed straight to Canvas.drawPoints. A few extra dots
 * (halo while thinking, "zzz" while paused) live in {@code extra}.
 */
public final class FaceSim {
    static final float K = 80f;      // spring stiffness
    static final float DAMP = 10f;   // damping
    static final float MAX_DT = 1f / 30f;
    public static final int EXTRA_GROUPS = 3;
    public static final int PER_GROUP = 12;
    public static final int EXTRA = EXTRA_GROUPS * PER_GROUP;
    static final float SHAKE_SECONDS = 0.7f;

    public final MascotModel model;
    public final float[] pos;
    /** Interleaved x,y of the halo / zzz dots, valid when {@link #extraKind} is not 0. */
    public final float[] extra = new float[EXTRA * 2];
    /** 0 none, 1 halo, 2 zzz. */
    public int extraKind;
    final float[] vx;
    final float[] vy;
    final float[] noise;  // fixed pseudo random per particle, -1..1
    private final float[] groupAlpha = new float[EXTRA_GROUPS];
    private float cx, cy, scale;
    private S last = S.IDLE;
    private float shownLevel;
    private float sinceEnter = 99f;

    public FaceSim(MascotModel m) {
        model = m;
        int n = m.count;
        pos = new float[n * 2];
        vx = new float[n];
        vy = new float[n];
        noise = new float[n];
        java.util.Random r = new java.util.Random(99L);
        for (int i = 0; i < n; i++) noise[i] = r.nextFloat() * 2f - 1f;
    }

    /** Set the drawing box: mascot centre and pixel size of one unit. */
    public void layout(float centerX, float centerY, float unit) {
        cx = centerX;
        cy = centerY;
        scale = unit;
        snap();
    }

    /** Jump every dot to its resting place. */
    public void snap() {
        for (int i = 0; i < model.count; i++) {
            pos[2 * i] = cx + model.hx[i] * scale;
            pos[2 * i + 1] = cy + model.hy[i] * scale;
            vx[i] = 0;
            vy[i] = 0;
        }
    }

    /** Alpha 0..1 of one group of the extra dots (the zzz fade as they rise). */
    public float extraAlpha(int group) {
        return extraKind == 2 ? groupAlpha[group] : 1f;
    }

    /**
     * Advance by dt seconds. t is the running time in seconds, level the smoothed mic level 0..1.
     * Only the first {@code activeFraction} of each bucket is simulated (frame-budget downgrade).
     */
    public void step(float dt, float t, S state, float level, float activeFraction) {
        if (dt > MAX_DT) dt = MAX_DT;
        if (dt <= 0) return;
        FaceBehaviour b = FaceBehaviour.of(state);
        if (state != last) {
            last = state;
            sinceEnter = 0f;
        } else {
            sinceEnter += dt;
        }
        shownLevel += (level - shownLevel) * 0.35f;
        float bobY = b.bob * (float) Math.sin(t * (b.sleepy ? 0.8f : 1.3f));
        float shake = b.shake && sinceEnter < SHAKE_SECONDS
                ? 0.05f * (1f - sinceEnter / SHAKE_SECONDS) * (float) Math.sin(t * 46f) : 0f;
        float open = b.sleepy ? 0f : (b.blink ? FaceBehaviour.blinkOpen(t) : 1f);
        float widen = b.eyeScale + (b.pulse ? 0.16f * shownLevel : 0f);
        float mouth = b.mouth ? FaceBehaviour.mouthOpen(t) : 0f;
        float earPulse = b.pulse ? 1f + 0.55f * shownLevel + 0.08f * (float) Math.sin(t * 9f) : 1f;
        float sway = 0.045f * (float) Math.sin(t * 1.7f);
        float lookX = 0.015f * (float) Math.sin(t * 0.6f);
        float damp = 1f - DAMP * dt;
        if (damp < 0f) damp = 0f;
        for (int bk = 0; bk < MascotModel.BUCKETS; bk++) {
            int start = model.bucketStart[bk];
            int len = activeCount(model.bucketLen[bk], activeFraction);
            for (int i = start; i < start + len; i++) {
                float ux = model.hx[i];
                float uy = model.hy[i];
                byte reg = model.region[i];
                if (reg == MascotModel.R_EYE || reg == MascotModel.R_PUPIL) {
                    float ecx = ux < 0 ? -MascotModel.EYE_X : MascotModel.EYE_X;
                    float rx = (ux - ecx) * widen;
                    float ry = (uy - MascotModel.EYE_Y) * widen * open;
                    float u = (ux - ecx) / MascotModel.EYE_RX;
                    float curve = (1f - open) * 0.05f * Math.max(0f, 1f - u * u);
                    ux = ecx + rx;
                    uy = MascotModel.EYE_Y + ry + curve;
                    if (reg == MascotModel.R_PUPIL) {
                        ux += lookX;
                        if (b.lookUp) uy -= 0.07f * open;
                    }
                } else if (reg == MascotModel.R_MOUTH) {
                    if (b.surprised) {
                        float u = ux / MascotModel.MOUTH_HALF;
                        float ang = u * (float) Math.PI;
                        float r = 0.075f * (0.35f + 0.65f * model.aux[i]);
                        ux = r * (float) Math.sin(ang);
                        uy = MascotModel.MOUTH_Y + 0.12f - r * (float) Math.cos(ang);
                    } else if (mouth > 0f) {
                        uy += (uy - MascotModel.MOUTH_Y) * mouth * 3.0f;
                    }
                } else if (reg == MascotModel.R_EAR) {
                    boolean antenna = Math.abs(ux) < 0.2f;
                    float ccx = antenna ? 0f : (ux < 0 ? -MascotModel.POD_X : MascotModel.POD_X);
                    float ccy = antenna ? MascotModel.ANTENNA_Y : MascotModel.POD_Y;
                    ux = ccx + (ux - ccx) * earPulse;
                    uy = ccy + (uy - ccy) * earPulse;
                    if (antenna) {
                        float k = Math.max(0f, Math.min(1f, (MascotModel.HEAD_Y - MascotModel.HEAD_RY - uy) / 0.3f));
                        ux += sway * k;
                    }
                }
                ux += shake;
                uy += bobY;
                float nz = noise[i] * b.drift;
                ux += nz * (float) Math.sin(t * 0.9f + i);
                uy += nz * (float) Math.cos(t * 0.7f + i * 1.3f);
                float tx = cx + ux * scale;
                float ty = cy + uy * scale;
                int p = 2 * i;
                vx[i] = (vx[i] + (tx - pos[p]) * K * dt) * damp;
                vy[i] = (vy[i] + (ty - pos[p + 1]) * K * dt) * damp;
                pos[p] += vx[i] * dt;
                pos[p + 1] += vy[i] * dt;
            }
        }
        updateExtra(b, t);
    }

    private void updateExtra(FaceBehaviour b, float t) {
        if (b.halo) {
            extraKind = 1;
            float spin = t * 1.8f;
            for (int i = 0; i < EXTRA; i++) {
                float a = spin + i * (float) (2 * Math.PI / EXTRA);
                extra[2 * i] = cx + 0.64f * (float) Math.cos(a) * scale;
                extra[2 * i + 1] = cy + (-0.66f + 0.15f * (float) Math.sin(a)) * scale;
            }
        } else if (b.sleepy) {
            extraKind = 2;
            for (int g = 0; g < EXTRA_GROUPS; g++) {
                float age = (t * 0.28f + g / (float) EXTRA_GROUPS) % 1f;
                groupAlpha[g] = (float) Math.sin(Math.PI * age);
                float ox = 0.55f + 0.28f * age;
                float oy = -0.25f - 0.55f * age;
                float s = 0.05f + 0.07f * age;
                for (int j = 0; j < PER_GROUP; j++) {
                    float zx, zy;
                    if (j < 4) {
                        zx = -1f + 2f * j / 3f;
                        zy = -1f;
                    } else if (j < 8) {
                        float u = (j - 3) / 5f;
                        zx = 1f - 2f * u;
                        zy = -1f + 2f * u;
                    } else {
                        zx = -1f + 2f * (j - 8) / 3f;
                        zy = 1f;
                    }
                    int p = 2 * (g * PER_GROUP + j);
                    extra[p] = cx + (ox + zx * s) * scale;
                    extra[p + 1] = cy + (oy + zy * s) * scale;
                }
            }
        } else {
            extraKind = 0;
        }
    }

    static int activeCount(int len, float fraction) {
        int n = (int) (len * fraction);
        return (n & ~1) < 2 && len >= 2 ? 2 : (n & ~1);
    }

    /** Largest distance of any dot from its rest position, for tests. */
    float maxError() {
        float m = 0;
        for (int i = 0; i < model.count; i++) {
            float dx = pos[2 * i] - (cx + model.hx[i] * scale);
            float dy = pos[2 * i + 1] - (cy + model.hy[i] * scale);
            m = Math.max(m, (float) Math.sqrt(dx * dx + dy * dy));
        }
        return m;
    }
}
