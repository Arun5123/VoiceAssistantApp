package com.example.voiceassistant.features.voiceid;

import com.example.voiceassistant.utils.OutboundGuard;
import android.content.Context;
import android.os.SystemClock;
import android.util.Log;

import com.example.voiceassistant.features.MainThread;
import com.k2fsa.sherpa.onnx.OnlineStream;
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractor;
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractorConfig;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.security.MessageDigest;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Voice prints on the phone: WeSpeaker's ResNet34 speaker model (trained on VoxCeleb, Apache-2.0,
 * 27 MB) run with sherpa-onnx. (CAM++ was tried first: on this phone it scored the same voice
 * anywhere from 0.3 to 0.95, so it couldn't tell people apart reliably; ResNet34 kept the same voice
 * at 0.9+.) The model isn't in the APK: it's downloaded once, on Wi-Fi, into
 * files/voiceid/. Nothing that is heard leaves the phone.
 */
public final class SpeakerModel {
    private SpeakerModel() {}

    private static final String TAG = "VoiceLock";
    static final String URL = "https://github.com/k2-fsa/sherpa-onnx/releases/download/speaker-recongition-models/"
            + "wespeaker_en_voxceleb_resnet34.onnx";
    static final long BYTES = 26_534_365L;
    static final String SHA256 = "5ef208a9da1453335308a6b6f4e6dfbd7e183a38b604de0a57664f45d257fe94";
    /** The model used before (CAM++): deleted once the current one is in place. */
    private static final String OLD_MODEL = "campplus.onnx";
    static final int SAMPLE_RATE = 16_000;
    /** The model takes about 50 MB of memory: let it go when voice lock hasn't been used for a while. */
    private static final long IDLE_RELEASE_MS = 15 * 60_000L;

