package com.example.voiceassistant.assist;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import com.example.voiceassistant.features.recorder.SilenceDetector;

import java.io.File;

/**
 * Records one short voice message to send (Opus in .ogg, the format WhatsApp uses for voice
 * notes; AAC .m4a before Android 10) and plays it back. Recording starts after a beep and stops
 * when the user goes quiet. Files live in cache/voice_messages and are removed after a day.
 * Main thread only.
 */
public final class VoiceClip {
    private VoiceClip() {}

    private static final String TAG = "VoiceClip";
    static final String DIR = "voice_messages";
    /** Kept under the assistant's two-minute busy watchdog. */
    private static final long MAX_MS = 75_000;
    private static final long POLL_MS = 200;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** A finished recording: the file and its length, or why there is none. */
    public static final class Result {
        public final File file;
        public final int seconds;
        public final boolean nothingHeard;

        Result(File file, int seconds, boolean nothingHeard) {
            this.file = file;
            this.seconds = seconds;
            this.nothingHeard = nothingHeard;
        }

        public boolean ok() {
            return file != null;
        }
    }

    public interface Done {
        void onDone(Result result);
    }

    private static MediaRecorder recorder;
    private static MediaPlayer player;

    /** Beeps, records until the user stops talking, and reports the result. False if the mic couldn't open. */
    public static boolean record(Context context, Done done) {
        if (recorder != null) return false;
        Context ctx = context.getApplicationContext();
        File dir = new File(ctx.getCacheDir(), DIR);
        if (!dir.isDirectory() && !dir.mkdirs()) return false;
        boolean opus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q;
        File out = new File(dir, "voice-" + System.currentTimeMillis() + (opus ? ".ogg" : ".m4a"));
        MediaRecorder r = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? new MediaRecorder(ctx) : new MediaRecorder();
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC);
            if (opus) {
                r.setOutputFormat(MediaRecorder.OutputFormat.OGG);
                r.setAudioEncoder(MediaRecorder.AudioEncoder.OPUS);
                r.setAudioSamplingRate(16_000);
                r.setAudioEncodingBitRate(24_000);
            } else {
                r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
                r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
                r.setAudioSamplingRate(44_100);
                r.setAudioEncodingBitRate(64_000);
            }
            r.setAudioChannels(1);
            r.setOutputFile(out.getAbsolutePath());
            r.prepare();
        } catch (Exception e) {
            Log.e(TAG, "Could not prepare the recorder", e);
            r.release();
            //noinspection ResultOfMethodCallIgnored
            out.delete();
            return false;
        }
        recorder = r;
        beep();
        // Start after the beep so it isn't in the recording.
        MAIN.postDelayed(() -> {
            if (recorder != r) return;
            try {
                r.start();
            } catch (RuntimeException e) {
                Log.e(TAG, "Could not start recording", e);
                recorder = null;
                r.release();
                //noinspection ResultOfMethodCallIgnored
                out.delete();
                done.onDone(new Result(null, 0, false));
                return;
            }
            long started = SystemClock.elapsedRealtime();
            SilenceDetector detector = new SilenceDetector();
            MAIN.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (recorder != r) return;
                    int amp;
                    try {
                        amp = r.getMaxAmplitude();
                    } catch (RuntimeException e) {
                        amp = 0;
                    }
                    long elapsed = SystemClock.elapsedRealtime() - started;
                    SilenceDetector.Verdict v = detector.feed(amp, elapsed);
                    if (v == SilenceDetector.Verdict.CONTINUE && elapsed < MAX_MS) {
                        MAIN.postDelayed(this, POLL_MS);
                        return;
                    }
                    done.onDone(finish(r, out, detector.heardSpeech(), SilenceDetector.spokenLengthMs(elapsed, v)));
                }
            }, POLL_MS);
        }, 350);
        return true;
    }

    private static Result finish(MediaRecorder r, File out, boolean heardSpeech, long spokenMs) {
        recorder = null;
        boolean ok = true;
        try {
            r.stop();
        } catch (RuntimeException e) {
            ok = false; // nothing was written
        } finally {
            r.release();
        }
        if (!heardSpeech || !ok || !out.isFile() || out.length() == 0) {
            //noinspection ResultOfMethodCallIgnored
            out.delete();
            return new Result(null, 0, !heardSpeech);
        }
        return new Result(out, (int) Math.max(1, Math.round(spokenMs / 1000.0)), false);
    }

    /** Plays a recording through the speaker, then runs {@code after}. */
    public static void play(File file, Runnable after) {
        stopPlaying();
        MediaPlayer mp = new MediaPlayer();
        try {
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build());
            mp.setDataSource(file.getAbsolutePath());
            mp.setOnCompletionListener(p -> {
                stopPlaying();
                after.run();
            });
            mp.setOnErrorListener((p, what, extra) -> {
                stopPlaying();
                after.run();
                return true;
            });
            mp.prepare();
            mp.start();
            player = mp;
        } catch (Exception e) {
            Log.e(TAG, "Could not play " + file, e);
            mp.release();
            after.run();
        }
    }

    private static void stopPlaying() {
        MediaPlayer mp = player;
        player = null;
        if (mp != null) mp.release();
    }

    /** Removes recordings left from earlier messages. */
    public static void clearOld(Context context) {
        File[] files = new File(context.getCacheDir(), DIR).listFiles();
        if (files == null) return;
        long dayAgo = System.currentTimeMillis() - 24 * 3600_000L;
        for (File f : files) {
            //noinspection ResultOfMethodCallIgnored
            if (f.lastModified() < dayAgo) f.delete();
        }
    }

    private static void beep() {
        try {
            ToneGenerator tone = new ToneGenerator(AudioManager.STREAM_MUSIC, 80);
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 200);
            MAIN.postDelayed(tone::release, 400);
        } catch (RuntimeException e) {
            Log.w(TAG, "No beep: " + e.getMessage());
        }
    }
}
