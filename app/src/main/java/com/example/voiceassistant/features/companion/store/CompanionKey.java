package com.example.voiceassistant.features.companion.store;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.security.KeyStore;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

/** The saved messages' AES key, made once inside the Android Keystore (the vault's own key class is package-private). */
public final class CompanionKey implements AesSealer.KeySource {
    private static final String STORE = "AndroidKeyStore";
    private static final String ALIAS = "jarvis_companion_v1";

    @Override
    public synchronized SecretKey key() {
        try {
            KeyStore ks = KeyStore.getInstance(STORE);
            ks.load(null);
            KeyStore.Entry entry = ks.getEntry(ALIAS, null);
            if (entry instanceof KeyStore.SecretKeyEntry) return ((KeyStore.SecretKeyEntry) entry).getSecretKey();
            KeyGenerator gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE);
            gen.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setRandomizedEncryptionRequired(true)
                    .build());
            return gen.generateKey();
        } catch (Exception e) {
            return null;
        }
    }
}
