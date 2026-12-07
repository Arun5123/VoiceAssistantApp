package com.example.voiceassistant.features.voiceid;

import android.annotation.SuppressLint;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.util.Log;

import java.io.FileDescriptor;
import java.io.IOException;
import java.io.InterruptedIOException;

/**
 * Voice lock inside a conversation (Android 13+): Jarvis records the microphone itself and hands
 * the audio to the speech recogniser through a pipe ({@link RecognizerIntent#EXTRA_AUDIO_SOURCE}),
 * keeping a copy, so what was said can be checked against the owner's voice before Jarvis acts on it.
 *
 * <p>One microphone recording ({@link Mic}) runs across the recogniser's back-to-back attempts: given
 * outside audio, the recogniser ends an attempt after its silence time with no grace for the first
 * word, so attempts restart every second or two while nobody speaks. The few hundred milliseconds
 * between two attempts are handed to the next one first, so a word said in that gap isn't lost. The
 * microphone is let go when nobody takes its audio for a moment, and at once when Jarvis stops
 * listening ({@link #releaseMic}).
 *
 * <p>Fail-safe: if the recogniser doesn't read the pipe (it opens the microphone itself), the pipe
 * fills up within about two seconds; the tap then steps aside, remembers that this recogniser
 * version doesn't take outside audio, and conversations go back to normal recognition.
 */
public final class AudioTap {
    private static final String TAG = "VoiceLock";
    private static final int RATE = 16_000;
    /** 20 ms. */
    private static final int FRAME = 320;
    /** The pipe's size is set to 64 KiB (about 2 s of audio); Linux's F_SETPIPE_SZ. */
    private static final int PIPE_BYTES = 64 * 1024;
    private static final int F_SETPIPE_SZ = 1031;
    /** Read less than this (half a second) before the pipe filled: the recogniser isn't using it. */
    private static final int STALL_SLACK_BYTES = RATE;
    private static final int KEEP_SECONDS = 12;
    private static final long READ_SIDE_CLOSE_MS = 3000;
    /** The microphone stays open this long for the recogniser's next attempt. */
    private static final int KEEP_MIC_SAMPLES = RATE * 3 / 2;
    /** Audio between two attempts is handed on only when the gap was this short (a quick restart). */
    static final int MAX_GAP_SAMPLES = RATE * 6 / 10;
    private static final String PREFS = "voice_id";
    private static final String UNSUPPORTED_KEY = "tap_unsupported_by";
    private static final String WORKS_KEY = "tap_works_with";

    /** Told (on the microphone's thread) when the recogniser turned out not to read the audio. */
    public interface Listener {
        void onStalled(AudioTap tap);
    }

    private final PcmRing ring = new PcmRing(RATE * KEEP_SECONDS);
    private final ParcelFileDescriptor readSide;
    private final ParcelFileDescriptor writeSide;
    private final Listener listener;
    private final java.util.concurrent.atomic.AtomicBoolean writeClosed = new java.util.concurrent.atomic.AtomicBoolean();
    private final byte[] bytes = new byte[FRAME * 2];
    private volatile boolean running = true;
    /** The audio between the previous attempt and this one still has to be handed over. */
    private volatile boolean needsGap = true;
    private volatile long written;
    private volatile long dropped;
    private volatile boolean stalled;
    private boolean readerGone;

    private AudioTap(ParcelFileDescriptor[] pipe, Listener listener) {
        this.readSide = pipe[0];
        this.writeSide = pipe[1];
        this.listener = listener;
    }

