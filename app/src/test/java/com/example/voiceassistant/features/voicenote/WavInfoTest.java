package com.example.voiceassistant.features.voicenote;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;

public class WavInfoTest {

    /** A canonical 44-byte PCM header; {@code dataSize} as written in the header. */
    static byte[] header(int rate, int channels, int bits, long dataSize) {
        byte[] b = new byte[44];
        put(b, 0, "RIFF");
        le32(b, 4, 36 + dataSize);
        put(b, 8, "WAVE");
        put(b, 12, "fmt ");
        le32(b, 16, 16);
        le16(b, 20, 1);
        le16(b, 22, channels);
        le32(b, 24, rate);
        le32(b, 28, (long) rate * channels * bits / 8);
        le16(b, 32, channels * bits / 8);
        le16(b, 34, bits);
        put(b, 36, "data");
        le32(b, 40, dataSize);
        return b;
    }

    private static void put(byte[] b, int at, String s) {
        for (int i = 0; i < 4; i++) b[at + i] = (byte) s.charAt(i);
    }

    private static void le16(byte[] b, int at, int v) {
        b[at] = (byte) v;
        b[at + 1] = (byte) (v >> 8);
    }

    private static void le32(byte[] b, int at, long v) {
        for (int i = 0; i < 4; i++) b[at + i] = (byte) (v >> (8 * i));
    }

    @Test
    public void parsesTheEngineHeader() {
        WavInfo w = WavInfo.parse(header(22050, 1, 16, 220500), 44, 44 + 220500);
        assertEquals(22050, w.sampleRate);
        assertEquals(1, w.channels);
        assertEquals(16, w.bitsPerSample);
        assertEquals(44, w.dataOffset);
        assertEquals(220500, w.dataLength);
        assertEquals(44100, w.bytesPerSecond());
        assertEquals(5, w.seconds());
    }

    @Test
    public void streamingHeaderWithZeroSizeUsesTheFileLength() {
        WavInfo w = WavInfo.parse(header(16000, 1, 16, 0), 44, 44 + 64000);
        assertEquals(64000, w.dataLength);
        assertEquals(2, w.seconds());
        WavInfo tooBig = WavInfo.parse(header(16000, 1, 16, 0xFFFFFFFFL), 44, 44 + 32000);
        assertEquals(32000, tooBig.dataLength);
        assertEquals(1, tooBig.seconds());
    }

    @Test
    public void rejectsOtherFiles() {
        assertNull(WavInfo.parse(new byte[10], 10, 10));
        byte[] notWave = header(16000, 1, 16, 100);
        notWave[8] = 'X';
        assertNull(WavInfo.parse(notWave, 44, 144));
        byte[] notPcm = header(16000, 1, 16, 100);
        notPcm[20] = 3; // float
        assertNull(WavInfo.parse(notPcm, 44, 144));
    }

    @Test
    public void pcmReaderStopsAtTheDataChunk() throws IOException {
        byte[] head = new byte[]{9, 9, 1, 2, 3, 4};
        AudioEncoder.PcmReader r = new AudioEncoder.PcmReader(head, 2, head.length,
                new ByteArrayInputStream(new byte[]{5, 6, 7, 8, 99, 99}), 8);
        byte[] out = new byte[6];
        assertEquals(6, r.read(out));
        assertEquals(1, out[0]);
        assertEquals(6, out[5]);
        assertEquals(2, r.read(out));
        assertEquals(7, out[0]);
        assertEquals(0, r.read(out));
    }

    @Test
    public void chatHelpers() {
        assertEquals("919876543210", ChatSender.internationalNumber("098765 43210", "91"));
        assertEquals("447700900123", ChatSender.internationalNumber("+44 7700 900123", "91"));
        assertEquals("447700900123", ChatSender.internationalNumber("0044 7700 900123", "91"));
        assertEquals("audio/mp4", ChatSender.mimeType("jarvis_note_1.m4a"));
        assertEquals("audio/wav", ChatSender.mimeType("jarvis_note_1.wav"));
        assertEquals(true, ChatPicker.matchesName("Ravi Kumar, online", "ravi kumar"));
        assertEquals(false, ChatPicker.matchesName("Ravi's group", "ravi"));
        assertEquals(true, ChatPicker.matchesName("Amma", "Amma"));
    }
}
