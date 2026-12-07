package com.example.voiceassistant.features.recorder;

import android.Manifest;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.voiceassistant.ApplicationClass;
import com.example.voiceassistant.R;
import com.example.voiceassistant.activities.MainActivity;
import com.example.voiceassistant.services.VoiceAssistantService;

import java.io.File;

/**
 * Records one voice note at a time (AAC in .m4a) into filesDir/voice_notes. Polls the input level
 * every 200 ms and stops on its own once the user goes quiet. Recordings stay on the phone.
 * All methods run on the main thread.
 */
public final class VoiceRecorder {
    private VoiceRecorder() {}

    private static final String TAG = "VoiceRecorder";
    static final String ACTION_STOP = "com.example.voiceassistant.features.recorder.STOP";
    private static final int NOTIFICATION_ID = 7_341;
    private static final int STOP_REQUEST = 7_342;
    private static final long POLL_MS = 200;

    /** Outcome of a stop: seconds saved, or why nothing was kept. */
    public static final class Result {
        public final int seconds;          // > 0 when saved
        public final boolean nothingHeard; // discarded: the user never spoke
        public final boolean failed;

        Result(int seconds, boolean nothingHeard, boolean failed) {
            this.seconds = seconds;
            this.nothingHeard = nothingHeard;
            this.failed = failed;
        }

        public String message(boolean tamil) {
            if (failed) {
                return tamil ? "மன்னிக்கவும், பதிவைச் சேமிக்க முடியவில்லை."
                        : "Sorry, I couldn't save that recording.";
            }
            if (nothingHeard) {
                return tamil ? "எதுவும் கேட்கவில்லை, அதனால் சேமிக்கவில்லை."
                        : "I didn't hear anything, so I didn't save it.";
            }
            return tamil ? VoiceNoteNames.lengthTa(seconds) + " குரல் குறிப்பைச் சேமித்தேன்."
                    : "Saved a " + VoiceNoteNames.lengthAdjectiveEn(seconds) + " voice note.";
        }
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static MediaRecorder recorder;
    private static File file;
    private static long startedWall;
    private static long startedElapsed;
    private static SilenceDetector detector;
    private static boolean tamil;

    private static final Runnable POLL = new Runnable() {
        @Override
        public void run() {
            if (recorder == null) return;
            int amp;
            try {
                amp = recorder.getMaxAmplitude();
            } catch (RuntimeException e) {
                amp = 0;
            }
            long elapsed = SystemClock.elapsedRealtime() - startedElapsed;
            SilenceDetector.Verdict v = detector.feed(amp, elapsed);
            if (v == SilenceDetector.Verdict.CONTINUE) {
                MAIN.postDelayed(this, POLL_MS);
            } else {
                Context ctx = ApplicationClass.getAppContext();
                if (ctx != null) stopAndAnnounce(ctx, v);
            }
        }
    };

    public static boolean isRecording() {
        return recorder != null;
    }

    public static boolean hasPermission(Context ctx) {
        return ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
    }

    static File dir(Context ctx) {
        File d = new File(ctx.getFilesDir(), VoiceNoteNames.DIR);
        if (!d.isDirectory() && !d.mkdirs()) Log.w(TAG, "Could not create " + d);
        return d;
    }

