package com.example.voiceassistant.features.karaoke;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/** The one AI model the app may download: where from, how big, and its SHA-256. Pure Java (file hashing included). */
public final class ModelManifest {
    public final String fileName;
    public final String url;
    public final String sha256;
    public final long sizeBytes;

    public ModelManifest(String fileName, String url, String sha256, long sizeBytes) {
        this.fileName = fileName;
        this.url = url;
        this.sha256 = sha256 == null ? "" : sha256.toLowerCase(Locale.ROOT);
        this.sizeBytes = sizeBytes;
    }

    /**
     * Spleeter 2-stems from the k2-fsa sherpa-onnx model repo. URL, size and hash are placeholders until the lead downloads the file
     * once and fills in the real SHA-256 (see NEEDS-karaoke.md); with an empty hash the download is refused.
     */
    public static ModelManifest current() {
        return new ModelManifest("spleeter-2stems.onnx",
                "https://huggingface.co/k2-fsa/sherpa-onnx-models/resolve/main/source-separation-models/spleeter-2stems.onnx",
                "", 0L);
    }

    /** True only when the manifest is complete enough to download and verify (https, a 64-char hash). */
    public boolean configured() {
        return url.startsWith("https://") && sha256.matches("[0-9a-f]{64}");
    }

    public boolean matches(File f) {
        if (!configured() || f == null || !f.isFile()) return false;
        return sha256.equals(sha256Of(f));
    }

    /** Spoken size, e.g. "about 40 megabytes", or "its size is not known yet". */
    public String sizeWords() {
        if (sizeBytes <= 0) return "";
        return "about " + Math.max(1, Math.round(sizeBytes / 1_000_000.0)) + " megabytes";
    }

    /** SHA-256 of a file as lower-case hex, or "" when it cannot be read. */
    public static String sha256Of(File f) {
        try (InputStream in = new FileInputStream(f)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            return KaraokeCache.hex(md.digest());
        } catch (IOException | NoSuchAlgorithmException e) {
            return "";
        }
    }
}
