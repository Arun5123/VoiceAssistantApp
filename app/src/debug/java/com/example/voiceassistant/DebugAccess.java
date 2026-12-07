package com.example.voiceassistant;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.SecureRandom;

/**
 * Debug builds only. The debug broadcast receiver is exported so that "adb shell am broadcast" can reach it, but a
 * signature-level permission cannot be held by the adb shell, so access is a per-install secret instead: a random
 * token in the app's no-backup private folder (another app cannot read it, a debug build lets "run-as" read it).
 * Every debug command must carry it as "--es token ...". The first refused call creates the token.
 * scripts/jv.sh reads it with: adb shell run-as com.example.voiceassistant cat no_backup/jarvis-debug-token
 */
final class DebugAccess {
    private DebugAccess() {}

    static final String TAG = "JarvisDebug";
    static final String FILE = "jarvis-debug-token";

    static synchronized String token(Context c) {
        File f = new File(c.getNoBackupFilesDir(), FILE);
        try {
            if (f.isFile()) return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).trim();
            byte[] raw = new byte[16];
            new SecureRandom().nextBytes(raw);
            StringBuilder sb = new StringBuilder();
            for (byte b : raw) sb.append(String.format("%02x", b));
            Files.write(f.toPath(), sb.toString().getBytes(StandardCharsets.UTF_8));
            return sb.toString();
        } catch (IOException e) {
            Log.w(TAG, "Could not keep the debug token: " + e.getMessage());
            return null;
        }
    }

    /** True only for a call that carries this install's token (constant-time compare). */
    static boolean allowed(Context c, String given) {
        String want = token(c);
        if (want == null || given == null || given.length() != want.length()) return false;
        int diff = 0;
        for (int i = 0; i < want.length(); i++) diff |= want.charAt(i) ^ given.charAt(i);
        return diff == 0;
    }
}
