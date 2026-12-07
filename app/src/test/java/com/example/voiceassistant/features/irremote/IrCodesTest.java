package com.example.voiceassistant.features.irremote;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class IrCodesTest {

    /** Reads a NEC/Samsung pattern back as the 32-bit code remote listings print (bits in the order sent). */
    private static long decodePulseDistance(int[] p) {
        long code = 0;
        for (int i = 0; i < 32; i++) {
            int space = p[3 + 2 * i];
            code = (code << 1) | (space > 1000 ? 1 : 0);
        }
        return code;
    }

    @Test
    public void lgPowerIsTheWellKnown20DF10EF() {
        IrCodes.Signal s = IrCodes.tv(IrCodes.Brand.LG, IrCodes.Key.POWER);
        assertEquals(38000, s.frequency);
        assertEquals(2 + 64 + 1, s.pattern.length);
        assertEquals(9000, s.pattern[0]);
        assertEquals(4500, s.pattern[1]);
        assertEquals(0x20DF10EFL, decodePulseDistance(s.pattern));
    }

    @Test
    public void lgVolumeAndMute() {
        assertEquals(0x20DF40BFL, decodePulseDistance(IrCodes.tv(IrCodes.Brand.LG, IrCodes.Key.VOLUME_UP).pattern));
        assertEquals(0x20DFC03FL, decodePulseDistance(IrCodes.tv(IrCodes.Brand.LG, IrCodes.Key.VOLUME_DOWN).pattern));
        assertEquals(0x20DF906FL, decodePulseDistance(IrCodes.tv(IrCodes.Brand.LG, IrCodes.Key.MUTE).pattern));
        assertEquals(0x20DF00FFL, decodePulseDistance(IrCodes.tv(IrCodes.Brand.LG, IrCodes.Key.CHANNEL_UP).pattern));
    }

    @Test
    public void samsungPowerIsE0E040BF() {
        IrCodes.Signal s = IrCodes.tv(IrCodes.Brand.SAMSUNG, IrCodes.Key.POWER);
        assertEquals(4500, s.pattern[0]);
        assertEquals(4500, s.pattern[1]);
        assertEquals(0xE0E040BFL, decodePulseDistance(s.pattern));
        assertEquals(0xE0E0E01FL, decodePulseDistance(IrCodes.tv(IrCodes.Brand.SAMSUNG, IrCodes.Key.VOLUME_UP).pattern));
        assertEquals(0xE0E0F00FL, decodePulseDistance(IrCodes.tv(IrCodes.Brand.SAMSUNG, IrCodes.Key.MUTE).pattern));
    }

    @Test
    public void sonyPowerIsSentThreeTimes() {
        IrCodes.Signal s = IrCodes.tv(IrCodes.Brand.SONY, IrCodes.Key.POWER);
        assertEquals(40000, s.frequency);
        assertEquals(3 * 26 - 1, s.pattern.length);
        // First frame: header then 12 bits LSB first: command 21 = 1010100 (LSB first 1,0,1,0,1,0,0), address 1.
        int[] expectBits = {1, 0, 1, 0, 1, 0, 0, 1, 0, 0, 0, 0};
        assertEquals(2400, s.pattern[0]);
        for (int i = 0; i < 12; i++) {
            assertEquals("bit " + i, expectBits[i] == 1 ? 1200 : 600, s.pattern[2 + 2 * i]);
        }
        long firstFrame = 0;
        for (int i = 0; i < 26; i++) firstFrame += s.pattern[i];
        assertEquals(45000, firstFrame);
    }

    @Test
    public void lgAcWordsMatchTheKnownCodes() {
        assertEquals(0x88C0051L, IrCodes.lgAcCode(false, 24));
        assertEquals(0x8800347L, IrCodes.withChecksum(0x8800340L));
        assertEquals(0x880095EL, IrCodes.lgAcCode(true, 24));
        assertEquals(IrCodes.lgAcCode(true, 18), IrCodes.lgAcCode(true, 10)); // clamped
        IrCodes.Signal s = IrCodes.lgAc(false, 24);
        assertEquals(2 + 56 + 1, s.pattern.length);
        long back = 0;
        for (int i = 0; i < 28; i++) back = (back << 1) | (s.pattern[3 + 2 * i] > 1000 ? 1 : 0);
        assertEquals(0x88C0051L, back);
    }

    @Test
    public void everySignalFitsTheTwoSecondLimit() {
        for (IrCodes.Brand b : IrCodes.Brand.values()) {
            for (IrCodes.Key k : IrCodes.Key.values()) {
                IrCodes.Signal s = IrCodes.tv(b, k);
                assertTrue(b + " " + k, s.duration() < 2_000_000L);
                assertEquals("starts with a mark and ends with one", 1, s.pattern.length % 2);
            }
        }
    }
}
