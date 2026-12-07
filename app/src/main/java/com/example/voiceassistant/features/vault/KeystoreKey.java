package com.example.voiceassistant.features.vault;

import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Log;

import java.security.KeyStore;
import java.util.function.BooleanSupplier;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

/**
 * The vault's AES keys inside the Android Keystore ({@link VaultKeys} on the phone). They can't be exported or backed
 * up, so a copy of the vault file is useless anywhere but this phone.
 *
 * <p>Review S6: the current key ({@link VaultBox#NEW_ALIAS}) is made with {@code setUnlockedDeviceRequired(true)}
 * (Android 9+), so the phone's secure hardware refuses to open the vault while the phone is locked, not only
 * Jarvis's own lock check. The old key ({@link VaultBox#OLD_ALIAS}) is only opened for the one-time move and then
 * deleted; it is never created again except as the fallback while that move keeps failing. On Android 8 the flag
 * does not exist and the new key is made without it (the software lock check still applies).
 */
final class KeystoreKey implements VaultKeys {

    private static final String TAG = "VaultKey";
    private static final String STORE = "AndroidKeyStore";

    private final BooleanSupplier locked;

    KeystoreKey(BooleanSupplier locked) {
        this.locked = locked;
    }

    private static KeyStore store() {
        try {
            KeyStore ks = KeyStore.getInstance(STORE);
            ks.load(null);
            return ks;
        } catch (Exception e) {
            Log.w(TAG, "Keystore unavailable", e);
            return null;
        }
    }

    /** The existing key, or null when there is none. Throws nothing; a Keystore error also gives null. */
    private static SecretKey existing(KeyStore ks, String alias) {
        try {
            KeyStore.Entry entry = ks.getEntry(alias, null);
            return entry instanceof KeyStore.SecretKeyEntry ? ((KeyStore.SecretKeyEntry) entry).getSecretKey() : null;
        } catch (Exception e) {
            Log.w(TAG, "Couldn't read key " + alias, e);
            return null;
        }
    }

    private static SecretKey create(String alias) {
        try {
            KeyGenParameterSpec.Builder b = new KeyGenParameterSpec.Builder(alias,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setRandomizedEncryptionRequired(true);
            if (VaultBox.NEW_ALIAS.equals(alias) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                b.setUnlockedDeviceRequired(true);
            }
            KeyGenerator gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE);
            gen.init(b.build());
            return gen.generateKey();
        } catch (Exception e) {
            Log.e(TAG, "Couldn't make key " + alias, e);
            return null;
        }
    }

    private boolean lockedNow() {
        try {
            return locked.getAsBoolean();
        } catch (RuntimeException e) {
            return true;
        }
    }

    @Override
    public boolean exists(String alias) {
        KeyStore ks = store();
        try {
            return ks != null && ks.containsAlias(alias);
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public Crypt seal(String alias, byte[] plain) {
        KeyStore ks = store();
        if (ks == null) return Crypt.fail(Problem.FAILED);
        SecretKey key = existing(ks, alias);
        if (key == null) key = create(alias);
        if (key == null) return Crypt.fail(lockedNow() ? Problem.LOCKED : Problem.FAILED);
        try {
            return Crypt.ok(VaultCipher.seal(key, plain));
        } catch (Exception e) {
            Problem p = VaultKeys.classify(e, lockedNow());
            Log.w(TAG, "Seal failed (" + p + ")", e);
            // A seal never makes old data unreadable: anything but locked is a plain failure.
            return Crypt.fail(p == Problem.LOCKED ? Problem.LOCKED : Problem.FAILED);
        }
    }

    @Override
    public Crypt open(String alias, byte[] sealed) {
        KeyStore ks = store();
        if (ks == null) return Crypt.fail(Problem.FAILED);
        boolean present;
        try {
            present = ks.containsAlias(alias);
        } catch (Exception e) {
            return Crypt.fail(Problem.FAILED);
        }
        if (!present) return Crypt.fail(Problem.UNREADABLE); // the key went with a reinstall: never readable
        SecretKey key = existing(ks, alias);
        if (key == null) return Crypt.fail(lockedNow() ? Problem.LOCKED : Problem.FAILED);
        try {
            return Crypt.ok(VaultCipher.open(key, sealed));
        } catch (Exception e) {
            Problem p = VaultKeys.classify(e, lockedNow());
            Log.w(TAG, "Open failed (" + p + ")", e);
            return Crypt.fail(p);
        }
    }

    @Override
    public boolean delete(String alias) {
        KeyStore ks = store();
        if (ks == null) return false;
        try {
            if (ks.containsAlias(alias)) ks.deleteEntry(alias);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "Couldn't delete key " + alias, e);
            return false;
        }
    }
}
