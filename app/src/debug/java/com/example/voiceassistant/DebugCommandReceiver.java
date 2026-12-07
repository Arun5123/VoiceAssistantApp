package com.example.voiceassistant;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import android.os.Handler;
import android.os.Looper;

import com.example.voiceassistant.features.voiceid.VoiceLock;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.services.WakeWordEngine;

/**
 * Debug builds only: runs a typed command as if it had been spoken ("text"), or listens for
 * "Hey Jarvis" for 15 seconds and logs whether it was heard ("wake" = "test").
 * Voice lock QA ("voice"): "status" logs the voice-lock state; "verify" records 6 seconds and logs
 * how the speech compares with the owner's voice (tag VoiceLock / DebugCommand); "retap" tries
 * the recogniser with Jarvis's own audio again after it was found not to take it; "play:NAME"
 * plays files/voiceid/qa/NAME on the phone's speaker (test voices); "file:A[,B]" compares WAV files
 * there with the owner's voice or with each other.
 * Every call needs "--es token T" (DebugAccess). QA hooks (state, QA mode, fake clock, ticks, Base64 text, screen
 * tree) are in {@link DebugQa}.
 */
public class DebugCommandReceiver extends BroadcastReceiver {
    private static WakeWordEngine testEngine;

    @Override
    public void onReceive(Context context, Intent intent) {
        // Exported so adb can reach it, so every call must carry this install's secret token (see DebugAccess).
        if (!DebugAccess.allowed(context, intent.getStringExtra("token"))) {
            Log.w(DebugAccess.TAG, "DENIED debug command without a valid token (scripts/jv.sh sends it)");
            return;
        }
        if (DebugQa.handle(context, intent)) return;
        String voice = intent.getStringExtra("voice");
        if (voice != null) {
            Context app = context.getApplicationContext();
            if ("verify".equals(voice)) {
                PendingResult pending = goAsync();
                new Thread(() -> {
                    try {
                        Log.i("DebugCommand", "Voice " + VoiceLock.verifyFromMic(app, 6_000));
                    } finally {
                        pending.finish();
                    }
                }, "voice-verify").start();
            } else if (voice.startsWith("file:")) {
                PendingResult pending = goAsync();
                new Thread(() -> {
                    try {
                        Log.i("DebugCommand", "Voice " + VoiceLock.qaFiles(app, voice.substring(5)));
                    } finally {
                        pending.finish();
                    }
                }, "voice-file").start();
            } else if (voice.startsWith("play:")) {
                // QA: plays files/voiceid/qa/<name> on the phone's speaker (test voices for voice lock).
                java.io.File f = new java.io.File(app.getFilesDir(), "voiceid/qa/" + new java.io.File(voice.substring(5)).getName());
                android.media.MediaPlayer player = new android.media.MediaPlayer();
                try {
                    player.setDataSource(f.getPath());
                    player.setOnCompletionListener(android.media.MediaPlayer::release);
                    player.prepare();
                    player.start();
                    Log.i("DebugCommand", "Voice playing " + f.getName());
                } catch (java.io.IOException | RuntimeException e) {
                    player.release();
                    Log.w("DebugCommand", "Voice couldn't play " + f.getName() + ": " + e.getMessage());
                }
            } else if ("retap".equals(voice)) {
                com.example.voiceassistant.features.voiceid.AudioTap.resetForQa(app);
            } else {
                Log.i("DebugCommand", "Voice status: " + VoiceLock.describe(app));
            }
            return;
        }
        if ("measure".equals(intent.getStringExtra("wake"))) {
            // QA: the highest "Hey Jarvis" score heard in 12 seconds (the engine wakes at its threshold).
            if (testEngine != null) testEngine.stop();
            testEngine = new WakeWordEngine(context);
            boolean started = testEngine.measure(12_000, score -> Log.i("DebugCommand", "Wake measure: best score " + score));
            Log.i("DebugCommand", "Wake measure started: " + started);
            return;
        }
        if ("test".equals(intent.getStringExtra("wake"))) {
            if (testEngine != null) testEngine.stop();
            testEngine = new WakeWordEngine(context);
            boolean started = testEngine.start(new WakeWordEngine.Listener() {
                @Override
                public void onWakeWord() {
                    Log.i("DebugCommand", "Wake test: HEARD");
                }

                @Override
                public void onFailed() {
                    Log.w("DebugCommand", "Wake test: engine failed");
                }
            });
            Log.i("DebugCommand", "Wake test started: " + started);
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (testEngine != null && testEngine.isRunning()) Log.i("DebugCommand", "Wake test: not heard in 15 s");
                if (testEngine != null) testEngine.stop();
            }, 15_000);
            return;
        }
        if (intent.hasExtra("interrupt")) {
            // QA: as if "Hey Jarvis" was heard while Jarvis talks (barge-in).
            Log.i("DebugCommand", "Interrupt: " + (VoiceAssistantService.debugInterrupt() ? "done" : "not busy"));
            return;
        }
        String text = intent.getStringExtra("text");
        // QA: --ef confidence 0.3 makes the command look unsure, to test "Did you say ...?".
        float confidence = intent.getFloatExtra("confidence", com.example.voiceassistant.utils.ConfidenceGate.UNKNOWN);
        Log.i("DebugCommand", "Command: " + text + (confidence >= 0f ? " (confidence " + confidence + ")" : ""));
        if (text != null && !VoiceAssistantService.submitText(text, confidence)) {
            Log.w("DebugCommand", "Assistant service is not running");
        }
    }
}
