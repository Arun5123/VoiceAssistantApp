package com.example.voiceassistant.features.voiceid;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class PcmRingTest {
    @Test
    public void keepsTheNewestInOrder() {
        PcmRing ring = new PcmRing(5);
        ring.write(new short[]{1, 2, 3}, 0, 3);
        assertArrayEquals(new short[]{1, 2, 3}, ring.all());
        ring.write(new short[]{9, 4, 5, 6, 7}, 1, 4); // wraps around
        assertArrayEquals(new short[]{3, 4, 5, 6, 7}, ring.all());
        assertArrayEquals(new short[]{6, 7}, ring.latest(2));
        assertEquals(7, ring.total());
    }

    @Test
    public void asksForMoreThanItHas() {
        PcmRing ring = new PcmRing(10);
        ring.write(new short[]{1, 2}, 0, 2);
        assertArrayEquals(new short[]{1, 2}, ring.latest(8));
        ring.clear();
        assertEquals(0, ring.all().length);
        assertEquals(0, ring.total());
    }

    @Test
    public void longWritesKeepOnlyTheEnd() {
        PcmRing ring = new PcmRing(3);
        short[] data = new short[1000];
        for (int i = 0; i < data.length; i++) data[i] = (short) i;
        ring.write(data, 0, data.length);
        assertArrayEquals(new short[]{997, 998, 999}, ring.all());
    }
}
