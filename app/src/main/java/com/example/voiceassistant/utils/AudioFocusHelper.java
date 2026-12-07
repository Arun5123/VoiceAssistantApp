package com.example.voiceassistant.utils;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/**
 * Audio focus for a conversation: music ducks while Jarvis speaks, pauses while it listens for a
 * command, and resumes when the conversation ends. Resting (waiting for the wake word) holds none.
 * Also the one place that says how Jarvis's voice is played, so focus and speech agree.
 */
public final class AudioFocusHelper {
    private static final String TAG = "AudioFocus";

    private final AudioManager audioManager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    /** One listener for every request, so Android sees one client and each request replaces the last. */
    private final AudioManager.OnAudioFocusChangeListener listener =
            change -> Log.d(TAG, "Focus change " + change);
    private AudioFocusRequest held;
    private int heldGain;
    private boolean bluetooth;

    public AudioFocusHelper(Context context) {
        audioManager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
    }

    /**
     * How Jarvis's voice and earcons play: as speech on the media stream (its usual volume), or as a
     * voice call while a Bluetooth headset carries the conversation, since only that reaches the headset then.
     */
    public static AudioAttributes speechAttributes(boolean bluetooth) {
        return new AudioAttributes.Builder()
                .setUsage(bluetooth ? AudioAttributes.USAGE_VOICE_COMMUNICATION : AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build();
    }

    public AudioAttributes attributes() {
        return speechAttributes(bluetooth);
    }

    /** The conversation moved to (or off) a Bluetooth headset. */
    public void setBluetooth(boolean on) {
        if (bluetooth == on) return;
        bluetooth = on;
        if (held != null) {
            // Same listener, so the new request replaces the old one without letting music resume in between.
            int gain = heldGain;
            held = null;
            request(gain);
        }
    }

    /** Listening for a command: other audio pauses. */
    public void listening() {
        request(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
    }

    /** Speaking or working on a reply: other audio ducks. */
    public void speaking() {
        request(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK);
    }

    /** The conversation is over: other audio resumes. */
    public void release() {
        if (held == null || audioManager == null) return;
        try {
            audioManager.abandonAudioFocusRequest(held);
        } catch (RuntimeException e) {
            Log.w(TAG, "abandonAudioFocusRequest failed: " + e.getMessage());
        }
        held = null;
    }

    private void request(int gain) {
        if (audioManager == null || (held != null && heldGain == gain)) return;
        AudioFocusRequest request = new AudioFocusRequest.Builder(gain)
                .setAudioAttributes(attributes())
                .setOnAudioFocusChangeListener(listener, handler)
                .build();
        try {
            int result = audioManager.requestAudioFocus(request);
            if (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                held = request;
                heldGain = gain;
            } else {
                Log.d(TAG, "Focus not granted (" + result + ")");
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "requestAudioFocus failed: " + e.getMessage());
        }
    }
}
