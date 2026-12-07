package com.example.voiceassistant.features.safety;

import android.Manifest;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;

import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.FlashlightHelper;

/**
 * Rings the alarm tone at full alarm volume and blinks the torch so a lost phone can be found.
 * The alarm stream plays even in silent/vibrate mode. Main thread only.
 */
final class PhoneRinger {
    private static final String TAG = "PhoneRinger";
    static final long RING_MS = 60_000;
    private static final long BLINK_MS = 500;

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static MediaPlayer player;
    private static int savedVolume = -1;
    private static boolean torchOn;
    private static boolean suspendedListening;
    private static Runnable onStopped;
    private static Context appCtx;

    private PhoneRinger() {}

    static boolean isRinging() {
        return player != null;
    }

    static void setOnStopped(Runnable r) {
        onStopped = r;
    }

    /** Drops the callback only if it is still {@code r} (avoids leaking a destroyed activity). */
    static void clearOnStopped(Runnable r) {
        if (onStopped == r) onStopped = null;
    }

    static void start(Context context) {
        appCtx = context.getApplicationContext();
        main.removeCallbacks(STOP);
        main.postDelayed(STOP, RING_MS);
        if (player != null) return; // Already ringing: just extended.
        AudioManager am = (AudioManager) appCtx.getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            try {
                savedVolume = am.getStreamVolume(AudioManager.STREAM_ALARM);
                am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0);
            } catch (SecurityException e) {
                // Some Do Not Disturb setups refuse volume changes: ring at the current volume.
                savedVolume = -1;
            }
        }
        // Keep the wake-word loop from hearing (and reacting to) the ringtone.
        if (VoiceAssistantService.isRunning()) {
            VoiceAssistantService.suspendListening();
            suspendedListening = true;
        }
        player = create(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM));
        if (player == null) player = create(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE));
        if (player == null) player = create(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION));
        if (player == null) Log.e(TAG, "No playable tone; flashing the torch only");
        else {
            try {
                player.start();
            } catch (IllegalStateException e) {
                Log.w(TAG, "Tone failed to start: " + e.getMessage());
            }
        }
        main.post(BLINK);
    }

    private static MediaPlayer create(Uri uri) {
        if (uri == null) return null;
        MediaPlayer mp = new MediaPlayer();
        try {
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
            if (SafetyDevice.granted(appCtx, Manifest.permission.WAKE_LOCK)) {
                mp.setWakeMode(appCtx, PowerManager.PARTIAL_WAKE_LOCK);
            }
            mp.setDataSource(appCtx, uri);
            mp.setLooping(true);
            mp.prepare();
            return mp;
        } catch (Exception e) {
            Log.w(TAG, "Tone " + uri + " failed: " + e.getMessage());
            mp.release();
            return null;
        }
    }

    private static final Runnable BLINK = new Runnable() {
        @Override
        public void run() {
            if (appCtx == null) return;
            torchOn = !torchOn;
            FlashlightHelper.setFlashlight(appCtx, torchOn); // Camera busy: just no blink.
            main.postDelayed(this, BLINK_MS);
        }
    };

    static final Runnable STOP = PhoneRinger::stop;

    static void stop() {
        main.removeCallbacks(STOP);
        main.removeCallbacks(BLINK);
        if (player != null) {
            try {
                player.stop();
            } catch (Exception ignored) {
            }
            player.release();
            player = null;
        }
        if (appCtx != null) {
            if (torchOn) FlashlightHelper.setFlashlight(appCtx, false);
            torchOn = false;
            AudioManager am = (AudioManager) appCtx.getSystemService(Context.AUDIO_SERVICE);
            if (am != null && savedVolume >= 0) {
                try {
                    am.setStreamVolume(AudioManager.STREAM_ALARM, savedVolume, 0);
                } catch (SecurityException ignored) {
                }
            }
        }
        savedVolume = -1;
        if (suspendedListening) {
            suspendedListening = false;
            VoiceAssistantService.resumeListening();
        }
        Runnable r = onStopped;
        onStopped = null;
        if (r != null) r.run();
    }
}
