package com.example.voiceassistant.features.durability;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/** SHA-256 of a store file, used to prove a backup entry and a restored file are the same bytes (A01). */
public final class StoreChecksum {
    private StoreChecksum() {}

    public static String sha256(File file) throws IOException {
        MessageDigest md;
        try {
            md = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        byte[] buf = new byte[8192];
        try (InputStream in = new FileInputStream(file)) {
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        return hex(md.digest());
    }

    /** True when the file exists, has this many bytes and this hash. */
    public static boolean matches(File file, long size, String sha256) {
        if (!file.isFile() || file.length() != size) return false;
        try {
            return sha256(file).equalsIgnoreCase(sha256 == null ? "" : sha256.trim());
        } catch (IOException e) {
            return false;
        }
    }

    public static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(String.format(Locale.ROOT, "%02x", b));
        return sb.toString();
    }
}
