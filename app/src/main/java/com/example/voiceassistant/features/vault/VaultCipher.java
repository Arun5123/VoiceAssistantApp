package com.example.voiceassistant.features.vault;

import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * AES-256-GCM sealing of the vault file: [version 1][iv length][iv][ciphertext+tag]. The key comes
 * from the Android Keystore ({@link KeystoreKey}) and never leaves the phone's secure hardware.
 */
public final class VaultCipher {
    private VaultCipher() {}

    private static final byte VERSION = 1;
    private static final int TAG_BITS = 128;
    /** Failure messages for a file that is not (or no longer) a sealed vault; {@link VaultKeys#classify} reads them. */
    static final String NOT_A_VAULT_FILE = "Not a vault file";
    static final String BAD_IV = "Bad IV";

    public static byte[] seal(SecretKey key, byte[] plain) throws GeneralSecurityException {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key); // the provider picks a fresh random IV
        byte[] iv = c.getIV();
        byte[] body = c.doFinal(plain);
        ByteBuffer out = ByteBuffer.allocate(2 + iv.length + body.length);
        out.put(VERSION).put((byte) iv.length).put(iv).put(body);
        return out.array();
    }

    public static byte[] open(SecretKey key, byte[] sealed) throws GeneralSecurityException {
        if (sealed == null || sealed.length < 2 + 12 + 16 || sealed[0] != VERSION) {
            throw new GeneralSecurityException(NOT_A_VAULT_FILE);
        }
        int ivLen = sealed[1] & 0xFF;
        if (ivLen < 12 || 2 + ivLen > sealed.length) throw new GeneralSecurityException(BAD_IV);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, sealed, 2, ivLen));
        return c.doFinal(sealed, 2 + ivLen, sealed.length - 2 - ivLen);
    }
}
