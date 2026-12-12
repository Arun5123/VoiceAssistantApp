package com.example.voiceassistant.utils;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;

import com.example.voiceassistant.features.durability.BackupArchive;
import com.example.voiceassistant.features.durability.BackupCrypt;
import com.example.voiceassistant.features.durability.DataHealth;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.Collections;

/**
 * Backs up everything Jarvis keeps (settings, notes, lists, expenses, reminders, memories: all in
 * shared_prefs; voice notes and the diary under files/) into one password-encrypted file in Downloads, and restores it.
 * Review S2 (2026-12-02): the file is AES-GCM encrypted with a key from the owner's password ({@link BackupCrypt}),
 * and what stays on this phone is one list (the unified exclude lists defined in BackupConstants as EXCLUDED_DIRS and EXCLUDED_PREFS).
 * Note: The exclude lists defined in BackupConstants (EXCLUDED_DIRS and EXCLUDED_PREFS) are used consistently for both zip backup and cloud backup to prevent rule drift.
 *
 * <p>Batch 13 (A01): the zip carries a manifest of every entry's size and SHA-256, a backup is verified by reading
 * it back before it is announced, and a restore is verified and staged before a single live file is replaced. An
 * archive that does not match its manifest is refused, so a bad backup can no longer half-apply.
 *
 * <p>Libraries' own caches (ML Kit, Android) are left out. Run off the main thread.
 */
public final class BackupManager {
    private BackupManager() {}

    private static final String TAG = "Backup";
    private static final String PREFS_DIR = "shared_prefs/";
    private static final String FILES_DIR = "files/";

    /** {@link #restore} result: the file is encrypted and no password was given. */
    public static final int NEEDS_PASSWORD = -3;
    /** {@link #restore} result: wrong password, or the encrypted file was changed or damaged. */
    public static final int WRONG_PASSWORD = -2;

    /**
     * Folders under files/ that never go into the backup file. Review S2 (2026-12-02): this is the same list as
     * res/xml/backup_rules.xml had for the cloud, so the zip can no longer carry more than the rules allow.
     * vault/ is encrypted with a Keystore key that never leaves this phone, so a copy could not be opened elsewhere.
     */
    /** Folders under files/ that never go into the backup zip. Shared with {@link BackupConstants#EXCLUDED_DIRS}. */
    static final Set<String> EXCLUDED_DIRS = Collections.unmodifiableSet(new HashSet<>(BackupConstants.EXCLUDED_DIRS));
    /**
     * Preference files that stay on this phone: saved cards, call answering, the flight recorder, the misses list, and the
     * find-my-phone code, wrong-code counters and request history (review S10).
     */
    /** Preference files that stay on this phone. Shared with {@link BackupConstants#EXCLUDED_PREFS}. */
    static final Set<String> EXCLUDED_PREFS = Collections.unmodifiableSet(new HashSet<>(BackupConstants.EXCLUDED_PREFS));