    /** Voice-print work runs here, one clip at a time, off the main thread. */
    static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> new Thread(r, "voice-id"));

    private static SpeakerEmbeddingExtractor extractor;
    /** The native library or the model failed to load: voice lock behaves as off until the app restarts. */
    private static volatile boolean broken;
    private static final java.util.concurrent.atomic.AtomicBoolean DOWNLOADING = new java.util.concurrent.atomic.AtomicBoolean();
    /** Wi-Fi is checked again every this many bytes: on mobile data the download pauses (it resumes later). */
    private static final long WIFI_CHECK_BYTES = 1L << 20;
    private static final Runnable RELEASE = () -> WORKER.execute(SpeakerModel::release);

    static {
        // onTrimMemory (RUNNING_LOW and worse) frees the model on its own thread; the next check loads it again. Loading is never
        // refused for memory: a voice check that can't run lets the speech through, so refusing would weaken voice lock.
        com.example.voiceassistant.features.perf.MemoryGuard.register(level -> {
            try {
                WORKER.execute(SpeakerModel::release);
            } catch (RuntimeException ignored) {
                // worker gone: nothing loaded to free
            }
        });
    }

    public interface Progress {
        /** Percent 0-100, or -1 with a reason when it failed. Called on a background thread. */
        void onProgress(int percent, String error);
    }

    public static File dir(Context context) {
        return new File(context.getFilesDir(), "voiceid");
    }

    public static File file(Context context) {
        return new File(dir(context), "resnet34.onnx");
    }

    /** The model is on the phone (and hasn't failed to load). */
    public static boolean isReady(Context context) {
        File f = file(context);
        return !broken && f.isFile() && f.length() == BYTES;
    }

    public static boolean isBroken() {
        return broken;
    }

    public static boolean isDownloading() {
        return DOWNLOADING.get();
    }

    /**
     * The voice print of 16 kHz mono speech (ResNet34: 256 values), or null when the model can't run or
     * the clip is too short. Blocking (tens of milliseconds, plus about a second to load the model the
     * first time): never on the main thread.
     */
    static synchronized float[] embed(Context context, short[] pcm) {
        if (pcm == null || pcm.length == 0) return null;
        SpeakerEmbeddingExtractor ex = load(context);
        if (ex == null) return null;
        MainThread.get().removeCallbacks(RELEASE);
        OnlineStream stream = null;
        try {
            float[] samples = new float[pcm.length];
            for (int i = 0; i < pcm.length; i++) samples[i] = pcm[i] / 32768f;
            stream = ex.createStream();
            stream.acceptWaveform(samples, SAMPLE_RATE);
            stream.inputFinished();
            if (!ex.isReady(stream)) return null;
            return ex.compute(stream);
        } catch (RuntimeException e) {
            Log.e(TAG, "Voice print failed", e);
            return null;
        } finally {
            if (stream != null) stream.release();
            MainThread.get().postDelayed(RELEASE, IDLE_RELEASE_MS);
        }
    }

    /** Loads the model ahead of the first check, so "Hey Jarvis" isn't slowed down by it. */
    static void preload(Context context) {
        Context app = context.getApplicationContext();
        WORKER.execute(() -> {
            synchronized (SpeakerModel.class) {
                if (load(app) != null) {
                    MainThread.get().removeCallbacks(RELEASE);
                    MainThread.get().postDelayed(RELEASE, IDLE_RELEASE_MS);
                }
            }
        });
    }

    private static SpeakerEmbeddingExtractor load(Context context) {
        if (extractor != null) return extractor;
        if (!isReady(context)) return null;
        long start = SystemClock.elapsedRealtime();
        try {
            extractor = new SpeakerEmbeddingExtractor(null,
                    new SpeakerEmbeddingExtractorConfig(file(context).getAbsolutePath(), 2, false, "cpu"));
            Log.i(TAG, "Voice model loaded in " + (SystemClock.elapsedRealtime() - start) + " ms ("
                    + extractor.dim() + " values per voice print)");
        } catch (Throwable e) { // UnsatisfiedLinkError, a damaged model file, ...
            Log.e(TAG, "The voice model couldn't load: voice lock behaves as off", e);
            broken = true;
            extractor = null;
        }
        return extractor;
    }

    /** Frees the model's memory (it loads again on the next check). */
    static synchronized void release() {
        if (extractor == null) return;
        try {
            extractor.release();
        } catch (Throwable ignored) {
            // already gone
        }
        extractor = null;
        Log.i(TAG, "Voice model released (idle)");
    }

    // ------------------------------------------------------------------ download

    /**
     * Downloads the model (resuming a partial download) and checks its SHA-256 before use. Blocking:
     * background thread only. The caller checks for Wi-Fi first.
     */
    static void download(Context context, Progress progress) {
        if (!DOWNLOADING.compareAndSet(false, true)) return; // already running
        File target = file(context);
        File part = new File(target.getPath() + ".part");
        try {
            File dir = target.getParentFile();
            if (dir != null && !dir.isDirectory() && !dir.mkdirs()) throw new IllegalStateException("no space");
            HttpURLConnection con = OutboundGuard.open(URL);
            con.setInstanceFollowRedirects(true);
            con.setConnectTimeout(20_000);
            con.setReadTimeout(60_000);
            long have = part.isFile() ? part.length() : 0;
            if (have >= BYTES) {
                have = 0;
                if (!part.delete()) throw new IllegalStateException("can't restart the download");
            }
            if (have > 0) con.setRequestProperty("Range", "bytes=" + have + "-");
            int code = con.getResponseCode();
            if (code != 200 && code != 206) throw new IllegalStateException("HTTP " + code);
            if (code == 200) have = 0; // the server ignored the range: start over
            try (InputStream in = con.getInputStream(); OutputStream out = new FileOutputStream(part, have > 0)) {
                byte[] buf = new byte[64 * 1024];
                long done = have;
                int lastPercent = -1;
                long nextWifiCheck = done + WIFI_CHECK_BYTES;
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    done += n;
                    if (done >= nextWifiCheck) {
                        nextWifiCheck = done + WIFI_CHECK_BYTES;
                        if (!com.example.voiceassistant.features.ai.LocalAi.onWifi(context)) {
                            throw new IllegalStateException("Wi-Fi was lost; it continues next time on Wi-Fi");
                        }
                    }
                    int percent = (int) (done * 100 / BYTES);
                    if (percent != lastPercent) {
                        lastPercent = percent;
                        progress.onProgress(Math.min(99, percent), null);
                    }
                }
            } finally {
                con.disconnect();
            }
            if (part.length() != BYTES) throw new IllegalStateException("incomplete download");
            if (!SHA256.equals(sha256(part))) {
                if (!part.delete()) Log.w(TAG, "Couldn't delete the damaged download");
                throw new IllegalStateException("the download was damaged");
            }
            if (!part.renameTo(target)) throw new IllegalStateException("couldn't save the model");
            File old = new File(dir, OLD_MODEL);
            if (old.isFile() && !old.delete()) Log.w(TAG, "Couldn't delete the old voice model");
            broken = false;
            progress.onProgress(100, null);
        } catch (Exception e) {
            Log.e(TAG, "Voice model download failed", e);
            progress.onProgress(-1, e.getMessage());
        } finally {
            DOWNLOADING.set(false);
        }
    }

    static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
