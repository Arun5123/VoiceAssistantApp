package com.example.voiceassistant.features.particles;

import java.util.Random;

/**
 * Procedural cute mascot: a round robot buddy with big eyes, a soft smile, rosy cheeks, ear-pods and an antenna.
 * Home positions of the dots in unit space (x right, y down, roughly -1..1). Pure Java, deterministic.
 * Points are grouped by bucket (colour and size class) so a view can draw one bucket per call.
 * Every point has a mirror image across x = 0 (left/right symmetric).
 */
public final class MascotModel {
    public static final int BUCKETS = 6;
    /** Faint fill of the face. */
    public static final int B_FAINT = 0;
    /** Brighter fill. */
    public static final int B_FILL = 1;
    /** Yellow accents: antenna ball, ear-pods. */
    public static final int B_YELLOW = 2;
    /** Pink accents: cheeks, inside of the mouth. */
    public static final int B_PINK = 3;
    /** White of the eyes. */
    public static final int B_WHITE = 4;
    /** Key lines in the state colour: outline, pupils, mouth line, antenna stalk. */
    public static final int B_KEY = 5;

    public static final byte R_OTHER = 0;
    public static final byte R_MOUTH = 1;
    public static final byte R_EYE = 2;
    public static final byte R_PUPIL = 3;
    public static final byte R_EAR = 4;
    public static final byte R_CHEEK = 5;

    public static final float HEAD_Y = 0.10f;
    public static final float HEAD_RX = 0.74f;
    public static final float HEAD_RY = 0.68f;
    public static final float EYE_X = 0.27f;
    public static final float EYE_Y = 0.08f;
    public static final float EYE_RX = 0.14f;
    public static final float EYE_RY = 0.19f;
    public static final float PUPIL_RX = 0.075f;
    public static final float PUPIL_RY = 0.095f;
    /** Height of the mouth corners; the middle of the smile hangs below this. */
    public static final float MOUTH_Y = 0.40f;
    public static final float SMILE_DEPTH = 0.09f;
    public static final float MOUTH_HALF = 0.20f;
    public static final float POD_X = 0.82f;
    public static final float POD_Y = 0.12f;
    public static final float ANTENNA_Y = -0.88f;

    public final int count;
    public final float[] hx;
    public final float[] hy;
    public final byte[] region;
    /** 0..1 helper: for mouth dots how far down the mouth interior they sit (1 = on the lip line). */
    public final float[] aux;
    public final int[] bucketStart = new int[BUCKETS];
    public final int[] bucketLen = new int[BUCKETS];

    private MascotModel(int n) {
        count = n;
        hx = new float[n];
        hy = new float[n];
        region = new byte[n];
        aux = new float[n];
    }

    /** Builder state while the points are generated. */
    private static final class Acc {
        final float[] x;
        final float[] y;
        final byte[] kind;
        final byte[] bucket;
        final float[] aux;
        int c;

        Acc(int n) {
            x = new float[n];
            y = new float[n];
            kind = new byte[n];
            bucket = new byte[n];
            aux = new float[n];
        }

        /** Adds the point at (ax, ay) and its mirror (-ax, ay). */
        void add(float ax, float ay, byte k, int b, float a) {
            int i = c;
            if (i + 1 >= x.length) return;
            x[i] = -ax;
            y[i] = ay;
            x[i + 1] = ax;
            y[i + 1] = ay;
            kind[i] = k;
            kind[i + 1] = k;
            bucket[i] = (byte) b;
            bucket[i + 1] = (byte) b;
            aux[i] = a;
            aux[i + 1] = a;
            c = i + 2;
        }

        /** Concentric rings filling an ellipse; half = only the right half (for shapes centred on x = 0). */
        void disk(float cx, float cy, float rx, float ry, int pairs, int rings, float inner, byte k, int b, boolean half) {
            float total = 0;
            for (int r = 0; r < rings; r++) total += inner + (1f - inner) * (r + 0.5f) / rings;
            for (int r = 0; r < rings; r++) {
                float f = inner + (1f - inner) * (r + 0.5f) / rings;
                int m = Math.max(1, Math.round(pairs * f / total));
                for (int j = 0; j < m; j++) {
                    double span = half ? Math.PI : 2 * Math.PI;
                    double a = (half ? -Math.PI / 2 : 0) + span * (j + 0.5 * (r % 2)) / m;
                    add(cx + rx * f * (float) Math.cos(a), cy + ry * f * (float) Math.sin(a), k, b, 1f);
                }
            }
        }
    }

