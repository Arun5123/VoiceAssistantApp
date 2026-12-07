package com.example.voiceassistant.features.voiceid;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Random;

public class SpeechFramesTest {
    private static final int RATE = SpeechFrames.RATE;

    /** Room noise of the given loudness. */
    private static void noise(short[] pcm, int from, int to, double rms, Random r) {
        for (int i = from; i < to; i++) pcm[i] = (short) Math.round(r.nextGaussian() * rms);
    }

    /** A loud vowel-like tone. */
    private static void tone(short[] pcm, int from, int to, double amplitude) {
        for (int i = from; i < to; i++) pcm[i] = (short) Math.round(amplitude * Math.sin(2 * Math.PI * 220 * i / RATE));
    }

    @Test
    public void keepsTheSpeechAndDropsTheSilence() {
        Random r = new Random(1);
        short[] pcm = new short[3 * RATE];
        noise(pcm, 0, pcm.length, 30, r);
        tone(pcm, RATE, 2 * RATE, 3000); // one second of "speech" in the middle
        short[] speech = SpeechFrames.speech(pcm, pcm.length);
        float seconds = SpeechFrames.seconds(speech.length);
        // the second of speech plus at most 60 ms of hang-over on each side
        assertTrue(seconds >= 1.0f && seconds <= 1.0f + 2 * SpeechFrames.HANG * SpeechFrames.FRAME / (float) RATE + 0.001f);
    }

    @Test
    public void quietRoomHasNoSpeech() {
        Random r = new Random(2);
        short[] pcm = new short[2 * RATE];
        noise(pcm, 0, pcm.length, 40, r); // below MIN_RMS everywhere
        assertEquals(0, SpeechFrames.speech(pcm, pcm.length).length);
    }

    @Test
    public void allSpeechClipKeepsTheLoudSyllables() {
        short[] pcm = new short[2 * RATE];
        // syllables: a 220 Hz voice whose loudness swings four times a second, never silent
        for (int i = 0; i < pcm.length; i++) {
            double envelope = 0.5 + 0.45 * Math.sin(2 * Math.PI * 4 * i / RATE);
            pcm[i] = (short) Math.round(4000 * envelope * Math.sin(2 * Math.PI * 220 * i / RATE));
        }
        assertTrue(SpeechFrames.speech(pcm, pcm.length).length > pcm.length * 0.3);
    }

    @Test
    public void steadyLoudNoiseIsNotSpeech() {
        // This phone's microphone floor is about 400 RMS: that alone must never count as speech.
        Random r = new Random(4);
        short[] pcm = new short[6 * RATE];
        noise(pcm, 0, pcm.length, 400, r);
        assertEquals(0, SpeechFrames.speech(pcm, pcm.length).length);
    }

    @Test
    public void cracklingNoiseIsNotSpeech() {
        // Noise whose loudness wanders (a busy room heard from far away) by up to twice its floor.
        Random r = new Random(6);
        short[] pcm = new short[6 * RATE];
        for (int f = 0; f < pcm.length / SpeechFrames.FRAME; f++) {
            noise(pcm, f * SpeechFrames.FRAME, (f + 1) * SpeechFrames.FRAME, 150 * (1 + r.nextDouble()), r);
        }
        assertEquals(0, SpeechFrames.speech(pcm, pcm.length).length);
    }

    @Test
    public void speechOverLoudNoiseIsFound() {
        Random r = new Random(5);
        short[] pcm = new short[4 * RATE];
        noise(pcm, 0, pcm.length, 400, r);
        tone(pcm, RATE, 2 * RATE, 3000);
        float seconds = SpeechFrames.seconds(SpeechFrames.speech(pcm, pcm.length).length);
        assertTrue("got " + seconds, seconds >= 1.0f && seconds <= 1.2f);
    }

    @Test
    public void shortAndEmptyClips() {
        assertEquals(0, SpeechFrames.speech(new short[100], 100).length);
        assertEquals(0, SpeechFrames.speech(new short[0], 0).length);
        // length beyond the array is ignored
        assertEquals(0, SpeechFrames.speech(new short[320], 10_000).length);
    }

    @Test
    public void tailTakesTheEnd() {
        short[] pcm = {1, 2, 3, 4, 5};
        assertArrayEquals(new short[]{4, 5}, SpeechFrames.tail(pcm, 2));
        assertArrayEquals(pcm, SpeechFrames.tail(pcm, 9));
    }
}