    /** Starts recording; false if the microphone couldn't be opened. */
    public static boolean start(Context context, boolean tamilReplies) {
        if (recorder != null) return true;
        Context ctx = context.getApplicationContext();
        if (!hasPermission(ctx)) return false;
        removeUnfinished(ctx);
        long now = System.currentTimeMillis();
        File out = new File(dir(ctx), VoiceNoteNames.recordingName(now));
        MediaRecorder r = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ? new MediaRecorder(ctx) : new MediaRecorder();
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC);
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            r.setAudioChannels(1);
            r.setAudioSamplingRate(44_100);
            r.setAudioEncodingBitRate(64_000);
            r.setMaxDuration((int) SilenceDetector.MAX_MS + 2_000);
            r.setOutputFile(out.getAbsolutePath());
            r.prepare();
            r.start();
        } catch (Exception e) {
            Log.e(TAG, "Could not start recording", e);
            r.release();
            //noinspection ResultOfMethodCallIgnored
            out.delete();
            return false;
        }
        recorder = r;
        file = out;
        tamil = tamilReplies;
        startedWall = now;
        startedElapsed = SystemClock.elapsedRealtime();
        detector = new SilenceDetector();
        MAIN.postDelayed(POLL, POLL_MS);
        showNotification(ctx);
        return true;
    }

    /** Stopped from the notification or the silence detector: speak the outcome proactively. */
    static void stopAndAnnounce(Context ctx, SilenceDetector.Verdict reason) {
        boolean wasTamil = tamil;
        Result r = stop(ctx, reason);
        if (r != null) VoiceAssistantService.announce(r.message(wasTamil));
    }

    /** Stops, saves (or discards an empty recording) and gives the microphone back. Null if not recording. */
    public static Result stop(Context context, SilenceDetector.Verdict reason) {
        if (recorder == null) return null;
        Context ctx = context.getApplicationContext();
        MAIN.removeCallbacks(POLL);
        MediaRecorder r = recorder;
        File f = file;
        boolean spoke = detector != null && detector.heardSpeech();
        long elapsed = SystemClock.elapsedRealtime() - startedElapsed;
        recorder = null;
        file = null;
        boolean ok = true;
        try {
            r.stop();
        } catch (RuntimeException e) {
            // Thrown when stop() comes before any audio was written.
            ok = false;
        } finally {
            r.release();
        }
        cancelNotification(ctx);
        VoiceAssistantService.resumeListening();

        if (reason == SilenceDetector.Verdict.NOTHING_HEARD && !spoke) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
            return new Result(0, true, false);
        }
        if (!ok || !f.isFile() || f.length() == 0) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
            return new Result(0, false, true);
        }
        int secs = VoiceNoteNames.secondsFromMillis(SilenceDetector.spokenLengthMs(elapsed, reason));
        File named = new File(f.getParentFile(), VoiceNoteNames.finalName(startedWall, secs));
        if (!f.renameTo(named)) {
            // An unnamed file is never listed and is cleaned up on the next start, so don't claim it was saved.
            Log.w(TAG, "Rename failed: " + f);
            return new Result(0, false, true);
        }
        return new Result(secs, false, false);
    }

    /** A recording cut off by a crash has no length in its name; it can't be trusted, so drop it. */
    private static void removeUnfinished(Context ctx) {
        File[] files = dir(ctx).listFiles();
        if (files == null) return;
        for (File f : files) {
            VoiceNoteNames.Note n = VoiceNoteNames.parse(f.getName());
            //noinspection ResultOfMethodCallIgnored
            if (n != null && n.seconds < 0) f.delete();
        }
    }

    private static void showNotification(Context ctx) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        PendingIntent open = PendingIntent.getActivity(ctx, NOTIFICATION_ID,
                new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getBroadcast(ctx, STOP_REQUEST,
                new Intent(ctx, RecorderReceiver.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = new NotificationCompat.Builder(ctx, ApplicationClass.CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_mic)
                .setContentTitle("Recording a voice note")
                .setContentText("Stops by itself when you go quiet.")
                .setContentIntent(open)
                .setOngoing(true)
                .setSilent(true)
                .setUsesChronometer(true)
                .setWhen(startedWall)
                .addAction(0, "Stop", stop);
        try {
            NotificationManagerCompat.from(ctx).notify(NOTIFICATION_ID, b.build());
        } catch (SecurityException ignored) {
            // Permission revoked between the check and the call.
        }
    }

    private static void cancelNotification(Context ctx) {
        NotificationManagerCompat.from(ctx).cancel(NOTIFICATION_ID);
    }
}
