package com.example.voiceassistant.features.musicui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.media.audiofx.Visualizer;
import android.os.SystemClock;
import android.view.View;

import com.example.voiceassistant.features.hudkit.HudKit;
import com.example.voiceassistant.features.hudkit.ReactorRing;

/**
 * The Now Playing art: the HUD reactor ring with a live spectrum drawn inside it. The spectrum comes from
 * {@link Visualizer} on the player's audio session (needs RECORD_AUDIO); when that is not allowed or fails, a calm breathing
 * wave is drawn instead. The ring itself redraws at the HudKit power-policy rate (still in battery saver), and the capture runs
 * only while this view is attached and shown.
 */
final class VisualizerRing extends ReactorRing {
    private static final int BARS = 48;

    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private Visualizer viz;
    private int vizSession;
    private boolean vizFailed;
    private boolean playing;
    private volatile float[] live = new float[BARS];
    private float[] shown = new float[BARS];
    private boolean haveLive;

    VisualizerRing(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        bar.setStrokeCap(Paint.Cap.ROUND);
        bar.setStyle(Paint.Style.STROKE);
    }

    /** Called by the screen about 4 times a second: follows the audio session and the play state. */
    void follow(int audioSession, boolean isPlaying) {
        playing = isPlaying;
        setBusy(isPlaying);
        if (!isShown() || audioSession <= 0 || !isPlaying) {
            if (!isPlaying) haveLive = false;
            if (audioSession <= 0 || !isShown()) release();
            return;
        }
        if (viz != null && vizSession == audioSession) return;
        attach(audioSession);
    }

    private void attach(int session) {
        release();
        if (vizFailed && vizSession == session) return;
        vizSession = session;
        try {
            Visualizer v = new Visualizer(session);
            int[] range = Visualizer.getCaptureSizeRange();
            v.setCaptureSize(Math.min(range[1], Math.max(range[0], 512)));
            v.setDataCaptureListener(new Visualizer.OnDataCaptureListener() {
                @Override
                public void onWaveFormDataCapture(Visualizer vis, byte[] waveform, int samplingRate) {
                }

                @Override
                public void onFftDataCapture(Visualizer vis, byte[] fft, int samplingRate) {
                    live = MusicUiLogic.fftBars(fft, BARS);
                    haveLive = true;
                }
            }, Math.min(15000, Visualizer.getMaxCaptureRate() / 2), false, true);
            v.setEnabled(true);
            viz = v;
            vizFailed = false;
        } catch (RuntimeException e) {
            // No RECORD_AUDIO, no effect slot or an unsupported route: the calm wave is drawn instead.
            vizFailed = true;
            viz = null;
        }
    }

    void release() {
        Visualizer v = viz;
        viz = null;
        haveLive = false;
        if (v == null) return;
        try {
            v.setEnabled(false);
            v.release();
        } catch (RuntimeException ignored) {
            // already gone
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        release();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(View changed, int visibility) {
        super.onVisibilityChanged(changed, visibility);
        if (visibility != View.VISIBLE) release();
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        float w = getWidth();
        float h = getHeight();
        float R = Math.min(w, h) / 2f - 2 * density;
        if (R <= 0) return;
        float[] next = haveLive && viz != null ? live : MusicUiLogic.calmBars(BARS, SystemClock.uptimeMillis() / 1000f, playing);
        shown = MusicUiLogic.smooth(shown, next);
        float cx = w / 2f;
        float cy = h / 2f;
        float r0 = R * 0.20f;
        float span = R * 0.30f;
        bar.setStrokeWidth(Math.max(2f, R * 0.035f));
        for (int i = 0; i < shown.length; i++) {
            double a = Math.toRadians(-90.0 + i * 360.0 / shown.length);
            float len = span * Math.max(0.04f, shown[i]);
            float cos = (float) Math.cos(a);
            float sin = (float) Math.sin(a);
            bar.setColor(HudKit.withAlpha(i % 2 == 0 ? HudKit.CYAN : HudKit.PURPLE, 120 + Math.round(135 * shown[i])));
            c.drawLine(cx + cos * r0, cy + sin * r0, cx + cos * (r0 + len), cy + sin * (r0 + len), bar);
        }
    }
}
