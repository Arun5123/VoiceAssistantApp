package com.example.voiceassistant.features.vault;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

/** The sealing format, with a software AES key standing in for the Keystore one. */
public class VaultCipherTest {

    private static SecretKey key() throws Exception {
        KeyGenerator g = KeyGenerator.getInstance("AES");
        g.init(256);
        return g.generateKey();
    }

    @Test
    public void roundTrip() throws Exception {
        SecretKey k = key();
        byte[] plain = "[{\"type\":\"PAN\",\"number\":\"ABCPK1234F\"}]".getBytes(StandardCharsets.UTF_8);
        byte[] sealed = VaultCipher.seal(k, plain);
        assertEquals(1, sealed[0]);
        assertFalse(new String(sealed, StandardCharsets.ISO_8859_1).contains("ABCPK1234F"));
        assertArrayEquals(plain, VaultCipher.open(k, sealed));
    }

    @Test
    public void freshIvEachTime() throws Exception {
        SecretKey k = key();
        byte[] plain = "same".getBytes(StandardCharsets.UTF_8);
        assertNotEquals(Arrays.toString(VaultCipher.seal(k, plain)), Arrays.toString(VaultCipher.seal(k, plain)));
    }

    @Test
    public void tamperingAndWrongKeyAreRejected() throws Exception {
        SecretKey k = key();
        byte[] sealed = VaultCipher.seal(k, "secret".getBytes(StandardCharsets.UTF_8));
        sealed[sealed.length - 1] ^= 1;
        try {
            VaultCipher.open(k, sealed);
            fail("tampered file opened");
        } catch (GeneralSecurityException expected) {
            assertTrue(true);
        }
        byte[] good = VaultCipher.seal(k, "secret".getBytes(StandardCharsets.UTF_8));
        try {
            VaultCipher.open(key(), good);
            fail("opened with another key");
        } catch (GeneralSecurityException expected) {
            assertTrue(true);
        }
        try {
            VaultCipher.open(k, new byte[] {9, 1, 2});
            fail("garbage opened");
        } catch (GeneralSecurityException expected) {
            assertTrue(true);
        }
    }
}
