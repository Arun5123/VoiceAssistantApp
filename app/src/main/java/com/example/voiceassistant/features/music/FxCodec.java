package com.example.voiceassistant.features.music;

/** FxState as plain "key=value" lines (no org.json, so it is JVM-testable); tolerant of junk. */
public final class FxCodec {
    private FxCodec() {}

    public static String encode(FxState f) {
        if (f == null) f = FxState.defaults();
        StringBuilder b = new StringBuilder();
        b.append("preset=").append(f.preset.replace('\n', ' ')).append('\n');
        b.append("bands=");
        for (int i = 0; i < f.bandsMb.length; i++) b.append(i == 0 ? "" : ",").append(f.bandsMb[i]);
        b.append('\n');
        b.append("bass=").append(f.bass).append('\n');
        b.append("virt=").append(f.virtualizer).append('\n');
        b.append("loud=").append(f.loudnessMb).append('\n');
        b.append("vocalBoost=").append(f.vocalBoost).append('\n');
        b.append("pitch=").append(f.pitchSemitones).append('\n');
        b.append("speed=").append(f.speed).append('\n');
        b.append("mode=").append(f.vocalMode);
        return b.toString();
    }

    /** Never null: missing or bad parts fall back to the defaults. */
    public static FxState decode(String text) {
        FxState d = FxState.defaults();
        if (text == null || text.isEmpty()) return d;
        String preset = d.preset;
        int[] bands = d.bandsMb;
        int bass = 0, virt = 0, loud = 0, mode = 0;
        boolean vocal = false;
        float pitch = 0f, speed = 1f;
        for (String line : text.split("\n")) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String k = line.substring(0, eq).trim();
            String v = line.substring(eq + 1).trim();
            switch (k) {
                case "preset":
                    if (!v.isEmpty()) preset = v;
                    break;
                case "bands":
                    bands = bands(v);
                    break;
                case "bass":
                    bass = intOf(v, 0);
                    break;
                case "virt":
                    virt = intOf(v, 0);
                    break;
                case "loud":
                    loud = intOf(v, 0);
                    break;
                case "vocalBoost":
                    vocal = "true".equals(v);
                    break;
                case "pitch":
                    pitch = floatOf(v, 0f);
                    break;
                case "speed":
                    speed = floatOf(v, 1f);
                    break;
                case "mode":
                    mode = intOf(v, 0);
                    break;
                default:
                    break;
            }
        }
        return new FxState(preset, bands, bass, virt, loud, vocal, pitch, speed, mode);
    }

    private static int[] bands(String v) {
        if (v.isEmpty()) return new int[0];
        String[] p = v.split(",");
        int[] out = new int[p.length];
        for (int i = 0; i < p.length; i++) out[i] = intOf(p[i].trim(), 0);
        return out;
    }

    private static int intOf(String s, int fallback) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static float floatOf(String s, float fallback) {
        try {
            float f = Float.parseFloat(s);
            return Float.isNaN(f) || Float.isInfinite(f) ? fallback : f;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