    public static MascotModel build(int target) {
        int n = Math.max(200, target) & ~1;
        Acc a = new Acc(n);
        int outline = n * 17 / 200;      // pairs
        int eye = n * 28 / 400;          // pairs per eye
        int mouthArc = n * 3 / 200;      // pairs per row (two rows)
        int mouthFill = n * 5 / 200;
        int cheek = n * 8 / 400;
        int pod = n * 3 / 200;
        int stalk = n * 1 / 100;
        int tip = n * 1 / 100;

        // head outline
        for (int i = 0; i < outline; i++) {
            double ang = Math.PI * (i + 0.5) / outline;
            a.add(HEAD_RX * (float) Math.sin(ang), HEAD_Y - HEAD_RY * (float) Math.cos(ang), R_OTHER, B_KEY, 1f);
        }
        // eyes: white with a pupil
        a.disk(EYE_X, EYE_Y, EYE_RX, EYE_RY, eye * 3 / 4, 5, PUPIL_RX / EYE_RX * 0.95f, R_EYE, B_WHITE, false);
        a.disk(EYE_X, EYE_Y, PUPIL_RX, PUPIL_RY, eye / 4, 3, 0.1f, R_PUPIL, B_KEY, false);
        // smile: two rows of dots along the curve
        for (int row = 0; row < 2; row++) {
            for (int i = 0; i < mouthArc; i++) {
                float u = (i + 0.5f) / mouthArc;
                a.add(MOUTH_HALF * u, MOUTH_Y + SMILE_DEPTH * (1f - u * u) + row * 0.02f, R_MOUTH, B_KEY, 1f);
            }
        }
        // inside of the mouth: rests inside the smile sliver, grows into a pink bowl when the mouth opens
        Random mr = new Random(31L);
        for (int i = 0; i < mouthFill; i++) {
            float u = (i + 0.5f) / mouthFill * 0.92f;
            float w = 0.15f + 0.8f * mr.nextFloat();
            a.add(MOUTH_HALF * u, MOUTH_Y + SMILE_DEPTH * (1f - u * u) * w, R_MOUTH, B_PINK, w);
        }
        // cheeks: pink glow
        Random cr = new Random(5L);
        for (int i = 0; i < cheek; i++) {
            float rr = 0.12f * (float) Math.sqrt(cr.nextFloat());
            double ang = cr.nextFloat() * 2 * Math.PI;
            a.add(0.54f + rr * (float) Math.cos(ang), 0.36f + 0.8f * rr * (float) Math.sin(ang), R_CHEEK, B_PINK, 1f);
        }
        // ear-pods
        a.disk(POD_X, POD_Y, 0.08f, 0.14f, pod, 4, 0.1f, R_EAR, B_YELLOW, false);
        // antenna: stalk and a ball
        float top = HEAD_Y - HEAD_RY;
        for (int i = 0; i < stalk; i++) {
            float u = (i + 0.5f) / stalk;
            a.add(0.012f, top - 0.02f - (top - ANTENNA_Y - 0.09f) * u, R_EAR, B_KEY, 1f);
        }
        a.disk(0f, ANTENNA_Y, 0.085f, 0.085f, tip, 3, 0.1f, R_EAR, B_YELLOW, true);
        // face fill: random mirrored pairs inside the head, denser toward the middle
        Random rnd = new Random(20261201L);
        int guard = 0;
        while (a.c < n && guard++ < n * 40) {
            float yy = HEAD_Y + (rnd.nextFloat() * 2f - 1f) * HEAD_RY * 0.97f;
            float t = (yy - HEAD_Y) / HEAD_RY;
            float w = HEAD_RX * (float) Math.sqrt(Math.max(0f, 1f - t * t));
            float xx = Math.abs((float) rnd.nextGaussian()) * w * 0.6f;
            if (xx > w * 0.96f) continue;
            float z = (float) Math.sqrt(Math.max(0f, 1f - (xx / HEAD_RX) * (xx / HEAD_RX) - t * t));
            a.add(xx, yy, R_OTHER, z > 0.6f ? B_FILL : B_FAINT, 1f);
        }
        int used = a.c & ~1;
        MascotModel m = new MascotModel(used);
        // group by bucket, shuffled in pairs so a downgraded prefix of each bucket still looks symmetric
        int[] cnt = new int[BUCKETS];
        for (int i = 0; i < used; i++) cnt[a.bucket[i]]++;
        int pos = 0;
        Random sh = new Random(7L);
        for (int b = 0; b < BUCKETS; b++) {
            int pairs = cnt[b] / 2;
            int[] order = new int[pairs];
            int p = 0;
            for (int i = 0; i + 1 < used; i += 2) {
                if (a.bucket[i] == b) order[p++] = i;
            }
            for (int i = pairs - 1; i > 0; i--) {
                int j = sh.nextInt(i + 1);
                int tmp = order[i];
                order[i] = order[j];
                order[j] = tmp;
            }
            m.bucketStart[b] = pos;
            for (int i = 0; i < pairs; i++) {
                for (int k = 0; k < 2; k++) {
                    m.hx[pos] = a.x[order[i] + k];
                    m.hy[pos] = a.y[order[i] + k];
                    m.region[pos] = a.kind[order[i] + k];
                    m.aux[pos] = a.aux[order[i] + k];
                    pos++;
                }
            }
            m.bucketLen[b] = pairs * 2;
        }
        return m;
    }
}
