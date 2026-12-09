package com.example.voiceassistant.features.vault;

import com.example.voiceassistant.features.durability.BackupCrypt;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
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
            return null;
        }
    }

    /**
     * Decrypts vault data that was encrypted under the backup passphrase using PBKDF2 + AES-256-GCM
     * (via {@link BackupCrypt}). Returns the plaintext bytes, or null if the data was not
     * encrypted with this passphrase.
     *
     * @param vaultEncrypted  the vault data encrypted under backup passphrase
     * @param backupPass      the owner's backup passphrase (min 8 chars)
     * @return the plaintext vault JSON bytes, or null on failure/wrong password
     */
    public static byte[] decryptVaultUnderBackupPhrase(byte[] vaultEncrypted, char[] backupPass) {
        if (vaultEncrypted == null || backupPass == null || backupPass.length < BackupCrypt.MIN_PASSWORD) {
            return null;
        }
        try {
            InputStream in = BackupCrypt.decrypting(new ByteArrayInputStream(vaultEncrypted), backupPass);
            if (in == null) return null;
            try (InputStream s = in) {
                return s.readAllBytes();
            }
        } catch (Exception e) {
            return null;
        }
    }
}
