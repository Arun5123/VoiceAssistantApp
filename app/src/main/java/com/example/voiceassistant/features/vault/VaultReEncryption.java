package com.example.voiceassistant.features.vault;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.features.durability.BackupCrypt;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/**
 * Re-encrypts vault data under the backup passphrase (PBKDF2 + AES-256-GCM).
 *
 * Review S2 (2026-12-02): vault data is normally excluded from backups
 * ({@code BackupConstants.EXCLUDED_DIRS} includes "vault"), so it never leaves the phone.
 * If a future flow backs up the vault, this class re-encrypts it under the owner's
 * backup passphrase so the .jvbk file carries no vault secrets protected only by
 * the device-specific Keystore key.
 */
public final class VaultReEncryption {
    private static final String TAG = "VaultReEncryption";

    private VaultReEncryption() {}

    /**
     * Encrypts vault plaintext under the backup passphrase using PBKDF2 + AES-256-GCM
     * (via {@link BackupCrypt}). Returns the encrypted bytes, or null on failure.
     *
     * @param vaultPlain   the current vault plaintext (never null)
     * @param backupPass   the owner's backup passphrase (min 8 chars)
     * @return PBKDF2+AES-GCM encrypted bytes, or null
     */
    public static byte[] encryptVaultUnderBackupPhrase(byte[] vaultPlain, char[] backupPass) {
        if (vaultPlain == null || backupPass == null || backupPass.length < BackupCrypt.MIN_PASSWORD) {
            Log.w(TAG, "Refusing to re-encrypt vault: missing plaintext or short backup passphrase");
            return null;
        }
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            OutputStream sealed = BackupCrypt.encrypting(baos, backupPass);
            if (sealed == null) return null;
            try {
                sealed.write(vaultPlain);
            } finally {
                try { sealed.close(); } catch (IOException ignored) {}
            }
            return baos.toByteArray();
        } catch (Exception e) {
            Log.e(TAG, "Vault re-encryption under backup passphrase failed", e);
            return null;
        }
    }
}
