package com.example.voiceassistant.features.irremote;

import java.util.ArrayList;
import java.util.List;

/**
 * Built-in infrared remote codes, as the on/off microsecond patterns {@code ConsumerIrManager.transmit}
 * wants. Pure Java.
 * <ul>
 *   <li>TVs: Samsung (Samsung32 protocol, address 0x07), LG (NEC, address 0x04), Sony (SIRC 12-bit, address 1):
 *       power, volume up/down, mute, channel up/down. Power is the remote's single power button (a toggle).</li>
 *   <li>ACs: LG (LG 28-bit): power off, and on in cool mode at a chosen temperature. Most other AC brands
 *       (Voltas, Daikin, Blue Star, Samsung...) send their whole state in long frames, so they aren't built in.</li>
 * </ul>
 */
final class IrCodes {
    private IrCodes() {}

    enum Brand { SAMSUNG, LG, SONY }

    enum Key { POWER, VOLUME_UP, VOLUME_DOWN, MUTE, CHANNEL_UP, CHANNEL_DOWN }

    /** One thing to send: carrier frequency in Hz and the alternating on/off durations in microseconds. */
    static final class Signal {
        final int frequency;
        final int[] pattern;

        Signal(int frequency, int[] pattern) {
            this.frequency = frequency;
            this.pattern = pattern;
        }

        /** Total time on air, microseconds. */
        long duration() {
            long d = 0;
            for (int p : pattern) d += p;
            return d;
        }
    }

    // ------------------------------------------------------------------ code tables

    /** Samsung32 commands (address 0x07). */
    private static int samsungCommand(Key k) {
        switch (k) {
            case POWER: return 0x02;
            case VOLUME_UP: return 0x07;
            case VOLUME_DOWN: return 0x0B;
            case MUTE: return 0x0F;
            case CHANNEL_UP: return 0x12;
            default: return 0x10; // CHANNEL_DOWN
        }
    }

    /** LG TV NEC commands (address 0x04): power is 0x20DF10EF on the usual remote listings. */
    private static int lgCommand(Key k) {
        switch (k) {
            case POWER: return 0x08;
            case VOLUME_UP: return 0x02;
            case VOLUME_DOWN: return 0x03;
            case MUTE: return 0x09;
            case CHANNEL_UP: return 0x00;
            default: return 0x01;
        }
    }

    /** Sony SIRC commands (device 1 = TV). */
    private static int sonyCommand(Key k) {
        switch (k) {
            case POWER: return 21;
            case VOLUME_UP: return 18;
            case VOLUME_DOWN: return 19;
            case MUTE: return 20;
            case CHANNEL_UP: return 16;
            default: return 17;
        }
    }

    static Signal tv(Brand brand, Key key) {
        switch (brand) {
            case SAMSUNG: return samsung(0x07, samsungCommand(key));
            case LG: return nec(0x04, lgCommand(key));
            default: return sony12(1, sonyCommand(key));
        }
    }

    // ------------------------------------------------------------------ AC

    static final int AC_MIN_C = 18;
    static final int AC_MAX_C = 30;
    static final int AC_DEFAULT_C = 24;

    /** LG AC 28-bit word: 0x88, power nibble (0 on, C off), mode (0 cool), temperature-15, fan (5 auto), nibble checksum. */
    static long lgAcCode(boolean on, int tempC) {
        if (!on) return withChecksum(0x88C0050L); // = 0x88C0051, LG's "AC off"
        int t = Math.max(AC_MIN_C, Math.min(AC_MAX_C, tempC)) - 15;
        long word = (0x88L << 20) | ((long) t << 8) | (5L << 4);
        return withChecksum(word);
    }

    /** Sets the low nibble to the sum of the other six nibbles (mod 16). */
    static long withChecksum(long word) {
        long w = word & ~0xFL;
        int sum = 0;
        for (int shift = 4; shift < 28; shift += 4) sum += (int) ((w >> shift) & 0xF);
        return w | (sum & 0xF);
    }

    static Signal lgAc(boolean on, int tempC) {
        return lg28(lgAcCode(on, tempC));
    }

    // ------------------------------------------------------------------ protocols

    /** NEC: 9 ms mark, 4.5 ms space, address, ~address, command, ~command (LSB first), stop mark. 38 kHz. */
    static Signal nec(int address, int command) {
        List<Integer> p = new ArrayList<>();
        p.add(9000);
        p.add(4500);
        int[] bytes = {address & 0xFF, ~address & 0xFF, command & 0xFF, ~command & 0xFF};
        for (int b : bytes) lsbBits(p, b, 8, 562, 562, 1687);
        p.add(562);
        return new Signal(38000, toArray(p));
    }

    /** Samsung32: like NEC but a 4.5 ms header and the address sent twice. 38 kHz. */
    static Signal samsung(int address, int command) {
        List<Integer> p = new ArrayList<>();
        p.add(4500);
        p.add(4500);
        int[] bytes = {address & 0xFF, address & 0xFF, command & 0xFF, ~command & 0xFF};
        for (int b : bytes) lsbBits(p, b, 8, 560, 560, 1690);
        p.add(560);
        return new Signal(38000, toArray(p));
    }

    /** Sony SIRC 12-bit: 7-bit command then 5-bit address, LSB first, pulse-width coded, sent 3 times 45 ms apart. 40 kHz. */
    static Signal sony12(int address, int command) {
        List<Integer> p = new ArrayList<>();
        for (int frame = 0; frame < 3; frame++) {
            int used = 0;
            int start = p.size();
            p.add(2400);
            p.add(600);
            int bits = (command & 0x7F) | ((address & 0x1F) << 7);
            for (int i = 0; i < 12; i++) {
                p.add(((bits >> i) & 1) == 1 ? 1200 : 600);
                p.add(600);
            }
            for (int i = start; i < p.size(); i++) used += p.get(i);
            if (frame < 2) {
                // Stretch the last space so each frame starts 45 ms after the previous one.
                int last = p.size() - 1;
                p.set(last, p.get(last) + Math.max(0, 45000 - used));
            } else {
                p.remove(p.size() - 1); // end on a mark
            }
        }
        return new Signal(40000, toArray(p));
    }

    /** LG 28-bit (ACs): 8.5 ms mark, 4.25 ms space, 28 bits MSB first, stop mark. 38 kHz. */
    static Signal lg28(long code) {
        List<Integer> p = new ArrayList<>();
        p.add(8500);
        p.add(4250);
        for (int i = 27; i >= 0; i--) {
            p.add(550);
            p.add(((code >> i) & 1) == 1 ? 1600 : 550);
        }
        p.add(550);
        return new Signal(38000, toArray(p));
    }

    private static void lsbBits(List<Integer> p, int value, int count, int mark, int zero, int one) {
        for (int i = 0; i < count; i++) {
            p.add(mark);
            p.add(((value >> i) & 1) == 1 ? one : zero);
        }
    }

    private static int[] toArray(List<Integer> list) {
        int[] a = new int[list.size()];
        for (int i = 0; i < a.length; i++) a[i] = list.get(i);
        return a;
    }
}
