package com.example.voiceassistant.features.vault;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;

/** Tests for vault re-encryption under backup passphrase. */
public class VaultReEncryptionTest {

    private static final char[] PASSWORD = "correct-horse-battery-staple".toCharArray();

    @Test
    public void encryptDecryptRoundTrip() {
        byte[] vaultJson = "[{\"type\":\"PAN\",\"number\":\"ABCPK1234F\"}]".getBytes(StandardCharsets.UTF_8);
        byte[] encrypted = VaultReEncryption.encryptVaultUnderBackupPhrase(vaultJson, PASSWORD);
        assertNotNull("encryption should succeed", encrypted);
        assertArrayEquals("decryption should give original", vaultJson,
                VaultReEncryption.decryptVaultUnderBackupPhrase(encrypted, PASSWORD));
    }

    @Test
    public void wrongPasswordFails() {
        byte[] vaultJson = "secret data".getBytes(StandardCharsets.UTF_8);
        byte[] encrypted = VaultReEncryption.encryptVaultUnderBackupPhrase(vaultJson, PASSWORD);
        assertNotNull(encrypted);
        assertNull("wrong password should fail",
                VaultReEncryption.decryptVaultUnderBackupPhrase(encrypted, "wrong-password".toCharArray()));
    }

    @Test
    public void rejectedShortPasswords() {
        byte[] data = "x".getBytes(StandardCharsets.UTF_8);
        assertNull(VaultReEncryption.encryptVaultUnderBackupPhrase(data, "short".toCharArray()));
        assertNull(VaultReEncryption.decryptVaultUnderBackupPhrase(data, "short".toCharArray()));
        assertNull(VaultReEncryption.encryptVaultUnderBackupPhrase(data, null));
        assertNull(VaultReEncryption.decryptVaultUnderBackupPhrase(data, null));
    }

    @Test
    public void rejectedNullData() {
        assertNull(VaultReEncryption.encryptVaultUnderBackupPhrase(null, PASSWORD));
        assertNull(VaultReEncryption.decryptVaultUnderBackupPhrase(null, PASSWORD));
    }

    @Test
    public void emptyJsonEncrypts() {
        byte[] empty = "[]".getBytes(StandardCharsets.UTF_8);
        byte[] encrypted = VaultReEncryption.encryptVaultUnderBackupPhrase(empty, PASSWORD);
        assertNotNull(encrypted);
        assertArrayEquals(empty, VaultReEncryption.decryptVaultUnderBackupPhrase(encrypted, PASSWORD));
    }
}