    /**
     * Starts handing the microphone to one recogniser attempt. Null when this Android or recogniser
     * can't take outside audio, or the microphone couldn't be opened: the recogniser then listens as usual.
     */
    @SuppressLint("NewApi") // isSupported() is false below Android 13
    public static AudioTap start(Context context, Listener listener) {
        if (!isSupported(context)) return null;
        ParcelFileDescriptor[] pipe;
        try {
            pipe = ParcelFileDescriptor.createPipe();
        } catch (IOException e) {
            Log.w(TAG, "No pipe for the recogniser: " + e.getMessage());
            return null;
        }
        try {
            FileDescriptor w = pipe[1].getFileDescriptor();
            try {
                Os.fcntlInt(w, F_SETPIPE_SZ, PIPE_BYTES);
            } catch (ErrnoException e) {
                Log.w(TAG, "Pipe size stays the default: " + e.getMessage());
            }
            // Never block the microphone thread: if the recogniser stops reading, audio is dropped.
            Os.fcntlInt(w, OsConstants.F_SETFL, Os.fcntlInt(w, OsConstants.F_GETFL, 0) | OsConstants.O_NONBLOCK);
        } catch (ErrnoException e) {
            Log.w(TAG, "Couldn't set up the pipe for the recogniser: " + e.getMessage());
            closeQuietly(pipe[0]);
            closeQuietly(pipe[1]);
            return null;
        }
        AudioTap tap = new AudioTap(pipe, listener);
        if (!Mic.attach(tap)) {
            closeQuietly(pipe[0]);
            closeQuietly(pipe[1]);
            return null;
        }
        return tap;
    }