    /**
     * Writes a password-encrypted backup to Downloads; returns where it went ("Download/Jarvis-backup-....jvbk"), or
     * null. The file is read back, decrypted and verified before success is reported. There is no unencrypted export.
     */
    public static String export(Context context, char[] password) {
        if (!BackupCrypt.passwordOk(password)) return null;
        String name = "Jarvis-backup-" + new SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.ROOT).format(new Date()) + ".jvbk";
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.Downloads.DISPLAY_NAME, name);
                v.put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream");
                Uri uri = context.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                if (uri == null) return null;
                boolean ok;
                try (OutputStream out = context.getContentResolver().openOutputStream(uri)) {
                    ok = out != null && writeEncrypted(context, out, password);
                }
                // A backup that cannot be read back is not a backup: verify before telling the user it worked.
                if (ok) {
                    try (InputStream check = context.getContentResolver().openInputStream(uri)) {
                        ok = verifyEncrypted(check, password);
                    }
                }
                if (!ok) {
                    Log.e(TAG, "Backup did not verify; removing it");
                    context.getContentResolver().delete(uri, null, null);
                    return null;
                }
                return Environment.DIRECTORY_DOWNLOADS + "/" + name;
            }
            File dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
            if (dir == null) return null;
            File f = new File(dir, name);
            boolean ok;
            try (OutputStream out = new FileOutputStream(f)) {
                ok = writeEncrypted(context, out, password);
            }
            if (ok) {
                try (InputStream check = new FileInputStream(f)) {
                    ok = verifyEncrypted(check, password);
                }
            }
            if (!ok) {
                Log.e(TAG, "Backup did not verify; removing it");
                //noinspection ResultOfMethodCallIgnored
                f.delete();
                return null;
            }
            return f.getAbsolutePath();
        } catch (IOException | SecurityException | IllegalArgumentException e) {
            Log.e(TAG, "Backup failed", e);
            return null;
        }
    }

    private static boolean writeEncrypted(Context context, OutputStream out, char[] password) {
        OutputStream sealed = BackupCrypt.encrypting(out, password);
        if (sealed == null) return false;
        try {
            BackupArchive.write(sources(context), sealed);
            sealed.close(); // writes the GCM tag (closing twice is harmless)
            return true;
        } catch (IOException e) {
            Log.e(TAG, "Backup write failed", e);
            return false;
        }
    }

    private static boolean verifyEncrypted(InputStream raw, char[] password) {
        InputStream plain = BackupCrypt.decrypting(raw, password);
        if (plain == null) return false;
        try {
            return BackupArchive.verify(plain).ok;
        } catch (IOException e) {
            return false;
        }
    }

    /** Every file the backup holds, with its entry name. */
    static List<BackupArchive.Source> sources(Context context) {
        List<BackupArchive.Source> out = new ArrayList<>();
        File data = context.getDataDir();
        File[] prefs = new File(data, "shared_prefs").listFiles();
        if (prefs != null) {
            for (File f : prefs) {
                if (f.isFile() && includesPrefs(f.getName())) out.add(new BackupArchive.Source(f, PREFS_DIR + f.getName()));
            }
        }
        collect(context.getFilesDir(), FILES_DIR, out, true);
        return out;
    }

    private static void collect(File dir, String prefix, List<BackupArchive.Source> out, boolean top) {
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File f : children) {
            if (top && !includesTopFile(f.getName())) continue;
            if (f.isDirectory()) collect(f, prefix + f.getName() + "/", out, false);
            else out.add(new BackupArchive.Source(f, prefix + f.getName()));
        }
    }

    /**
     * True when a restored archive entry may be written: never into a folder or prefs file that stays on this phone (an old
     * backup made before review S2 may still hold the vault, companion or ledger folders; today's copy wins).
     */
    public static boolean restores(String entry) {
        if (entry == null) return false;
        if (entry.startsWith(FILES_DIR)) {
            String rest = entry.substring(FILES_DIR.length());
            int slash = rest.indexOf('/');
            return includesTopFile(slash < 0 ? rest : rest.substring(0, slash));
        }
        if (entry.startsWith("shared_prefs/")) return !EXCLUDED_PREFS.contains(entry.substring("shared_prefs/".length()));
        return true;
    }

    /** True when a top-level entry under files/ goes into the backup. */
    static boolean includesTopFile(String name) {
        return name != null && !EXCLUDED_DIRS.contains(name);
    }

    /** True when a preference file goes into the backup: Jarvis's own, and not one that stays on this phone. */
    static boolean includesPrefs(String name) {
        return isOwnPrefs(name) && !EXCLUDED_PREFS.contains(name);
    }

    /** Jarvis's own preference files, not the libraries'. One rule, shared with {@link DataHealth}. */
    static boolean isOwnPrefs(String name) {
        return DataHealth.isOwnPrefs(name);
    }

    /** True when the chosen file is a password-encrypted backup (restore then asks for the password). */
    public static boolean isEncrypted(Context context, Uri backup) {
        try (InputStream in = context.getContentResolver().openInputStream(backup)) {
            return BackupCrypt.isEncrypted(in);
        } catch (IOException | SecurityException | IllegalArgumentException e) {
            return false;
        }
    }

    /**
     * Replaces Jarvis's data with the backup's, after proving the archive. The app must restart afterwards
     * (preferences are cached in memory). Accepts the encrypted .jvbk file (with its password) and, for older
     * backups, a plain zip. Returns the number of files restored, {@link #NEEDS_PASSWORD}, {@link #WRONG_PASSWORD},
     * or -1 if it isn't a Jarvis backup, if the archive does not match its manifest, or if anything could not be written.
     */
    public static int restore(Context context, Uri backup, char[] password) {
        boolean encrypted = isEncrypted(context, backup);
        if (encrypted && (password == null || password.length == 0)) return NEEDS_PASSWORD;
        int problem = encrypted ? WRONG_PASSWORD : -1;
        try (InputStream raw = context.getContentResolver().openInputStream(backup)) {
            InputStream check = encrypted ? BackupCrypt.decrypting(raw, password) : raw;
            if (check == null) return problem;
            BackupArchive.Result verified = BackupArchive.verify(check);
            if (!verified.ok) {
                Log.e(TAG, "Restore refused: " + verified.firstProblem());
                return problem;
            }
        } catch (IOException | SecurityException | IllegalArgumentException e) {
            Log.e(TAG, "Restore check failed", e);
            return problem;
        }
        try (InputStream raw = context.getContentResolver().openInputStream(backup)) {
            InputStream in = encrypted ? BackupCrypt.decrypting(raw, password) : raw;
            if (in == null) return problem;
            BackupArchive.Result restored = BackupArchive.restore(context.getDataDir(), in);
            if (!restored.ok) {
                Log.e(TAG, "Restore failed: " + restored.firstProblem());
                return -1;
            }
            return restored.files > 0 ? restored.files : -1;
        } catch (IOException | SecurityException | IllegalArgumentException e) {
            Log.e(TAG, "Restore failed", e);
            return problem;
        }
    }

    /** Only Jarvis's own folders, and no "../" tricks that would write outside them. */
    static boolean isSafeEntry(String name) {
        return BackupArchive.isSafeEntry(name);
    }
}
