package com.example.voiceassistant.features.companion.store;

import com.example.voiceassistant.features.vault.VaultCipher;

import javax.crypto.SecretKey;

/** The vault's AES-GCM sealing ({@link VaultCipher}) with a key of our own. */
public final class AesSealer implements Sealer {
    /** Gives the key when needed (the Keystore on the phone, a generated key in tests); null when it is not available. */
    public interface KeySource {
        SecretKey key();
    }

    private final KeySource keys;

    public AesSealer(KeySource keys) {
        this.keys = keys;
    }

    @Override
    public byte[] seal(byte[] plain) {
        try {
            SecretKey k = keys.key();
            return k == null ? null : VaultCipher.seal(k, plain);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public byte[] open(byte[] sealed) {
        try {
            SecretKey k = keys.key();
            return k == null ? null : VaultCipher.open(k, sealed);
        } catch (Exception e) {
            return null;
        }
    }
}
