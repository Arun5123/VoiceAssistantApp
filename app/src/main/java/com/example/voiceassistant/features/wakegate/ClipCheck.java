package com.example.voiceassistant.features.wakegate;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The false-reject check for the wake-word energy gate (JVM only). Runs {@link GateFeeder} over recorded WAV clips,
 * exactly as the phone would, and reports for each clip whether every chunk of the wake word reached the models with
 * the same score as without the gate (live, or through a whole catch-up), and the share of chunks the gate skipped.
 * The skipped share counts only chunks never run at all.
 *
 * <p>Where the wake word is in a clip: from a sidecar {@code <clip>.txt} with one {@code start end} line (seconds) per
 * "Hey Jarvis", or found automatically: chunks at least {@link #AUTO_DB} above the clip's quiet level (10th percentile)
 * that are also modulated like speech (level spread of {@link #MOD_DB} within the chunk or over the chunks around it).
 * Steady noise is not counted as speech. {@link #TAIL} chunks after each word are required too (the score peaks there).
 * Clips named {@code ambient*} hold no wake word: they only give the skipped share (the battery saving).
 *
 * <p>Run: {@code java ... ClipCheck <folder>} or the {@code WakeClipFolderTest} JUnit test (see WAKEGATE-CLIPS.md).
 */
public final class ClipCheck {
    static final int CHUNK = 1280;
    static final float AUTO_DB = 6f;
    static final float MOD_DB = 4f;
    static final int MOD_SPAN = 3;
    static final int TAIL = 3;

    /** One clip's result. */
    public static final class Clip {
        public final String name;
        public final boolean ambient;
        public final int chunks;
        public final int required;
        public final int missed;
        public final double skippedShare;
        public final String missedAt;
        public final String error;

        Clip(String name, boolean ambient, int chunks, int required, int missed, double skippedShare, String missedAt,
             String error) {
            this.name = name;
            this.ambient = ambient;
            this.chunks = chunks;
            this.required = required;
            this.missed = missed;
            this.skippedShare = skippedShare;
            this.missedAt = missedAt;
            this.error = error;
        }

        /** No wake-word chunk was kept from the models (and the clip could be read; a clip with no word found fails). */
        public boolean pass() {
            return error == null && (ambient || (required > 0 && missed == 0));
        }

        public String line() {
            if (error != null) return String.format(Locale.ROOT, "ERROR %-28s %s", name, error);
            String sec = String.format(Locale.ROOT, "%5.1f s", chunks * CHUNK / (double) WavClip.RATE);
            String skip = String.format(Locale.ROOT, "skipped %3d%%", Math.round(skippedShare * 100));
            if (ambient) return String.format(Locale.ROOT, "AMBNT %-28s %s  %s", name, sec, skip);
            if (required == 0) return String.format(Locale.ROOT, "FAIL  %-28s %s  %s  no wake word found (add %s)", name,
                    sec, skip, labelName(name));
            return String.format(Locale.ROOT, "%s %-28s %s  %s  word chunks %d, missed %d%s", missed == 0 ? "PASS " : "FAIL ",
                    name, sec, skip, required, missed, missed == 0 ? "" : " at " + missedAt);
        }
    }

    /** The whole folder's result. */
    public static final class Report {
        public final List<Clip> clips = new ArrayList<>();

        public int falseRejects() {
            int n = 0;
            for (Clip c : clips) if (!c.ambient && !c.pass()) n++;
            return n;
        }

        public int wordClips() {
            int n = 0;
            for (Clip c : clips) if (!c.ambient) n++;
            return n;
        }

        /** Skipped share over all ambient clips (falls back to all clips when there are none). */
        public double ambientSkipped() {
            long all = 0;
            double skipped = 0;
            boolean any = false;
            for (Clip c : clips) any |= c.ambient && c.error == null;
            for (Clip c : clips) {
                if (c.error != null || (any && !c.ambient)) continue;
                all += c.chunks;
                skipped += c.skippedShare * c.chunks;
            }
            return all == 0 ? 0 : skipped / all;
        }

        public String text() {
            StringBuilder sb = new StringBuilder();
            for (Clip c : clips) sb.append(c.line()).append('\n');
            sb.append(String.format(Locale.ROOT, "%d wake-word clips, %d false rejects; %d%% of audio skipped (%s)%n",
                    wordClips(), falseRejects(), Math.round(ambientSkipped() * 100),
                    hasAmbient() ? "ambient clips" : "all clips, no ambient clips"));
            sb.append(falseRejects() == 0 && wordClips() > 0 ? "RESULT: PASS" : "RESULT: FAIL").append('\n');
            return sb.toString();
        }

        private boolean hasAmbient() {
            for (Clip c : clips) if (c.ambient && c.error == null) return true;
            return false;
        }
    }

    private ClipCheck() {
    }

    /** Checks every .wav in {@code dir} (sorted by name). */
    public static Report run(File dir) {
        Report r = new Report();
        File[] files = dir.listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".wav"));
        if (files == null) return r;
        Arrays.sort(files);
        for (File f : files) r.clips.add(check(f));
        return r;
    }

    static Clip check(File wav) {
        String name = wav.getName();
        boolean ambient = name.toLowerCase(Locale.ROOT).startsWith("ambient");
        String[] err = new String[1];
        short[] pcm = WavClip.read(wav, err);
        if (pcm == null) return new Clip(name, ambient, 0, 0, 0, 0, "", err[0]);
        double[][] labels = labels(new File(wav.getParentFile(), labelName(name)));
        return check(name, ambient, pcm, labels);
    }

    /** Checks samples; {@code labels} are {start, end} seconds per wake word, or null to find them automatically. */
    public static Clip check(String name, boolean ambient, short[] pcm, double[][] labels) {
        int chunks = pcm.length / CHUNK;
        boolean[] work = new boolean[chunks];
        boolean[] ran = simulate(pcm, chunks, work);
        boolean[] need = ambient ? new boolean[chunks] : labels != null ? fromLabels(labels, chunks) : autoWord(pcm, chunks);
        int required = 0;
        int missed = 0;
        int ranCount = 0;
        StringBuilder at = new StringBuilder();
        int runStart = -1;
        for (int k = 0; k <= chunks; k++) {
            boolean miss = k < chunks && need[k] && !ran[k];
            if (k < chunks) {
                if (need[k]) required++;
                if (miss) missed++;
                if (work[k]) ranCount++;
            }
            if (miss && runStart < 0) runStart = k;
            if (!miss && runStart >= 0) {
                if (at.length() > 0) at.append(", ");
                at.append(String.format(Locale.ROOT, "%.2f-%.2f s", seconds(runStart), seconds(k)));
                runStart = -1;
            }
        }
        double skipped = chunks == 0 ? 0 : (chunks - ranCount) / (double) chunks;
        return new Clip(name, ambient, chunks, required, missed, skipped, at.toString(), null);
    }

    /**
     * Which chunks the phone would score exactly as without the gate (live, or in a whole catch-up); {@code work} gets
     * every chunk run through the models at all (the battery cost).
     */
    static boolean[] simulate(short[] pcm, int chunks, boolean[] work) {
        GateFeeder feeder = new GateFeeder(true, CHUNK);
        boolean[] ran = new boolean[chunks];
        short[] chunk = new short[CHUNK];
        for (int k = 0; k < chunks; k++) {
            System.arraycopy(pcm, k * CHUNK, chunk, 0, CHUNK);
            int n = feeder.offer(chunk, false);
            // The chunks handed out are always the newest n: the kept ones directly before this one, then this one.
            // Catch-up after a stretch longer than the ring gives inexact early scores: those count as not run (strict).
            for (int i = 0; i < n; i++) {
                work[k - n + 1 + i] = true;
                if (feeder.exact(i)) ran[k - n + 1 + i] = true;
            }
        }
        return ran;
    }

    static boolean[] fromLabels(double[][] labels, int chunks) {
        boolean[] need = new boolean[chunks];
        for (double[] l : labels) {
            int a = Math.max(0, (int) Math.floor(l[0] * WavClip.RATE / CHUNK));
            int b = Math.min(chunks - 1, (int) Math.ceil(l[1] * WavClip.RATE / CHUNK) + TAIL);
            for (int k = a; k <= b; k++) need[k] = true;
        }
        return need;
    }

    /** Speech-like chunks well above the clip's quiet level, plus a short tail after each run. */
    static boolean[] autoWord(short[] pcm, int chunks) {
        float[] max = new float[chunks];
        float[] min = new float[chunks];
        float[] lv = new float[2];
        for (int k = 0; k < chunks; k++) {
            EnergyGate.levels(pcm, k * CHUNK, CHUNK, lv);
            max[k] = lv[0];
            min[k] = lv[1];
        }
        boolean[] need = new boolean[chunks];
        if (chunks == 0) return need;
        float[] sorted = max.clone();
        Arrays.sort(sorted);
        float quiet = sorted[chunks / 10];
        for (int k = 0; k < chunks; k++) {
            if (max[k] < quiet + AUTO_DB) continue;
            float lo = max[k];
            float hi = max[k];
            for (int j = Math.max(0, k - MOD_SPAN); j <= Math.min(chunks - 1, k + MOD_SPAN); j++) {
                lo = Math.min(lo, max[j]);
                hi = Math.max(hi, max[j]);
            }
            if (max[k] - min[k] >= MOD_DB || hi - lo >= MOD_DB) need[k] = true;
        }
        boolean[] out = need.clone();
        for (int k = 0; k < chunks; k++) {
            if (need[k] && (k + 1 >= chunks || !need[k + 1])) {
                for (int t = 1; t <= TAIL && k + t < chunks; t++) out[k + t] = true;
            }
        }
        return out;
    }

    static double[][] labels(File txt) {
        if (!txt.isFile()) return null;
        List<double[]> out = new ArrayList<>();
        try {
            for (String line : Files.readAllLines(txt.toPath(), StandardCharsets.UTF_8)) {
                String[] p = line.trim().split("[\\s,;]+");
                if (p.length < 2 || p[0].startsWith("#")) continue;
                try {
                    out.add(new double[]{Double.parseDouble(p[0]), Double.parseDouble(p[1])});
                } catch (NumberFormatException ignored) {
                    // not a label line
                }
            }
        } catch (java.io.IOException | RuntimeException e) {
            return null;
        }
        return out.isEmpty() ? null : out.toArray(new double[0][]);
    }

    static String labelName(String wavName) {
        int dot = wavName.lastIndexOf('.');
        return (dot > 0 ? wavName.substring(0, dot) : wavName) + ".txt";
    }

    private static double seconds(int chunk) {
        return chunk * CHUNK / (double) WavClip.RATE;
    }

    /** {@code java -cp ... ClipCheck <folder>}: prints the report; exit code 1 on any false reject. */
    public static void main(String[] args) {
        File dir = new File(args.length > 0 ? args[0] : "app/src/test/resources/wakeclips");
        Report r = run(dir);
        if (r.clips.isEmpty()) {
            System.out.println("No .wav clips in " + dir.getAbsolutePath());
            return;
        }
        System.out.print(r.text());
        if (r.falseRejects() > 0 || r.wordClips() == 0) System.exit(1);
    }
}