    /** Hands the pipe (and its format: 16 kHz, mono, 16-bit) to the recogniser. */
    public void addTo(Intent intent) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;
        intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, readSide)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, RATE);
    }

    /** What was heard so far (up to the last 12 seconds), 16 kHz mono. */
    public short[] audio() {
        return ring.all();
    }

    /** True when the recogniser never read the audio (it used its own microphone). */
    public boolean stalled() {
        return stalled;
    }

    /** True once the recogniser has read more than the pipe can hold: it really listens to this audio. */
    public boolean consumed() {
        return written > PIPE_BYTES + STALL_SLACK_BYTES;
    }

    public String stats() {
        return "wrote " + written / 2 * 1000 / RATE + " ms, dropped " + dropped / 2 * 1000 / RATE + " ms"
                + (stalled ? ", never read" : "");
    }

    /**
     * Ends this attempt's audio for the recogniser (the microphone stays open briefly for the next
     * attempt). The captured audio stays readable. Returns at once.
     */
    public void stop() {
        if (!running) return;
        running = false;
        if (!Mic.detach(this)) closeWriteSide(); // no microphone thread to do it
        // The recogniser's start message may still be queued with our end of the pipe in its intent:
        // closing it before that is sent would fail the send, so it's closed a little later.
        com.example.voiceassistant.features.MainThread.get().postDelayed(() -> closeQuietly(readSide), READ_SIDE_CLOSE_MS);
    }

    /** Stops Jarvis's own microphone now (Jarvis stopped listening, or another recording needs it). */
    public static void releaseMic() {
        Mic.release();
    }

    /** Recogniser failures in a row, without it reading the audio, after which it isn't given Jarvis's audio any more. */
    public static final int MAX_FAILED_ATTEMPTS = 3;

    /**
     * Whether a recogniser error looks like it refused Jarvis's audio: an audio or client error
     * before it read more than the pipe holds. (Network and "nothing heard" errors don't count.)
     * Several in a row and the tap steps aside, so the owner can still talk to Jarvis.
     */
    public static boolean refusedAudio(int error, boolean consumed) {
        return !consumed && (error == android.speech.SpeechRecognizer.ERROR_AUDIO
                || error == android.speech.SpeechRecognizer.ERROR_CLIENT);
    }

    /** Called on the microphone's thread with new audio. */
    private void feed(short[] frame, int n) {
        ring.write(frame, 0, n);
        if (readerGone || stalled || writeClosed.get()) return;
        int len = n * 2;
        for (int i = 0; i < n; i++) {
            bytes[2 * i] = (byte) frame[i];
            bytes[2 * i + 1] = (byte) (frame[i] >> 8);
        }
        FileDescriptor fd = writeSide.getFileDescriptor();
        for (int off = 0; off < len; off += 4096) { // a pipe takes up to 4 KiB whole or not at all
            int chunk = Math.min(4096, len - off);
            try {
                int w = Os.write(fd, bytes, off, chunk);
                written += w;
                if (w < chunk) dropped += chunk - w;
            } catch (ErrnoException e) {
                if (e.errno == OsConstants.EAGAIN) {
                    dropped += chunk;
                    if (written <= PIPE_BYTES + STALL_SLACK_BYTES && !stalled) {
                        stalled = true;
                        Log.w(TAG, "The recogniser isn't reading Jarvis's audio (" + stats() + ")");
                        if (listener != null) listener.onStalled(this);
                    }
                } else {
                    readerGone = true; // EPIPE: the recogniser closed it; keep recording for the check
                }
                return;
            } catch (InterruptedIOException e) {
                readerGone = true;
                return;
            }
        }
    }

    private void closeWriteSide() {
        if (writeClosed.compareAndSet(false, true)) closeQuietly(writeSide); // end of audio for the recogniser
    }

    private static void closeQuietly(ParcelFileDescriptor pfd) {
        try {
            pfd.close();
        } catch (IOException ignored) {
            // already closed
        }
    }

    /**
     * Jarvis's microphone for the recogniser: one recording shared by consecutive attempts. All of
     * its state is guarded by the class lock; audio is read on its own thread.
     */
    private static final class Mic {
        private static Mic current;

        private final AudioRecord record;
        /** The latest audio, for the gap between two attempts. */
        private final PcmRing recent = new PcmRing(MAX_GAP_SAMPLES);
        private AudioTap tap;
        /** recent.total() when the last attempt ended. */
        private long detachedAt;
        private boolean alive = true;

        private Mic(AudioRecord record) {
            this.record = record;
        }

        @SuppressLint("MissingPermission") // the assistant service only listens with RECORD_AUDIO granted
        static synchronized boolean attach(AudioTap tap) {
            Mic mic = current;
            if (mic == null) {
                AudioRecord record = null;
                try {
                    int min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
                    record = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO,
                            AudioFormat.ENCODING_PCM_16BIT, Math.max(min, RATE)); // 0.5 s of slack
                    if (record.getState() != AudioRecord.STATE_INITIALIZED) throw new IllegalStateException("not initialised");
                    record.startRecording();
                } catch (RuntimeException e) {
                    Log.w(TAG, "Couldn't start Jarvis's own microphone for the recogniser: " + e.getMessage());
                    if (record != null) record.release();
                    return false;
                }
                mic = new Mic(record);
                current = mic;
                tap.needsGap = false; // a fresh recording: nothing to hand over
                Mic started = mic;
                new Thread(started::pump, "voice-tap").start();
            } else if (mic.tap != null) {
                mic.tap.running = false;
                mic.tap.closeWriteSide();
            }
            mic.tap = tap;
            return true;
        }

        /** False when no microphone thread is running to close the tap's pipe. */
        static synchronized boolean detach(AudioTap tap) {
            Mic mic = current;
            if (mic == null || mic.tap != tap) return false;
            mic.tap = null;
            mic.detachedAt = mic.recent.total();
            tap.closeWriteSide();
            return true;
        }

        static synchronized void release() {
            Mic mic = current;
            if (mic == null) return;
            mic.alive = false;
            current = null;
            if (mic.tap != null) {
                mic.tap.running = false;
                mic.tap.closeWriteSide();
                mic.tap = null;
            }
        }

        private void pump() {
            short[] frame = new short[FRAME];
            try {
                while (true) {
                    int n = record.read(frame, 0, FRAME);
                    AudioTap t;
                    synchronized (Mic.class) {
                        if (!alive) break;
                        if (n > 0) recent.write(frame, 0, n);
                        t = tap;
                        // A failed read, or nobody came back for the audio: stop before anyone attaches again.
                        if (n <= 0 || (t == null && recent.total() - detachedAt > KEEP_MIC_SAMPLES)) {
                            if (n <= 0) Log.w(TAG, "Microphone read failed (" + n + ")");
                            alive = false;
                            if (current == this) current = null;
                            break;
                        }
                        if (t != null && t.needsGap) {
                            t.needsGap = false;
                            long gap = recent.total() - detachedAt;
                            if (gap <= MAX_GAP_SAMPLES) {
                                short[] between = recent.latest((int) gap);
                                for (int at = 0; at < between.length; at += FRAME) {
                                    int len = Math.min(FRAME, between.length - at);
                                    short[] part = java.util.Arrays.copyOfRange(between, at, at + len);
                                    t.feed(part, len);
                                }
                                continue; // this frame was part of the gap
                            }
                        }
                    }
                    if (t != null) t.feed(frame, n);
                }
            } catch (RuntimeException e) {
                Log.e(TAG, "Jarvis's microphone stopped", e);
            } finally {
                try {
                    record.stop();
                } catch (IllegalStateException ignored) {
                    // never started
                }
                record.release();
                synchronized (Mic.class) {
                    alive = false;
                    if (current == this) current = null;
                    if (tap != null) {
                        tap.running = false;
                        tap.closeWriteSide(); // the microphone failed: end the recogniser's audio
                        tap = null;
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ does the recogniser take it?

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** "package:versionCode" of the phone's speech recogniser, or "" when unknown. */
    static String recogniser(Context context) {
        String setting = Settings.Secure.getString(context.getContentResolver(), "voice_recognition_service");
        ComponentName cn = setting == null ? null : ComponentName.unflattenFromString(setting);
        if (cn == null) return "";
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(cn.getPackageName(), 0);
            long version = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? info.getLongVersionCode() : info.versionCode;
            return cn.getPackageName() + ":" + version;
        } catch (PackageManager.NameNotFoundException e) {
            return cn.getPackageName();
        }
    }

    /** Android 13+ and the recogniser (this version of it) hasn't been seen ignoring outside audio. */
    public static boolean isSupported(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false;
        String refused = prefs(context).getString(UNSUPPORTED_KEY, null);
        return refused == null || !refused.equals(recogniser(context));
    }

    /** The recogniser opened the microphone itself: stop trying with this version of it. */
    public static void markUnsupported(Context context, String why) {
        String who = recogniser(context);
        prefs(context).edit().putString(UNSUPPORTED_KEY, who).remove(WORKS_KEY).apply();
        Log.w(TAG, "Conversation speech can't be checked: " + who + " doesn't take Jarvis's audio (" + why + "). "
                + "Voice lock keeps checking the wake word.");
    }

    /** The recogniser read the audio and answered: remember it for the status line. */
    public static void markWorks(Context context) {
        String who = recogniser(context);
        if (!who.equals(prefs(context).getString(WORKS_KEY, null))) {
            prefs(context).edit().putString(WORKS_KEY, who).apply();
            Log.i(TAG, "The recogniser " + who + " takes Jarvis's audio: conversation speech is checked too");
        }
    }

    /** QA (debug hook "voice retap"): forget what was learned about the recogniser, so it's tried again. */
    public static void resetForQa(Context context) {
        prefs(context).edit().remove(UNSUPPORTED_KEY).remove(WORKS_KEY).apply();
        Log.i(TAG, "Conversation check: the recogniser will be tried with Jarvis's audio again");
    }

    /** For the status line: whether speech inside a conversation is checked. */
    public static String state(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return "off (needs Android 13)";
        if (!isSupported(context)) return "off (the recogniser doesn't take Jarvis's audio)";
        return recogniser(context).equals(prefs(context).getString(WORKS_KEY, null)) ? "on" : "untested";
    }
}
