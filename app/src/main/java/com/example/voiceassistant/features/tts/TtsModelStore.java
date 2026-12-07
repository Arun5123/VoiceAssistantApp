package com.example.voiceassistant.features.tts;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.util.Log;

import com.example.voiceassistant.utils.OutboundGuard;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Storage and Wi-Fi downloader for offline Sherpa-ONNX TTS voice packs. Uses {@link OutboundGuard}
 * for every network request and one single-threaded executor (no raw threads).
 */
public final class TtsModelStore {
    private TtsModelStore() {}

    private static final String TAG = "TtsModelStore";
    private static final String PREFS = "jarvis_neural_tts";
    private static final String K_ENABLED = "enabled";
    private static final ExecutorService DOWNLOAD_EXEC = Executors.newSingleThreadExecutor();
    private static volatile String activeDownloadId;
    private static volatile String lastError = "";

    public interface Progress {
        void onProgress(int percent, String error);
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean isEnabled(Context ctx) {
        try {
            return prefs(ctx).getBoolean(K_ENABLED, true);
        } catch (RuntimeException e) {
            return true;
        }
    }

    public static void setEnabled(Context ctx, boolean on) {
        try {
            prefs(ctx).edit().putBoolean(K_ENABLED, on).apply();
            if (!on) NeuralTtsEngine.release();
        } catch (RuntimeException e) {
            Log.w(TAG, "setEnabled failed: " + e.getMessage());
        }
    }

    public static String selectedVoiceId(Context ctx, String lang) {
        try {
            return prefs(ctx).getString("voice_" + TtsVoiceCatalog.normalizeLang(lang), "");
        } catch (RuntimeException e) {
            return "";
        }
    }

    public static void setSelectedVoiceId(Context ctx, String lang, String voiceId) {
        try {
            prefs(ctx).edit().putString("voice_" + TtsVoiceCatalog.normalizeLang(lang),
                    voiceId == null ? "" : voiceId).apply();
        } catch (RuntimeException e) {
            Log.w(TAG, "setSelectedVoiceId failed: " + e.getMessage());
        }
    }

    public static File rootDir(Context ctx) {
        return new File(ctx.getApplicationContext().getFilesDir(), "tts");
    }

    public static File voiceDir(Context ctx, TtsVoice v) {
        return new File(rootDir(ctx), v.id);
    }

    public static File modelFile(Context ctx, TtsVoice v) {
        return new File(voiceDir(ctx, v), "model.onnx");
    }

    public static File tokensFile(Context ctx, TtsVoice v) {
        return new File(voiceDir(ctx, v), "tokens.txt");
    }

    public static File espeakDir(Context ctx) {
        return new File(rootDir(ctx), "espeak-ng-data");
    }

    public static boolean isEspeakReady(Context ctx) {
        File dir = espeakDir(ctx);
        return new File(dir, "phontab").isFile() && new File(dir, "phonindex").isFile();
    }

    public static boolean isVoiceReady(Context ctx, TtsVoice v) {
        if (v == null) return false;
        File m = modelFile(ctx, v);
        File t = tokensFile(ctx, v);
        if (!m.isFile() || m.length() != v.modelBytes || !t.isFile() || t.length() <= 0) return false;
        return !v.needsEspeak || isEspeakReady(ctx);
    }

    /** The active downloaded voice for {@code langOrTag}, or null if none is installed. */
    public static TtsVoice activeVoiceFor(Context ctx, String langOrTag) {
        String lang = TtsVoiceCatalog.normalizeLang(langOrTag);
        String chosen = selectedVoiceId(ctx, lang);
        if (!chosen.isEmpty()) {
            TtsVoice v = TtsVoiceCatalog.byId(chosen);
            if (v != null && v.lang.equals(lang) && isVoiceReady(ctx, v)) return v;
        }
        for (TtsVoice v : TtsVoiceCatalog.forLanguage(lang)) {
            if (isVoiceReady(ctx, v)) return v;
        }
        return null;
    }

    public static List<TtsVoice> installedVoices(Context ctx) {
        List<TtsVoice> out = new ArrayList<>();
        for (TtsVoice v : TtsVoiceCatalog.ALL) {
            if (isVoiceReady(ctx, v)) out.add(v);
        }
        return out;
    }

    public static boolean isDownloading() {
        return activeDownloadId != null;
    }

    public static String downloadingId() {
        return activeDownloadId;
    }

    public static String lastError() {
        return lastError;
    }

