package com.example.voiceassistant.features.hudkit;

import android.os.SystemClock;
import android.view.View;

/**
 * The frame clock for the small HUD animations. It runs only while its view is attached and shown, and takes its rate from the shared
 * {@link HudPower} policy ({@link HudKit#frameMs}): still in battery saver, below 20% on battery, with the screen off or with system
 * animations off. It follows power changes live: stops at once when the policy turns still, restarts when it lifts.
 */
final class HudTicker implements HudPower.Listener {
    private final View view;
    private final long startedAt = SystemClock.uptimeMillis();
    private int frameMs = HudKit.MS_BATTERY;
    private boolean running;
    private final Runnable frame = new Runnable() {
        @Override
        public void run() {
            running = false;
            if (!wanted()) return;
            view.invalidate();
            schedule();
        }
    };

    HudTicker(View view) {
        this.view = view;
    }

    /** Seconds since this view was made; stands still when animation is off. */
    float seconds() {
        if (frameMs == HudKit.STILL) return 1.2f;
        return (SystemClock.uptimeMillis() - startedAt) / 1000f;
    }

    void attached() {
        HudPower.add(view.getContext(), this);
        frameMs = HudPower.frameMs(view.getContext());
        schedule();
    }

    void detached() {
        HudPower.remove(this);
        stop();
    }

    void visibilityChanged() {
        if (view.isAttachedToWindow() && view.isShown()) {
            HudPower.recheck(view.getContext());
            frameMs = HudPower.frameMs(view.getContext());
        }
        if (wanted()) schedule();
        else stop();
    }

    @Override
    public void onHudPowerChanged(int ms) {
        frameMs = ms;
        if (wanted()) schedule();
        else stop();
        view.invalidate();
    }

    private void stop() {
        view.removeCallbacks(frame);
        running = false;
    }

    private boolean wanted() {
        return frameMs != HudKit.STILL && view.isAttachedToWindow() && view.isShown();
    }

    private void schedule() {
        if (running || !wanted()) return;
        running = true;
        view.postOnAnimationDelayed(frame, frameMs);
    }
}
