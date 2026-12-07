package com.example.voiceassistant.features.wakegate;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** The scenarios the gate must never get wrong, as synthetic clips. */
public class ClipCheckTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static ClipCheck.Clip wordAt(String name, double[] x, double at) {
        ClipCheck.Clip c = ClipCheck.check(name, false, SynthAudioTest.pcm(x), new double[][]{{at, at + 0.85}});
        System.out.println(c.line());
        return c;
    }

    @Test
    public void silenceThenWord() {
        double[] x = SynthAudioTest.noise(20, -72, 1);
        SynthAudioTest.mix(x, SynthAudioTest.word(-32, 2), 10.0);
        ClipCheck.Clip c = wordAt("silence-word", x, 10.0);
        assertTrue(c.line(), c.pass());
        // One sound costs about 60 chunks of model work (32 caught up, the word, 15 of hangover); the rest is skipped.
        assertTrue(c.line(), c.skippedShare > 0.6);
    }

    @Test
    public void quietSpeechRightAfterLoudNoise() {
        double[] x = SynthAudioTest.concat(SynthAudioTest.noise(3, -72, 3), SynthAudioTest.fan(4, -25, 4), SynthAudioTest.noise(4, -72, 5));
        SynthAudioTest.mix(x, SynthAudioTest.word(-50, 6), 7.0); // starts the moment the loud noise stops
        assertTrue(wordAt("loud-then-soft", x, 7.0).pass());
    }

    @Test
    public void quietSpeechAfterLongLoudNoise() {
        double[] x = SynthAudioTest.concat(SynthAudioTest.fan(15, -30, 7), SynthAudioTest.noise(4, -70, 8)); // no quiet room before it
        SynthAudioTest.mix(x, SynthAudioTest.word(-52, 9), 15.1);
        assertTrue(wordAt("long-loud-then-soft", x, 15.1).pass());
    }

    @Test
    public void wordOverFanNoise() {
        double[] x = SynthAudioTest.fan(30, -42, 10);
        SynthAudioTest.mix(x, SynthAudioTest.word(-35, 11), 24.0); // only ~7 dB over the fan
        ClipCheck.Clip c = wordAt("fan-word", x, 24.0);
        assertTrue(c.line(), c.pass());
        assertTrue(c.line(), c.skippedShare > 0.4);
    }

    @Test
    public void softSpokenWord() {
        double[] x = SynthAudioTest.noise(8, -68, 12);
        SynthAudioTest.mix(x, SynthAudioTest.word(-58, 13), 5.0); // 10 dB over a quiet room, e.g. said softly from across the room
        assertTrue(wordAt("soft-word", x, 5.0).pass());
    }

    @Test
    public void wordAtTheVeryStart() {
        double[] x = SynthAudioTest.noise(5, -70, 14);
        SynthAudioTest.mix(x, SynthAudioTest.word(-35, 15), 0.1);
        assertTrue(wordAt("start-word", x, 0.1).pass());
    }

    @Test
    public void ambientQuietRoomIsMostlySkipped() {
        double[] x = SynthAudioTest.noise(60, -70, 16);
        ClipCheck.Clip c = ClipCheck.check("ambient-room", true, SynthAudioTest.pcm(x), null);
        assertTrue(c.pass());
        assertTrue(c.line(), c.skippedShare > 0.9);
    }

    @Test
    public void autoFindsTheWordAndIgnoresSteadyNoise() {
        double[] x = SynthAudioTest.fan(12, -45, 17);
        SynthAudioTest.mix(x, SynthAudioTest.word(-30, 18), 8.0);
        boolean[] need = ClipCheck.autoWord(SynthAudioTest.pcm(x), x.length / 1280);
        int word = 0;
        int other = 0;
        for (int k = 0; k < need.length; k++) {
            if (!need[k]) continue;
            double t = k * 0.08;
            if (t >= 7.9 && t <= 9.2) word++;
            else other++;
        }
        assertTrue("word chunks " + word, word >= 8);
        assertEquals("steady fan counted as speech", 0, other);
    }

    /** A gate that is closed through the whole word is reported as a false reject (the check can fail). */
    @Test
    public void reportsAMissedWord() {
        // A word buried below a loud steady noise the gate has learned: the gate stays closed, the check must say so.
        double[] x = SynthAudioTest.fan(25, -30, 19);
        SynthAudioTest.mix(x, SynthAudioTest.word(-60, 20), 20.0);
        ClipCheck.Clip c = ClipCheck.check("buried", false, SynthAudioTest.pcm(x), new double[][]{{20.0, 20.85}});
        assertFalse(c.line(), c.pass());
        assertTrue(c.line(), c.missedAt.contains("20."));
    }

    @Test
    public void folderRunWithWavFilesAndLabels() throws Exception {
        File dir = tmp.newFolder("clips");
        double[] a = SynthAudioTest.noise(6, -70, 21);
        SynthAudioTest.mix(a, SynthAudioTest.word(-35, 22), 3.0);
        assertTrue(WavClip.write(new File(dir, "quiet-room-1.wav"), SynthAudioTest.pcm(a)));
        double[] b = SynthAudioTest.fan(15, -45, 23);
        SynthAudioTest.mix(b, SynthAudioTest.word(-36, 24), 11.0);
        assertTrue(WavClip.write(new File(dir, "fan-1.wav"), SynthAudioTest.pcm(b)));
        Files.write(new File(dir, "fan-1.txt").toPath(), "# start end\n11.0 11.85\n".getBytes(StandardCharsets.UTF_8));
        assertTrue(WavClip.write(new File(dir, "ambient-1.wav"), SynthAudioTest.pcm(SynthAudioTest.noise(30, -70, 25))));
        Files.write(new File(dir, "broken.wav").toPath(), "nope".getBytes(StandardCharsets.UTF_8));
        ClipCheck.Report r = ClipCheck.run(dir);
        System.out.print(r.text());
        assertEquals(4, r.clips.size());
        assertEquals(3, r.wordClips()); // broken.wav counts as a wake-word clip that failed
        assertEquals(1, r.falseRejects());
        assertTrue(r.text().contains("ERROR broken.wav"));
        assertTrue(r.ambientSkipped() > 0.9);
        new File(dir, "broken.wav").delete();
        ClipCheck.Report ok = ClipCheck.run(dir);
        assertEquals(0, ok.falseRejects());
        assertTrue(ok.text().contains("RESULT: PASS"));
    }

    @Test
    public void wavReadsStereoAndOtherRates() throws Exception {
        // 44.1 kHz stereo, 1 s of a 440 Hz tone: comes back as about 16000 mono samples.
        int rate = 44_100;
        int frames = rate;
        byte[] b = new byte[44 + frames * 4];
        String[] tags = {"RIFF", "WAVE", "fmt ", "data"};
        int[] at = {0, 8, 12, 36};
        for (int t = 0; t < 4; t++) for (int i = 0; i < 4; i++) b[at[t] + i] = (byte) tags[t].charAt(i);
        le(b, 4, 36 + frames * 4, 4);
        le(b, 16, 16, 4);
        le(b, 20, 1, 2);
        le(b, 22, 2, 2);
        le(b, 24, rate, 4);
        le(b, 28, rate * 4, 4);
        le(b, 32, 4, 2);
        le(b, 34, 16, 2);
        le(b, 40, frames * 4, 4);
        for (int f = 0; f < frames; f++) {
            int v = (int) (10000 * Math.sin(2 * Math.PI * 440 * f / rate));
            le(b, 44 + f * 4, v, 2);
            le(b, 46 + f * 4, v, 2);
        }
        short[] pcm = WavClip.parse(b, null);
        assertNotNull(pcm);
        assertTrue(Math.abs(pcm.length - 16000) <= 1);
        int peak = 0;
        for (short s : pcm) peak = Math.max(peak, Math.abs(s));
        assertTrue("peak " + peak, peak > 9500 && peak <= 10000);
        String[] err = new String[1];
        b[20] = 3; // float format
        assertNull(WavClip.parse(b, err));
        assertTrue(err[0], err[0].contains("16-bit PCM"));
    }

    @Test
    public void wavRoundTrip() throws Exception {
        File f = tmp.newFile("r.wav");
        short[] pcm = SynthAudioTest.pcm(SynthAudioTest.word(-20, 26));
        assertTrue(WavClip.write(f, pcm));
        short[] back = WavClip.read(f, null);
        assertNotNull(back);
        assertEquals(pcm.length, back.length);
        for (int i = 0; i < pcm.length; i++) assertEquals(pcm[i], back[i]);
    }

    private static void le(byte[] b, int at, int v, int bytes) {
        for (int i = 0; i < bytes; i++) b[at + i] = (byte) (v >> (8 * i));
    }
}
