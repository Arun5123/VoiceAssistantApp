package com.example.voiceassistant.features.phonehealth;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.util.Random;

public class FingerprintTest {

    private static byte[] bytes(int n, long seed) {
        byte[] b = new byte[n];
        new Random(seed).nextBytes(b);
        return b;
    }

    private static String fp(byte[] b) {
        return Fingerprint.of(new ByteArrayInputStream(b), b.length);
    }

    @Test
    public void sameContentSameFingerprint() {
        byte[] small = bytes(5000, 1), big = bytes(400_000, 2);
        assertNotNull(fp(small));
        assertEquals(fp(small), fp(small.clone()));
        assertEquals(fp(big), fp(big.clone()));
    }

    @Test
    public void differentContentDiffers() {
        byte[] big = bytes(400_000, 2);
        byte[] tailChanged = big.clone();
        tailChanged[tailChanged.length - 1] ^= 1;
        byte[] headChanged = big.clone();
        headChanged[0] ^= 1;
        assertNotEquals(fp(big), fp(tailChanged));
        assertNotEquals(fp(big), fp(headChanged));
        byte[] mid = bytes(100_000, 3);
        byte[] midChanged = mid.clone();
        midChanged[70_000] ^= 1;
        assertNotEquals(fp(mid), fp(midChanged));
    }

    @Test
    public void shortStreamIsUnreadable() {
        assertNull(Fingerprint.of(new ByteArrayInputStream(new byte[100]), 5000));
    }
}
