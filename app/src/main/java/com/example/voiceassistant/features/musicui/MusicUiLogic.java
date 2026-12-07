package com.example.voiceassistant.features.musicui;

import com.example.voiceassistant.features.music.MusicTrack;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure logic behind the music player screen (no Android): search filter, artist/album buckets, time labels, slider mapping,
 * list diffs, selection order and the spectrum bars of the visualiser. Every method is safe with null and never throws.
 */
public final class MusicUiLogic {
    private MusicUiLogic() {}

    /** Effect presets in chip order ({@code FxState.preset} names). */
    public static final String[] PRESETS = {"flat", "bass", "vocal", "treble", "tamil melody", "kuthu", "night", "custom"};

    public static final String UNKNOWN_ARTIST = "Unknown artist";
    public static final String UNKNOWN_ALBUM = "Unknown album";

    /** A named bucket of songs (one artist or one album). */
    public static final class Bucket {
        public final String name;
        public final List<MusicTrack> tracks;

        Bucket(String name, List<MusicTrack> tracks) {
            this.name = name;
            this.tracks = Collections.unmodifiableList(tracks);
        }
    }

    // ------------------------------------------------------------------ search

    /** Lower case, accents dropped, punctuation turned into spaces, spaces squeezed. */
    static String norm(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        n = n.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ");
        return n.trim().replaceAll("\\s+", " ");
    }

    /** Whether every word of the query is found in the song's title, artist or album (any order). Blank query matches all. */
    public static boolean matches(MusicTrack t, String query) {
        if (t == null) return false;
        String q = norm(query);
        if (q.isEmpty()) return true;
        String hay = " " + norm(t.title + " " + t.artist + " " + t.album) + " ";
        String squeezed = hay.replace(" ", "");
        for (String w : q.split(" ")) {
            if (!hay.contains(w) && !squeezed.contains(w)) return false;
        }
        return true;
    }

    /** Songs matching the query, in the given order. */
    public static List<MusicTrack> filter(List<MusicTrack> all, String query) {
        List<MusicTrack> out = new ArrayList<>();
        if (all == null) return out;
        for (MusicTrack t : all) if (matches(t, query)) out.add(t);
        return out;
    }

    /** Buckets whose name matches the query, or that hold a matching song (then only those songs are kept). */
    public static List<Bucket> filterBuckets(List<Bucket> all, String query) {
        List<Bucket> out = new ArrayList<>();
        if (all == null) return out;
        String q = norm(query);
        for (Bucket b : all) {
            if (q.isEmpty() || containsAllWords(norm(b.name), q)) {
                out.add(b);
                continue;
            }
            List<MusicTrack> hit = filter(b.tracks, query);
            if (!hit.isEmpty()) out.add(new Bucket(b.name, hit));
        }
        return out;
    }

    private static boolean containsAllWords(String hay, String q) {
        String h = " " + hay + " ";
        for (String w : q.split(" ")) if (!h.contains(w)) return false;
        return true;
    }

    /** Songs sorted by title (case and accents ignored), for the Songs tab. */
    public static List<MusicTrack> byTitle(List<MusicTrack> all) {
        List<MusicTrack> out = all == null ? new ArrayList<>() : new ArrayList<>(all);
        Collections.sort(out, Comparator.comparing((MusicTrack t) -> norm(t.title)).thenComparing(t -> t.key()));
        return out;
    }

    // ------------------------------------------------------------------ grouping

    /** One bucket per artist ({@code byAlbum} false) or album, sorted by name, "Unknown ..." last; songs by title inside. */
    public static List<Bucket> group(List<MusicTrack> all, boolean byAlbum) {
        Map<String, String> display = new LinkedHashMap<>();
        Map<String, List<MusicTrack>> map = new LinkedHashMap<>();
        if (all != null) {
            for (MusicTrack t : all) {
                if (t == null) continue;
                String raw = byAlbum ? t.album : firstArtist(t.artist);
                String name = raw == null || raw.trim().isEmpty() || "<unknown>".equalsIgnoreCase(raw.trim())
                        ? (byAlbum ? UNKNOWN_ALBUM : UNKNOWN_ARTIST) : raw.trim();
                String key = norm(name);
                if (key.isEmpty()) {
                    name = byAlbum ? UNKNOWN_ALBUM : UNKNOWN_ARTIST;
                    key = norm(name);
                }
                if (!display.containsKey(key)) display.put(key, name);
                map.computeIfAbsent(key, k -> new ArrayList<>()).add(t);
            }
        }
        final String unknown = norm(byAlbum ? UNKNOWN_ALBUM : UNKNOWN_ARTIST);
        List<String> keys = new ArrayList<>(map.keySet());
        Collections.sort(keys, (a, b) -> {
            boolean ua = a.equals(unknown);
            boolean ub = b.equals(unknown);
            if (ua != ub) return ua ? 1 : -1;
            return a.compareTo(b);
        });
        List<Bucket> out = new ArrayList<>();
        for (String k : keys) out.add(new Bucket(display.get(k), byTitle(map.get(k))));
        return out;
    }

