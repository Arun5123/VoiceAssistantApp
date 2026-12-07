package com.example.voiceassistant.services;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.voiceassistant.features.voiceid.PcmRing;
import com.example.voiceassistant.features.voiceid.VoiceLock;
import com.example.voiceassistant.features.wakegate.GateFeeder;

import org.tensorflow.lite.Interpreter;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;

/**
 * Offline "Hey Jarvis" detection with openWakeWord's models (assets/wakeword/, CC BY-NC-SA 4.0,
 * fine for personal use). It listens to the microphone with very little CPU, so Google's speech
 * recogniser only runs once the wake word was heard instead of nonstop.
 *
 * <p>Pipeline, as in openWakeWord: 80 ms of 16 kHz audio -> mel spectrogram frames -> one 96-value
 * embedding from the last 76 frames -> the wake-word model scores the last 16 embeddings.
 *
 * <p>Voice lock ("respond only to my voice"): the last 2.5 s of audio are kept, and when "Hey
 * Jarvis" is heard the speaker is checked against the owner's learned voice before waking up.
 *
 * <p>Energy gate (batch 16, meeting action 6; {@code features/wakegate}): when on, the models are skipped on chunks of
 * silence or steady noise, and the skipped chunks are caught up when sound comes back, so every score computed is the
 * same as without the gate. OFF by default ({@link #ENERGY_GATE_DEFAULT}) until the owner's recorded clips pass the
 * false-reject check ({@code .jarvis-work/batch16/WAKEGATE-CLIPS.md}). The listening loop reuses its buffers: no
 * allocation per chunk.
 */
public final class WakeWordEngine {
    private static final String TAG = "WakeWord";
    private static final String DIR = "wakeword/";
    private static final String MEL = DIR + "melspectrogram.tflite";
    private static final String EMBEDDING = DIR + "embedding_model.tflite";
    private static final String MODEL = DIR + "hey_jarvis_v0.1.tflite";

    private static final int SAMPLE_RATE = 16_000;
    private static final int CHUNK = 1280;            // 80 ms
    private static final int MEL_CONTEXT = 160 * 3;   // extra samples the mel model needs before a chunk
    private static final int MEL_WINDOW = 76;         // mel frames per embedding
    private static final int MEL_BINS = 32;
    private static final int EMBEDDINGS = 16;         // embeddings per score
    private static final int EMBEDDING_SIZE = 96;
    static final float THRESHOLD = 0.5f;
    private static final String PREFS = "wake_word";
    /** Voice lock: the audio kept for checking who said "Hey Jarvis" (2.5 s). */
    private static final int VOICE_CLIP = SAMPLE_RATE * 5 / 2;
    /** Voice lock: chunks read after the trigger so the end of "Jarvis" is in the clip (240 ms). */
    private static final int VOICE_POST_ROLL = 3;

    /**
     * The energy gate's switch when the owner hasn't set one. Turn to {@code true} only after the owner's recorded clips
     * pass the false-reject check (zero false rejects): see {@code .jarvis-work/batch16/WAKEGATE-CLIPS.md}.
     */
    static final boolean ENERGY_GATE_DEFAULT = false;
    private static final String GATE_KEY = "energy_gate";
    private static volatile String gateSummary = "";

    /** Whether the energy gate is on (the saved switch, else {@link #ENERGY_GATE_DEFAULT}). Read at each start. */
    public static boolean energyGate(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(GATE_KEY, ENERGY_GATE_DEFAULT);
    }

    /** Saves the energy-gate switch (takes effect at the next start); null goes back to the default. */
    public static void setEnergyGate(Context context, Boolean on) {
        android.content.SharedPreferences.Editor e = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        if (on == null) e.remove(GATE_KEY);
        else e.putBoolean(GATE_KEY, on);
        e.apply();
    }

    /** The last listening session's gate figures, e.g. "gate on: 9000 chunks, 85% skipped, ..." (empty before any). */
    public static String lastGateSummary() {
        return gateSummary;
    }

