package com.example.voiceassistant.features.ai;

import com.example.voiceassistant.utils.OutboundGuard;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.google.mediapipe.tasks.genai.llminference.LlmInference;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;

/**
 * Experimental on-device AI: a small language model (Qwen2.5 0.5B Instruct, Apache 2.0, about
 * 550 MB) run with MediaPipe on the phone. Free and private; nothing leaves the phone. It's slow
 * on a 3.5 GB phone, so it's only used where a few seconds are worth it (rephrasing, "ask the AI").
 * Downloaded once from Settings, on Wi-Fi only. Call {@link #generate} off the main thread.
 */
public final class LocalAi {
    private LocalAi() {}

    private static final String TAG = "LocalAi";
    static final String URL = "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/"
            + "Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task";
    private static final long EXPECTED_BYTES = 546_660_344L;
    private static final long IDLE_CLOSE_MS = 2 * 60_000L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static LlmInference llm;
    private static volatile boolean downloading;
    private static final Runnable CLOSE = LocalAi::close;

    static {
        // onTrimMemory (RUNNING_LOW and worse) frees the model; it reloads on the next use.
        com.example.voiceassistant.features.perf.MemoryGuard.register(level -> release());
    }

    /** Frees the model now (idle timer, onTrimMemory, switching model chat off). Safe to call any time. */
    public static void release() {
        MAIN.removeCallbacks(CLOSE);
        close();
    }

    public static synchronized boolean isLoaded() {
        return llm != null;
    }

    /**
     * The model's reply to a CHAT sentence, or null: only when model chat is switched on, the sentence is plain chat (not a
     * command, health, money or family) and the reply passes the invented-digits/names filter. Background thread only.
     */
    public static String chat(Context context, String system, String said, String... knownNames) {
        if (!AiPolicy.mayConsult(context, said)) return null;
        return AiPolicy.filterReply(generate(context, system, said), said, knownNames);
    }

    public interface Progress {
        /** Percent 0-100, or -1 when it failed (with a reason). Called on a background thread. */
        void onProgress(int percent, String error);
    }

    public static File modelFile(Context context) {
        return new File(new File(context.getFilesDir(), "llm"), "qwen2.5-0.5b-q8.task");
    }

    public static boolean isReady(Context context) {
        File f = modelFile(context);
        return f.isFile() && f.length() == EXPECTED_BYTES;
    }

    public static boolean isDownloading() {
        return downloading;
    }

    public static boolean onWifi(Context context) {
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        NetworkCapabilities caps = cm == null ? null : cm.getNetworkCapabilities(cm.getActiveNetwork());
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
    }

    /** Downloads the model (resuming a partial download). Blocking: run on a background thread. */
    public static void download(Context context, Progress progress) {
        if (downloading) return;
        downloading = true;
        File target = modelFile(context);
        File part = new File(target.getPath() + ".part");
        try {
            File dir = target.getParentFile();
            if (dir != null && !dir.isDirectory() && !dir.mkdirs()) throw new IllegalStateException("no space");
            HttpURLConnection con = OutboundGuard.open(URL);
            con.setInstanceFollowRedirects(true);
            con.setConnectTimeout(20_000);
            con.setReadTimeout(60_000);
            long have = part.isFile() ? part.length() : 0;
            if (have > 0) con.setRequestProperty("Range", "bytes=" + have + "-");
            int code = con.getResponseCode();
            if (code != 200 && code != 206) throw new IllegalStateException("HTTP " + code);
            if (code == 200) have = 0; // the server ignored the range: start over
            try (InputStream in = con.getInputStream(); OutputStream out = new FileOutputStream(part, have > 0)) {
                byte[] buf = new byte[64 * 1024];
                long done = have;
                int lastPercent = -1;
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    done += n;
                    int percent = (int) (done * 100 / EXPECTED_BYTES);
                    if (percent != lastPercent) {
                        lastPercent = percent;
                        progress.onProgress(Math.min(99, percent), null);
                    }
                }
            }
            if (part.length() != EXPECTED_BYTES || !part.renameTo(target)) throw new IllegalStateException("incomplete download");
            progress.onProgress(100, null);
        } catch (Exception e) {
            Log.e(TAG, "Download failed", e);
            progress.onProgress(-1, e.getMessage());
        } finally {
            downloading = false;
        }
    }

    /** The model's answer to {@code prompt} (a few seconds to a minute), or null. Background thread only. */
    public static synchronized String generate(Context context, String system, String prompt) {
        if (!isReady(context)) return null;
        MAIN.removeCallbacks(CLOSE);
        try {
            if (llm == null) {
                // never start a ~1 GB load while the phone is short of memory or OCR / image labelling is loaded;
                // callers fall back to rules
                if (!com.example.voiceassistant.features.perf.MemoryGuard.mayLoadLlm(context)) return null;
                llm = LlmInference.createFromOptions(context.getApplicationContext(), LlmInference.LlmInferenceOptions.builder()
                        .setModelPath(modelFile(context).getAbsolutePath())
                        .setMaxTokens(512)
                        .build());
            }
            // Qwen's chat format.
            String text = llm.generateResponse("<|im_start|>system\n" + system + "<|im_end|>\n<|im_start|>user\n" + prompt
                    + "<|im_end|>\n<|im_start|>assistant\n");
            // Small models often wrap the answer in quotes, or leave one behind.
            return text == null ? null : text.replace("<|im_end|>", "").trim().replaceAll("^[\"“]+|[\"”]+$", "").trim();
        } catch (Exception | OutOfMemoryError e) {
            Log.e(TAG, "Generation failed", e);
            close();
            return null;
        } finally {
            MAIN.postDelayed(CLOSE, IDLE_CLOSE_MS);
        }
    }

    /** Frees the model's memory (about 1 GB) when it hasn't been used for a while. */
    private static synchronized void close() {
        if (llm != null) {
            try {
                llm.close();
            } catch (Exception ignored) {
                // already gone
            }
            llm = null;
        }
    }
}