    public static boolean onWifi(Context ctx) {
        try {
            ConnectivityManager cm = ctx.getSystemService(ConnectivityManager.class);
            NetworkCapabilities caps = cm == null ? null : cm.getNetworkCapabilities(cm.getActiveNetwork());
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static void deleteVoice(Context ctx, TtsVoice v) {
        if (v == null) return;
        NeuralTtsEngine.release();
        deleteRecursively(voiceDir(ctx, v));
        if (v.id.equals(selectedVoiceId(ctx, v.lang))) {
            setSelectedVoiceId(ctx, v.lang, "");
        }
    }

    public static void startDownload(Context ctx, TtsVoice v, Progress progress) {
        if (v == null || activeDownloadId != null) return;
        Context app = ctx.getApplicationContext();
        lastError = "";
        activeDownloadId = v.id;
        DOWNLOAD_EXEC.execute(() -> downloadBlocking(app, v, progress));
    }

    private static void downloadBlocking(Context app, TtsVoice v, Progress progress) {
        try {
            if (v.needsEspeak && !isEspeakReady(app)) {
                File zip = new File(rootDir(app), "espeak-ng-data.zip");
                downloadFile(TtsVoiceCatalog.ESPEAK_ZIP_URL, zip, TtsVoiceCatalog.ESPEAK_ZIP_BYTES,
                        pct -> report(progress, Math.min(12, pct * 12 / 100), null));
                extractEspeakZip(zip, rootDir(app));
                //noinspection ResultOfMethodCallIgnored
                zip.delete();
                if (!isEspeakReady(app)) throw new IOException("espeak-ng-data incomplete");
            }
            int base = v.needsEspeak ? 12 : 0;
            int span = 98 - base;
            downloadFile(v.tokensUrl, tokensFile(app, v), v.tokensBytes, null);
            downloadFile(v.modelUrl, modelFile(app, v), v.modelBytes,
                    pct -> report(progress, Math.min(99, base + (pct * span / 100)), null));

            if (!isVoiceReady(app, v)) throw new IOException("voice verification failed");
            if (selectedVoiceId(app, v.lang).isEmpty()) {
                setSelectedVoiceId(app, v.lang, v.id);
            }
            lastError = "";
            report(progress, 100, null);
        } catch (Exception e) {
            Log.e(TAG, "Download failed for " + v.id, e);
            lastError = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            report(progress, -1, lastError);
        } finally {
            activeDownloadId = null;
        }
    }

    private interface ByteProgress {
        void onPercent(int percent);
    }

    private static void report(Progress p, int pct, String err) {
        if (p != null) p.onProgress(pct, err);
    }

    private static void downloadFile(String url, File target, long expectedBytes, ByteProgress bp) throws IOException {
        if (target.isFile() && expectedBytes > 0 && target.length() == expectedBytes) {
            if (bp != null) bp.onPercent(100);
            return;
        }
        File dir = target.getParentFile();
        if (dir != null && !dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot create folder");
        File part = new File(target.getPath() + ".part");
        long have = part.isFile() ? part.length() : 0L;
        if (expectedBytes > 0 && have > expectedBytes) {
            //noinspection ResultOfMethodCallIgnored
            part.delete();
            have = 0L;
        }
        HttpURLConnection con = OutboundGuard.open(url);
        con.setInstanceFollowRedirects(true);
        con.setConnectTimeout(20_000);
        con.setReadTimeout(60_000);
        if (have > 0) con.setRequestProperty("Range", "bytes=" + have + "-");
        int code = con.getResponseCode();
        if (code != 200 && code != 206) throw new IOException("HTTP " + code);
        if (code == 200) have = 0L;
        try (InputStream in = con.getInputStream(); OutputStream out = new FileOutputStream(part, have > 0)) {
            byte[] buf = new byte[64 * 1024];
            long done = have;
            int lastPct = -1;
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                done += n;
                if (bp != null && expectedBytes > 0) {
                    int pct = (int) Math.min(99L, (done * 100L) / expectedBytes);
                    if (pct != lastPct) {
                        lastPct = pct;
                        bp.onPercent(pct);
                    }
                }
            }
        }
        if (expectedBytes > 0 && part.length() != expectedBytes) throw new IOException("incomplete download");
        if (target.exists()) //noinspection ResultOfMethodCallIgnored
            target.delete();
        if (!part.renameTo(target)) throw new IOException("rename failed");
        if (bp != null) bp.onPercent(100);
    }

    private static void extractEspeakZip(File zipFile, File destRoot) throws IOException {
        String rootCanonical = destRoot.getCanonicalPath();
        byte[] buf = new byte[16 * 1024];
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(zipFile))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String name = entry.getName();
                File outFile = new File(destRoot, name);
                if (!outFile.getCanonicalPath().startsWith(rootCanonical + File.separator)) {
                    throw new IOException("bad zip path");
                }
                if (entry.isDirectory()) {
                    //noinspection ResultOfMethodCallIgnored
                    outFile.mkdirs();
                } else {
                    File parent = outFile.getParentFile();
                    if (parent != null) //noinspection ResultOfMethodCallIgnored
                        parent.mkdirs();
                    try (FileOutputStream fos = new FileOutputStream(outFile)) {
                        int n;
                        while ((n = zis.read(buf)) > 0) fos.write(buf, 0, n);
                    }
                }
                zis.closeEntry();
            }
        }
    }

    private static void deleteRecursively(File f) {
        if (f == null || !f.exists()) return;
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) deleteRecursively(c);
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