    /** "A. R. Rahman, Shreya Ghoshal" and "Anirudh feat. X" go under the first name. */
    static String firstArtist(String artist) {
        if (artist == null) return "";
        String a = artist.trim();
        String[] parts = a.split("\\s*(?:,|;|/|&| feat\\.? | ft\\.? | featuring )\\s*", 2);
        return parts.length == 0 ? a : parts[0].trim();
    }

    // ------------------------------------------------------------------ time

    /** "3:07", "0:00", "1:02:03"; negative or unknown shows "0:00". */
    public static String time(long ms) {
        long s = ms <= 0 ? 0 : ms / 1000;
        long h = s / 3600;
        long m = (s % 3600) / 60;
        long sec = s % 60;
        if (h > 0) return String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec);
        return String.format(Locale.ROOT, "%d:%02d", m, sec);
    }

    /** Seek bar position (0..max) for a play position; 0 when the duration is unknown. */
    public static int seekProgress(long posMs, long durMs, int max) {
        if (durMs <= 0 || max <= 0) return 0;
        long p = Math.max(0, Math.min(durMs, posMs));
        return (int) Math.round((double) p * max / durMs);
    }

    public static long seekMs(int progress, int max, long durMs) {
        if (durMs <= 0 || max <= 0) return 0;
        int p = Math.max(0, Math.min(max, progress));
        return Math.round((double) p * durMs / max);
    }

    // ------------------------------------------------------------------ sliders

    /** Steps on a slider from {@code lo} to {@code hi} in {@code step}s (SeekBar max). */
    public static int steps(float lo, float hi, float step) {
        if (step <= 0 || hi <= lo) return 0;
        return Math.round((hi - lo) / step);
    }

    /** Slider position for a value (clamped, nearest step). */
    public static int toProgress(float value, float lo, float hi, float step) {
        int max = steps(lo, hi, step);
        if (max == 0) return 0;
        float v = Math.max(lo, Math.min(hi, value));
        return Math.max(0, Math.min(max, Math.round((v - lo) / step)));
    }

    /** Value for a slider position (rounded to the step so 1.0 stays exactly 1.0). */
    public static float fromProgress(int progress, float lo, float hi, float step) {
        int max = steps(lo, hi, step);
        int p = Math.max(0, Math.min(max, progress));
        float v = lo + p * step;
        v = Math.round(v * 1000f) / 1000f;
        return Math.max(lo, Math.min(hi, v));
    }

    public static final float PITCH_LO = -6f;
    public static final float PITCH_HI = 6f;
    public static final float PITCH_STEP = 0.5f;
    public static final float SPEED_LO = 0.5f;
    public static final float SPEED_HI = 2.0f;
    public static final float SPEED_STEP = 0.05f;
    /** EQ band sliders move in 1 dB steps. */
    public static final float BAND_STEP_MB = 100f;

    /** "+2 semitones", "-1.5 semitones", "Normal key". */
    public static String pitchLabel(float semitones) {
        if (Math.abs(semitones) < 0.01f) return "Normal key";
        String n = semitones == Math.round(semitones) ? String.valueOf(Math.round(semitones))
                : String.format(Locale.ROOT, "%.1f", semitones);
        if (semitones > 0) n = "+" + n;
        return n + (Math.abs(semitones) == 1f ? " semitone" : " semitones");
    }

    /** "1.0x", "0.75x", "1.25x". */
    public static String speedLabel(float speed) {
        String s = String.format(Locale.ROOT, "%.2f", speed);
        if (s.endsWith("0")) s = s.substring(0, s.length() - 1);
        return s + "x";
    }

    /** "+3 dB" / "-1.5 dB" / "0 dB" for a band level in millibels. */
    public static String dbLabel(int mb) {
        float db = mb / 100f;
        String n = db == Math.round(db) ? String.valueOf(Math.round(db)) : String.format(Locale.ROOT, "%.1f", db);
        return (mb > 0 ? "+" : "") + n + " dB";
    }

    /** "60 Hz", "230 Hz", "3.6 kHz", "14 kHz". */
    public static String hzLabel(int hz) {
        if (hz < 1000) return hz + " Hz";
        float k = hz / 1000f;
        if (k >= 10 || k == Math.round(k)) return Math.round(k) + " kHz";
        return String.format(Locale.ROOT, "%.1f kHz", k);
    }

    /** Band levels sized to the phone's band count (missing bands are flat, extra ones dropped). */
    public static int[] fitBands(int[] bands, int count) {
        int[] out = new int[Math.max(0, count)];
        if (bands != null) System.arraycopy(bands, 0, out, 0, Math.min(bands.length, out.length));
        return out;
    }

    // ------------------------------------------------------------------ lists

    /** Whether two song lists hold the same songs in the same order (by key), so a list needs no rebuild. */
    public static boolean sameKeys(List<MusicTrack> a, List<MusicTrack> b) {
        int na = a == null ? 0 : a.size();
        int nb = b == null ? 0 : b.size();
        if (na != nb) return false;
        for (int i = 0; i < na; i++) {
            MusicTrack x = a.get(i);
            MusicTrack y = b.get(i);
            if (x == y) continue;
            if (x == null || y == null || !x.key().equals(y.key())) return false;
        }
        return true;
    }

    /** Whether two name lists are equal (for the groups list). */
    public static boolean sameNames(List<String> a, List<String> b) {
        if (a == null || a.isEmpty()) return b == null || b.isEmpty();
        return a.equals(b);
    }

    /** A copy of the list with one item moved (the drag preview); out-of-range indexes give an unchanged copy. */
    public static <T> List<T> moved(List<T> list, int from, int to) {
        List<T> out = list == null ? new ArrayList<>() : new ArrayList<>(list);
        if (from < 0 || from >= out.size() || to < 0 || to >= out.size() || from == to) return out;
        T item = out.remove(from);
        out.add(to, item);
        return out;
    }

    /** The selected songs in list order (a selection is kept by song key). */
    public static List<MusicTrack> selected(List<MusicTrack> shown, Set<String> keys) {
        List<MusicTrack> out = new ArrayList<>();
        if (shown == null || keys == null || keys.isEmpty()) return out;
        for (MusicTrack t : shown) if (t != null && keys.contains(t.key())) out.add(t);
        return out;
    }

    /** Index of a song in a list by key, or -1. */
    public static int indexOf(List<MusicTrack> list, MusicTrack t) {
        if (list == null || t == null) return -1;
        for (int i = 0; i < list.size(); i++) {
            MusicTrack x = list.get(i);
            if (x != null && x.key().equals(t.key())) return i;
        }
        return -1;
    }

    /** A trimmed group name, or null when blank or already used (names compare without case). */
    public static String cleanGroupName(String raw, List<String> existing) {
        if (raw == null) return null;
        String n = raw.trim().replaceAll("\\s+", " ");
        if (n.isEmpty() || n.length() > 40) return null;
        if (existing != null) for (String e : existing) if (e != null && e.trim().equalsIgnoreCase(n)) return null;
        return n;
    }

    /** "Workout · 3 of 12" style queue line; label alone when the index is unknown. */
    public static String queueLine(String label, int index, int size) {
        String l = label == null ? "" : label.trim();
        if (size <= 0 || index < 0 || index >= size) return l;
        String pos = (index + 1) + " of " + size;
        return l.isEmpty() ? pos : l + " · " + pos;
    }

    /** "Song · Artist" for the mini bar (artist dropped when unknown). */
    public static String songLine(MusicTrack t) {
        if (t == null) return "";
        return t.artist.isEmpty() ? t.title : t.title + " · " + t.artist;
    }

    // ------------------------------------------------------------------ presets

    /** Preset shapes on five virtual bands (low to high), in -1..1 of the band range. "flat" and "custom" are all zero. */
    private static float[] presetShape(String preset) {
        String p = preset == null ? "" : preset.trim().toLowerCase(Locale.ROOT);
        switch (p) {
            case "bass": return new float[] {0.8f, 0.5f, 0f, 0f, 0f};
            case "vocal": return new float[] {-0.3f, 0f, 0.5f, 0.4f, -0.1f};
            case "treble": return new float[] {-0.2f, 0f, 0f, 0.5f, 0.8f};
            case "tamil melody": return new float[] {0.2f, 0.1f, 0.4f, 0.3f, 0.2f};
            case "kuthu": return new float[] {0.9f, 0.4f, -0.1f, 0.3f, 0.5f};
            case "night": return new float[] {0.3f, 0f, -0.2f, -0.3f, -0.4f};
            default: return new float[] {0f, 0f, 0f, 0f, 0f};
        }
    }

    /** Band levels (millibels) a preset chip shows for a phone with {@code count} bands, within {@code minMb..maxMb}. */
    public static int[] presetBandsMb(String preset, int count, int minMb, int maxMb) {
        int[] out = new int[Math.max(0, count)];
        if (out.length == 0) return out;
        float[] shape = presetShape(preset);
        int top = Math.max(0, maxMb);
        int bottom = Math.min(0, minMb);
        for (int i = 0; i < out.length; i++) {
            float pos = out.length == 1 ? 0f : (float) i / (out.length - 1) * (shape.length - 1);
            int lo = (int) Math.floor(pos);
            int hi = Math.min(shape.length - 1, lo + 1);
            float v = shape[lo] + (shape[hi] - shape[lo]) * (pos - lo);
            int mb = Math.round(v * (v >= 0 ? top : -bottom) / 100f) * 100;
            out[i] = Math.max(minMb, Math.min(maxMb, mb));
        }
        return out;
    }

    /** The slice of the queue shown on Now Playing: up to {@code max} songs starting just before the playing one. */
    public static int[] queueWindow(int size, int index, int max) {
        if (size <= 0 || max <= 0) return new int[] {0, 0};
        int from = Math.max(0, Math.min(index - 2, size - max));
        from = Math.max(0, from);
        return new int[] {from, Math.min(size, from + max)};
    }

    /** Next repeat mode in the cycle off, all, one (values as in FxState). */
    public static int nextRepeat(int mode) {
        return mode == 0 ? 1 : mode == 1 ? 2 : 0;
    }

    // ------------------------------------------------------------------ visualiser

    /**
     * Bar heights 0..1 from a Visualizer FFT capture ({@code [re0, reN/2, re1, im1, re2, im2, ...]}): magnitudes grouped on a log
     * scale (more bars for bass and mids, like an analyser), turned to dB and scaled. Returns {@code bars} zeros for bad input.
     */
    public static float[] fftBars(byte[] fft, int bars) {
        float[] out = new float[Math.max(0, bars)];
        if (fft == null || fft.length < 4 || bars <= 0) return out;
        int n = fft.length / 2; // complex bins incl. DC
        double lo = 1;
        double hi = n - 1;
        for (int b = 0; b < bars; b++) {
            int from = (int) Math.floor(lo * Math.pow(hi / lo, (double) b / bars));
            int to = (int) Math.floor(lo * Math.pow(hi / lo, (double) (b + 1) / bars));
            if (to <= from) to = from + 1;
            double peak = 0;
            for (int k = from; k < to && k < n; k++) {
                double re = fft[2 * k];
                double im = 2 * k + 1 < fft.length ? fft[2 * k + 1] : 0;
                double mag = Math.hypot(re, im);
                if (mag > peak) peak = mag;
            }
            // 0..~181 magnitude -> dB; 0 dB at mag 1, ~45 dB at full scale.
            double db = peak <= 1 ? 0 : 20 * Math.log10(peak);
            out[b] = (float) Math.max(0, Math.min(1, db / 42.0));
        }
        return out;
    }

    /** Smooths bars over time: rises fast, falls slowly (so the ring does not flicker). */
    public static float[] smooth(float[] prev, float[] next) {
        if (next == null) return prev == null ? new float[0] : prev;
        float[] out = new float[next.length];
        for (int i = 0; i < next.length; i++) {
            float p = prev != null && i < prev.length ? prev[i] : 0f;
            float n = next[i];
            out[i] = n >= p ? p + (n - p) * 0.6f : p + (n - p) * 0.18f;
        }
        return out;
    }

    /** The calm fallback: a slow breathing wave when there is no Visualizer (0..1 per bar). */
    public static float[] calmBars(int bars, float seconds, boolean playing) {
        float[] out = new float[Math.max(0, bars)];
        float amp = playing ? 0.32f : 0.08f;
        for (int i = 0; i < out.length; i++) {
            double x = (double) i / Math.max(1, out.length);
            double v = 0.5 + 0.5 * Math.sin(x * Math.PI * 6 + seconds * 1.4) * Math.sin(x * Math.PI * 2 - seconds * 0.6);
            out[i] = (float) (0.06 + amp * v);
        }
        return out;
    }
}
