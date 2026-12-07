package com.example.voiceassistant.features.karaoke;

import android.util.Log;

import com.example.voiceassistant.utils.OutboundGuard;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;

/**
 * Fetches the AI model once, only after the owner's yes. https only through OutboundGuard, SHA-256 checked, three tries, written to
 * app files (not cache). Nothing is sent but the plain GET for the model file. Worker thread only.
 */
public final class ModelDownloader {
    private static final String TAG = "ModelDownloader";

    private ModelDownloader() {
    }

    /** Empty string on success, else a short reason in English. */
    public static String download(ModelManifest m, File dir) {
        if (!m.configured()) return "the model address is not set up yet";
        dir.mkdirs();
        File part = new File(dir, m.fileName + ".part");
        File done = new File(dir, m.fileName);
        String why = "download failed";
        for (int attempt = 1; attempt <= 3; attempt++) {
            part.delete();
            HttpURLConnection con = null;
            try {
                con = OutboundGuard.open(m.url);
                con.setConnectTimeout(20_000);
                con.setReadTimeout(30_000);
                con.setInstanceFollowRedirects(true);
                if (con.getResponseCode() != 200) {
                    why = "the server said " + con.getResponseCode();
                    continue;
                }
                try (InputStream in = con.getInputStream(); OutputStream out = new FileOutputStream(part)) {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                }
                if (!m.sha256.equals(ModelManifest.sha256Of(part))) {
                    why = "the file did not match its checksum";
                    part.delete();
                    continue;
                }
                done.delete();
                if (part.renameTo(done)) return "";
                why = "could not save the file";
            } catch (IOException | RuntimeException e) {
                Log.w(TAG, "attempt " + attempt + ": " + e.getMessage());
                why = "no connection";
            } finally {
                if (con != null) con.disconnect();
            }
        }
        part.delete();
        return why;
    }
}
