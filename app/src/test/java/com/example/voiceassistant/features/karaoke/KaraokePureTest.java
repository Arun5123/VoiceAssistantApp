package com.example.voiceassistant.features.karaoke;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class KaraokePureTest {
    @Test
    public void wavHeaderAndFile() throws Exception {
        byte[] h = WavWriter.header(44100, 2, 1000);
        assertEquals('R', h[0]);
        assertEquals(36 + 1000, (h[4] & 0xff) | ((h[5] & 0xff) << 8));
        assertEquals(44100, (h[24] & 0xff) | ((h[25] & 0xff) << 8) | ((h[26] & 0xff) << 16));
        File f = File.createTempFile("kar", ".wav");
        WavWriter w = new WavWriter(f, 8000, 2);
        w.write(new short[] {1, -1, 256, 2}, 4);
        assertTrue(w.finish());
        byte[] b = Files.readAllBytes(f.toPath());
        assertEquals(44 + 8, b.length);
        assertEquals(8, b[40]);
        assertEquals(1, b[44]);
        assertEquals(-1, b[46]);
        assertEquals(1, b[49]);
        f.delete();
        assertEquals(32767, WavWriter.toShort(2f));
        assertEquals(-32768, WavWriter.toShort(-2f));
    }

    @Test
    public void centreCancelRemovesVoiceKeepsBass() {
        int rate = 44100;
        int n = rate * 2;
        short[] s = new short[n * 2];
        for (int i = 0; i < n; i++) {
            double t = i / (double) rate;
            short voice = (short) (8000 * Math.sin(2 * Math.PI * 1000 * t));
            short bass = (short) (8000 * Math.sin(2 * Math.PI * 50 * t));
            short instL = (short) (6000 * Math.sin(2 * Math.PI * 2000 * t));
            short instR = (short) (-6000 * Math.sin(2 * Math.PI * 2000 * t));
            s[2 * i] = (short) (voice + bass + instL);
            s[2 * i + 1] = (short) (voice + bass + instR);
        }
        CentreCancel cc = new CentreCancel(rate);
        cc.process(s, s.length);
        assertFalse(cc.looksMono());
        // Energy at 1 kHz (voice) must be tiny; at 50 Hz (bass) strong; at 2 kHz (side) strong.
        assertTrue(power(s, rate, 1000) < 0.02 * power(s, rate, 2000));
        assertTrue(power(s, rate, 50) > 0.3 * power(s, rate, 2000));
        assertEquals(s[2 * 1000], s[2 * 1000 + 1]);
    }

    private static double power(short[] s, int rate, double hz) {
        double re = 0, im = 0;
        int frames = s.length / 2;
        for (int i = rate / 2; i < frames; i++) {
            double a = 2 * Math.PI * hz * i / rate;
            re += s[2 * i] * Math.cos(a);
            im += s[2 * i] * Math.sin(a);
        }
        return (re * re + im * im) / ((double) frames * frames);
    }

    @Test
    public void monoDetected() {
        short[] s = new short[2000];
        for (int i = 0; i < 1000; i++) {
            s[2 * i] = (short) (i * 7 % 3000);
            s[2 * i + 1] = s[2 * i];
        }
        CentreCancel cc = new CentreCancel(44100);
        cc.process(s, s.length);
        assertTrue(cc.looksMono());
    }

    @Test
    public void chunkPlanCovers() {
        List<int[]> p = Chunker.plan(100, 40, 10);
        assertEquals(3, p.size());
        assertArrayEquals(new int[] {0, 40}, p.get(0));
        assertArrayEquals(new int[] {30, 40}, p.get(1));
        assertArrayEquals(new int[] {60, 40}, p.get(2));
        assertEquals(1, Chunker.plan(30, 40, 10).size());
        assertTrue(Chunker.plan(0, 40, 10).isEmpty());
        assertTrue(Chunker.plan(10, 10, 10).isEmpty());
        List<int[]> q = Chunker.plan(95, 40, 10);
        assertEquals(95, q.get(q.size() - 1)[0] + q.get(q.size() - 1)[1]);
    }

    @Test
    public void overlapAddReconstructsConstantSignal() {
        int total = 1000;
        float[] sig = new float[total];
        Arrays.fill(sig, 0.5f);
        List<int[]> plan = Chunker.plan(total, 300, 50);
        Chunker.Joiner j = new Chunker.Joiner(50);
        List<Float> out = new ArrayList<>();
        for (int i = 0; i < plan.size(); i++) {
            int[] c = plan.get(i);
            float[] ch = Arrays.copyOfRange(sig, c[0], c[0] + c[1]);
            for (float v : j.add(ch, i == plan.size() - 1)) out.add(v);
        }
        assertEquals(total, out.size());
        for (float v : out) assertEquals(0.5f, v, 1e-5f);
    }

    @Test
    public void aiPipelineWithFakeEngine() throws Exception {
        int rate = 1000;
        int frames = rate * 40;
        short[] st = new short[frames * 2];
        for (int i = 0; i < frames; i++) {
            st[2 * i] = 1000;
            st[2 * i + 1] = -1000;
        }
        StemEngine e = new StemEngine() {
            public int sampleRate() { return 1000; }
            public boolean load(File f) { return true; }
            public float[][] instrumental(float[] l, float[] r, int rt) { return new float[][] {l.clone(), r.clone()}; }
            public void close() { }
        };
        File f = File.createTempFile("aip", ".wav");
        WavWriter w = new WavWriter(f, rate, 2);
        int[] last = {0};
        assertTrue(AiPipeline.separate(st, st.length, rate, e, w, p -> last[0] = p, () -> false));
        assertTrue(w.finish());
        assertEquals(100, last[0]);
        assertEquals((long) frames * 4, w.dataBytes());
        f.delete();
        WavWriter w2 = new WavWriter(f, rate, 2);
        assertFalse(AiPipeline.separate(st, st.length, rate, e, w2, p -> { }, () -> true));
        w2.finish();
        f.delete();
    }

    @Test
    public void cacheNamesAndEviction() {
        String a = KaraokeCache.fileName("content://x/1", 1000, 1);
        assertEquals(a, KaraokeCache.fileName("content://x/1", 1000, 1));
        assertNotEquals(a, KaraokeCache.fileName("content://x/1", 1000, 2));
        assertNotEquals(a, KaraokeCache.fileName("content://x/2", 1000, 1));
        assertTrue(a.startsWith("q-") && a.endsWith(".wav"));
        assertTrue(KaraokeCache.fileName("k", 1, 2).startsWith("a-"));
        List<KaraokeCache.Entry> es = Arrays.asList(new KaraokeCache.Entry("old", 600, 1), new KaraokeCache.Entry("mid", 600, 5),
                new KaraokeCache.Entry("new", 600, 9));
        assertEquals(Arrays.asList("old"), KaraokeCache.evict(es, 1300, null));
        assertEquals(Arrays.asList("mid", "new"), KaraokeCache.evict(es, 700, "old"));
        assertTrue(KaraokeCache.evict(es, 5000, null).isEmpty());
    }

    @Test
    public void manifestAndSha() throws Exception {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", KaraokeCache.sha256Hex("abc"));
        File f = File.createTempFile("mod", ".onnx");
        try (FileOutputStream o = new FileOutputStream(f)) {
            o.write("abc".getBytes("UTF-8"));
        }
        String h = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
        assertEquals(h, ModelManifest.sha256Of(f));
        assertTrue(new ModelManifest("m", "https://example.com/m", h.toUpperCase(), 40_000_000).matches(f));
        assertFalse(new ModelManifest("m", "http://example.com/m", h, 1).configured());
        assertFalse(new ModelManifest("m", "https://example.com/m", "abc", 1).configured());
        assertFalse(ModelManifest.current().configured());
        assertFalse(new ModelManifest("m", "https://example.com/m", "0".repeat(64), 1).matches(f));
        assertEquals("about 40 megabytes", new ModelManifest("m", "u", h, 40_000_000).sizeWords());
        f.delete();
    }

    @Test
    public void batteryRule() {
        assertTrue(BatteryGate.shouldPause(19, false));
        assertFalse(BatteryGate.shouldPause(19, true));
        assertFalse(BatteryGate.shouldPause(20, false));
        assertFalse(BatteryGate.shouldPause(-1, false));
    }

    @Test
    public void mixHelpers() {
        short[] six = {1, 2, 3, 4, 5, 6};
        assertArrayEquals(new short[] {1, 2, 4, 5}, KaraokeMix.stereoOf(six, 6, 3));
        assertArrayEquals(new short[] {7, 7, 8, 8}, KaraokeMix.stereoOf(new short[] {7, 8}, 2, 1));
        KaraokeMix.Buf b = new KaraokeMix.Buf(1);
        b.add(new short[2000], 2000);
        b.add(new short[2000], 2000);
        assertEquals(4000, b.size);
    }

    @Test
    public void commands() {
        assertEquals(KaraokeCommands.Kind.DOWNLOAD_MODEL, KaraokeCommands.parse("download the karaoke model"));
        assertEquals(KaraokeCommands.Kind.STATUS, KaraokeCommands.parse("Karaoke status?"));
        assertEquals(KaraokeCommands.Kind.CLEAR_CACHE, KaraokeCommands.parse("clear karaoke cache"));
        assertEquals(KaraokeCommands.Kind.MAKE_COPY, KaraokeCommands.parse("make karaoke version of this song"));
        assertNull(KaraokeCommands.parse("play karaoke songs"));
        assertNull(KaraokeCommands.parse("turn on karaoke"));
        assertNull(KaraokeCommands.parse("download the song"));
        assertNull(KaraokeCommands.parse("clear the cache"));
        assertTrue(KaraokeCommands.wantsAi("make ai karaoke version of this song"));
    }
}