    /** The trigger level: the owner's tuned one ("train my wake word"), or the model's default. */
    public static float threshold(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat("threshold", THRESHOLD);
    }

    /** Saves a tuned trigger level; a negative value goes back to the default. */
    public static void setThreshold(Context context, float value) {
        android.content.SharedPreferences.Editor e = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        if (value < 0) e.remove("threshold");
        else e.putFloat("threshold", value);
        e.apply();
    }

    /** Measuring for training: the loudest score seen, instead of stopping at the trigger level. */
    private volatile boolean measuring;
    private volatile float maxScore;
    private volatile long measureUntil;

    public interface Listener {
        /** Called on the main thread; the engine has already stopped and released the microphone. */
        void onWakeWord();

        /** The microphone or a model failed while listening (main thread): fall back to the recogniser. */
        void onFailed();
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Context context;
    private volatile boolean running;
    /**
     * Bumped by every start and stop. A listening thread still busy (a voice-lock check can take
     * longer than stop() waits) sees it's stale and ends quietly instead of running on beside the
     * next one or reporting a wake-up nobody asked for.
     */
    private volatile int generation;
    private Thread thread;

    public WakeWordEngine(Context context) {
        this.context = context.getApplicationContext();
    }

    /** Whether the model files are bundled. */
    public static boolean isAvailable(Context context) {
        try {
            for (String f : new String[]{MEL, EMBEDDING, MODEL}) context.getAssets().openFd(f).close();
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    public boolean isRunning() {
        return running;
    }

    /** Starts listening; false if the models or the microphone couldn't be opened. */
    public synchronized boolean start(Listener listener) {
        return start(listener, -1f);
    }

    /**
     * Starts listening with its own trigger level ({@code threshold}; negative: the usual one), e.g.
     * a stricter one while Jarvis is speaking. False if the models or the microphone couldn't be opened.
     */
    @SuppressLint("MissingPermission") // the service only starts this with RECORD_AUDIO granted
    public synchronized boolean start(Listener listener, float threshold) {
        if (running) return true;
        Interpreter mel;
        Interpreter embedding;
        Interpreter model;
        try {
            // The bundled mel model's input is fixed at 1760 samples (one chunk plus its context).
            mel = new Interpreter(load(MEL), new Interpreter.Options().setNumThreads(1));
            embedding = new Interpreter(load(EMBEDDING), new Interpreter.Options().setNumThreads(1));
            model = new Interpreter(load(MODEL), new Interpreter.Options().setNumThreads(1));
        } catch (IOException | RuntimeException e) {
            Log.e(TAG, "Couldn't load the wake-word models", e);
            return false;
        }
        Pipeline pipe;
        try {
            pipe = new Pipeline(mel, embedding, model);
        } catch (RuntimeException e) {
            Log.e(TAG, "Couldn't set up the wake-word models", e);
            mel.close();
            embedding.close();
            model.close();
            return false;
        }
        int minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioRecord record;
        try {
            record = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(minBuffer, CHUNK * 2 * 4));
            if (record.getState() != AudioRecord.STATE_INITIALIZED) throw new IllegalStateException("not initialised");
            record.startRecording();
        } catch (RuntimeException e) {
            Log.e(TAG, "Couldn't open the microphone", e);
            pipe.close();
            return false;
        }
        running = true;
        int gen = ++generation;
        // Voice lock: have the speaker model ready before "Hey Jarvis" comes.
        if (!measuring) VoiceLock.preloadIfActive(context);
        float level = threshold >= 0f ? threshold : threshold(context);
        boolean gate = energyGate(context);
        thread = new Thread(() -> listen(gen, record, pipe, gate, listener, level), "wake-word");
        thread.start();
        return true;
    }

    /**
     * Training: listens for {@code millis} without triggering and reports the highest wake-word
     * score heard (main thread). The first scores come about 2 seconds after starting.
     */
    public synchronized boolean measure(long millis, java.util.function.Consumer<Float> result) {
        measuring = true;
        maxScore = 0f;
        measureUntil = System.currentTimeMillis() + millis;
        return start(new Listener() {
            @Override
            public void onWakeWord() {
                result.accept(maxScore);
            }

            @Override
            public void onFailed() {
                result.accept(-1f);
            }
        });
    }

    /** Stops and releases the microphone (waits briefly so the recogniser can take it next). */
    public synchronized void stop() {
        running = false;
        generation++;
        Thread t = thread;
        thread = null;
        if (t != null && t != Thread.currentThread()) {
            try {
                t.join(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void listen(int gen, AudioRecord record, Pipeline pipe, boolean gateOn, Listener listener, float level) {
        short[] chunk = new short[CHUNK];
        GateFeeder feeder = new GateFeeder(gateOn, CHUNK);
        PcmRing clip = new PcmRing(VOICE_CLIP);
        int checkVoiceIn = 0; // voice lock: chunks until the speaker is checked (0: nothing to check)
        float heardScore = 0f;
        boolean heard = false;
        boolean failed = false;
        try {
            while (running && gen == generation) {
                int read = 0;
                while (read < CHUNK && running && gen == generation) {
                    int n = record.read(chunk, read, CHUNK - read);
                    if (n <= 0) break;
                    read += n;
                }
                if (read < CHUNK) {
                    if (running && gen == generation) {
                        Log.w(TAG, "Microphone read failed");
                        failed = true;
                    }
                    break;
                }
                clip.write(chunk, 0, CHUNK);
                if (checkVoiceIn > 0 && --checkVoiceIn == 0) {
                    // "Hey Jarvis" was heard a moment ago: wake only for the owner's voice.
                    boolean owner = VoiceLock.allows(context, clip.all(), "Wake word (score " + heardScore + ")");
                    if (gen != generation) break; // stopped while checking: nobody is waiting for it
                    if (owner) {
                        heard = true;
                        break;
                    }
                    pipe.clearEmbeddings(); // someone else: start afresh so the same words don't trigger again
                }
                // The gate (when on) skips silence and steady noise and later catches up what it skipped. Training, a
                // pending voice check and a pipeline still filling up always run. Gate off: just this chunk.
                boolean force = measuring || checkVoiceIn > 0 || !pipe.primed();
                int toRun = feeder.offer(chunk, force);
                boolean stop = false;
                for (int i = 0; i < toRun && !stop; i++) {
                    float score = pipe.process(feeder.chunk(i));
                    if (Float.isNaN(score)) continue; // not enough audio yet for a score
                    if (measuring) {
                        maxScore = Math.max(maxScore, score);
                        if (System.currentTimeMillis() >= measureUntil) stop = true;
                        continue;
                    }
                    if (checkVoiceIn > 0) continue; // already waiting to check who said it
                    if (score >= level) {
                        Log.i(TAG, "Wake word heard (score " + score + ")");
                        if (VoiceLock.isActive(context)) {
                            heardScore = score;
                            checkVoiceIn = VOICE_POST_ROLL;
                            continue;
                        }
                        heard = true;
                        stop = true;
                    }
                }
                if (stop) break;
            }
        } catch (RuntimeException e) {
            Log.e(TAG, "Wake-word engine stopped", e);
            failed = true;
        } finally {
            try {
                record.stop();
            } catch (IllegalStateException ignored) {
                // never started
            }
            record.release();
            pipe.close();
            gateSummary = feeder.summary();
            if (gateOn) Log.i(TAG, gateSummary);
            if (gen == generation) running = false;
        }
        if (gen != generation && !heard && !measuring) return; // stopped (or restarted): a failure here is old news
        if (heard || (measuring && !failed)) main.post(listener::onWakeWord);
        else if (failed) main.post(listener::onFailed);
    }

    /**
     * The three models and every buffer they need, made once per listening session so the loop allocates nothing per
     * chunk. Same maths as before: mel frames for the newest chunk (with its context, scaled as openWakeWord does), one
     * embedding from the last 76 mel frames, a score from the last 16 embeddings.
     */
    private static final class Pipeline {
        private final Interpreter mel;
        private final Interpreter embedding;
        private final Interpreter model;
        private final float[] audio = new float[CHUNK + MEL_CONTEXT];
        private final float[][] melIn = {audio};
        private final float[][][][] melOut;
        private final float[][] melRing = new float[MEL_WINDOW][MEL_BINS];
        private int melNext;
        private int melCount;
        private final float[][][][] embIn = new float[1][MEL_WINDOW][MEL_BINS][1];
        private final float[][][][] embOut = new float[1][1][1][EMBEDDING_SIZE];
        private final float[][] embRing = new float[EMBEDDINGS][EMBEDDING_SIZE];
        private int embNext;
        private int embCount;
        private final float[][][] scoreIn = new float[1][EMBEDDINGS][EMBEDDING_SIZE];
        private final float[][] scoreOut = new float[1][1];

        Pipeline(Interpreter mel, Interpreter embedding, Interpreter model) {
            this.mel = mel;
            this.embedding = embedding;
            this.model = model;
            int[] shape = mel.getOutputTensor(0).shape(); // [1, 1, frames, 32]
            melOut = new float[shape[0]][shape[1]][shape[2]][shape[3]];
        }

        /** Whether a full window of embeddings is there (scores can come). */
        boolean primed() {
            return embCount >= EMBEDDINGS;
        }

        void clearEmbeddings() {
            embCount = 0;
        }

        /** Runs one chunk through the models; the wake-word score, or NaN while there isn't enough audio yet. */
        float process(short[] chunk) {
            // Slide the audio window: keep the context, append the new chunk.
            System.arraycopy(audio, CHUNK, audio, 0, MEL_CONTEXT);
            for (int i = 0; i < CHUNK; i++) audio[MEL_CONTEXT + i] = chunk[i];
            mel.run(melIn, melOut);
            for (float[] f : melOut[0][0]) {
                float[] dst = melRing[melNext];
                for (int b = 0; b < MEL_BINS; b++) dst[b] = f[b] / 10f + 2f;
                melNext = (melNext + 1) % MEL_WINDOW;
                if (melCount < MEL_WINDOW) melCount++;
            }
            if (melCount < MEL_WINDOW) return Float.NaN;
            for (int t = 0; t < MEL_WINDOW; t++) { // oldest first: the ring is full, so the oldest is at melNext
                float[] frame = melRing[(melNext + t) % MEL_WINDOW];
                for (int b = 0; b < MEL_BINS; b++) embIn[0][t][b][0] = frame[b];
            }
            embedding.run(embIn, embOut);
            System.arraycopy(embOut[0][0][0], 0, embRing[embNext], 0, EMBEDDING_SIZE);
            embNext = (embNext + 1) % EMBEDDINGS;
            if (embCount < EMBEDDINGS) embCount++;
            if (embCount < EMBEDDINGS) return Float.NaN;
            for (int i = 0; i < EMBEDDINGS; i++) {
                System.arraycopy(embRing[(embNext + i) % EMBEDDINGS], 0, scoreIn[0][i], 0, EMBEDDING_SIZE);
            }
            model.run(scoreIn, scoreOut);
            return scoreOut[0][0];
        }

        void close() {
            mel.close();
            embedding.close();
            model.close();
        }
    }

    private MappedByteBuffer load(String asset) throws IOException {
        try (AssetFileDescriptor fd = context.getAssets().openFd(asset);
             FileInputStream in = new FileInputStream(fd.getFileDescriptor());
             FileChannel channel = in.getChannel()) {
            return channel.map(FileChannel.MapMode.READ_ONLY, fd.getStartOffset(), fd.getDeclaredLength());
        }
    }
}
