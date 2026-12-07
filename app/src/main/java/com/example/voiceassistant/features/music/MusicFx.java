package com.example.voiceassistant.features.music;

import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.media.audiofx.BassBoost;
import android.media.audiofx.Equalizer;
import android.media.audiofx.LoudnessEnhancer;
import android.media.audiofx.Virtualizer;
import android.util.Log;

/**
 * The audio effects on one MediaPlayer's audio session: equalizer, bass boost, surround, loudness. Each effect has
 * its own try/catch, so a phone that lacks one still gets the rest. Re-created for every new MediaPlayer. Main thread.
 */
final class MusicFx {
    private static final String TAG = "MusicFx";
    private static int[] cachedBandsHz;
    private static int[] cachedRangeMb = {-1500, 1500};

    private Equalizer eq;
    private BassBoost bass;
    private Virtualizer virt;
    private LoudnessEnhancer loud;

    /** Creates the effects on {@code sessionId} and applies the state. */
    void attach(int sessionId, FxState fx) {
        release();
        if (sessionId == 0) return;
        try {
            eq = new Equalizer(0, sessionId);
            short[] r = eq.getBandLevelRange();
            cachedRangeMb = new int[] {r[0], r[1]};
            int n = eq.getNumberOfBands();
            int[] hz = new int[n];
            for (int i = 0; i < n; i++) hz[i] = eq.getCenterFreq((short) i) / 1000;
            cachedBandsHz = hz;
        } catch (RuntimeException e) {
            Log.w(TAG, "No equalizer", e);
            eq = null;
        }
        try {
            bass = new BassBoost(0, sessionId);
        } catch (RuntimeException e) {
            bass = null;
        }
        try {
            virt = new Virtualizer(0, sessionId);
        } catch (RuntimeException e) {
            virt = null;
        }
        try {
            loud = new LoudnessEnhancer(sessionId);
        } catch (RuntimeException e) {
            loud = null;
        }
        apply(fx);
    }

    /** Pushes the settings to the live effects (not pitch/speed). */
    void apply(FxState fx) {
        if (eq != null) {
            try {
                int[] lv = FxPresets.resolve(fx, cachedBandsHz, cachedRangeMb[0], cachedRangeMb[1]);
                boolean flat = true;
                for (int v : lv) if (v != 0) flat = false;
                for (int i = 0; i < lv.length; i++) eq.setBandLevel((short) i, (short) lv[i]);
                eq.setEnabled(!flat);
            } catch (RuntimeException e) {
                Log.w(TAG, "Equalizer failed", e);
            }
        }
        if (bass != null) {
            try {
                bass.setStrength((short) fx.bass);
                bass.setEnabled(fx.bass > 0);
            } catch (RuntimeException e) {
                Log.w(TAG, "Bass boost failed", e);
            }
        }
        if (virt != null) {
            try {
                virt.setStrength((short) fx.virtualizer);
                virt.setEnabled(fx.virtualizer > 0);
            } catch (RuntimeException e) {
                Log.w(TAG, "Surround failed", e);
            }
        }
        if (loud != null) {
            try {
                loud.setTargetGain(fx.loudnessMb);
                loud.setEnabled(fx.loudnessMb > 0);
            } catch (RuntimeException e) {
                Log.w(TAG, "Loudness failed", e);
            }
        }
    }

    /** Pitch and speed. Returns false when the phone refused. Don't call on a paused player: some phones start it. */
    static boolean applyParams(MediaPlayer mp, FxState fx) {
        if (mp == null) return false;
        try {
            mp.setPlaybackParams(new PlaybackParams().setSpeed(fx.speed).setPitch(FxPresets.pitchFactor(fx.pitchSemitones)));
            return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "Pitch/speed failed", e);
            return false;
        }
    }

    void release() {
        if (eq != null) try { eq.release(); } catch (RuntimeException ignored) { }
        if (bass != null) try { bass.release(); } catch (RuntimeException ignored) { }
        if (virt != null) try { virt.release(); } catch (RuntimeException ignored) { }
        if (loud != null) try { loud.release(); } catch (RuntimeException ignored) { }
        eq = null;
        bass = null;
        virt = null;
        loud = null;
    }

    /** Band centres (Hz) and level range, probed with a throw-away player when no song has played yet. */
    static int[] bandsHz() {
        if (cachedBandsHz == null) probe();
        return cachedBandsHz == null ? new int[0] : cachedBandsHz.clone();
    }

    static int[] rangeMb() {
        if (cachedBandsHz == null) probe();
        return cachedRangeMb.clone();
    }

    private static void probe() {
        MediaPlayer mp = null;
        Equalizer e = null;
        try {
            mp = new MediaPlayer();
            e = new Equalizer(0, mp.getAudioSessionId());
            short[] r = e.getBandLevelRange();
            cachedRangeMb = new int[] {r[0], r[1]};
            int n = e.getNumberOfBands();
            int[] hz = new int[n];
            for (int i = 0; i < n; i++) hz[i] = e.getCenterFreq((short) i) / 1000;
            cachedBandsHz = hz;
        } catch (RuntimeException ex) {
            Log.w(TAG, "Equalizer probe failed", ex);
            cachedBandsHz = new int[0];
        } finally {
            if (e != null) try { e.release(); } catch (RuntimeException ignored) { }
            if (mp != null) try { mp.release(); } catch (RuntimeException ignored) { }
        }
    }
}
