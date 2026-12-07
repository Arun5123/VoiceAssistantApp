package com.example.voiceassistant.features.recorder;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.util.Log;

import com.example.voiceassistant.services.VoiceAssistantService;

import java.io.File;

/**
 * Plays a saved voice note. The wake-word loop is suspended meanwhile so it doesn't hear the
 * recording, and resumed when playback ends. Main thread only.
 */
public final class VoiceNotePlayer {
    private VoiceNotePlayer() {}

    private static final String TAG = "VoiceNotePlayer";
    private static MediaPlayer player;

    public static boolean isPlaying() {
        return player != null;
    }

    /** Starts playback; false (listening resumed) if the file can't be played. */
    public static boolean play(Context context, File f) {
        stop();
        MediaPlayer mp = new MediaPlayer();
        try {
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build());
            mp.setDataSource(f.getAbsolutePath());
            mp.setOnCompletionListener(p -> stop());
            mp.setOnErrorListener((p, what, extra) -> {
                stop();
                return true;
            });
            mp.prepare();
            mp.start();
        } catch (Exception e) {
            Log.e(TAG, "Could not play " + f, e);
            mp.release();
            VoiceAssistantService.resumeListening();
            return false;
        }
        player = mp;
        return true;
    }

    /** Stops playback (if any) and gives the microphone back to the assistant. */
    public static boolean stop() {
        MediaPlayer mp = player;
        player = null;
        if (mp == null) return false;
        try {
            mp.stop();
        } catch (IllegalStateException ignored) {
            // Already completed.
        }
        mp.release();
        VoiceAssistantService.resumeListening();
        return true;
    }
}
