package com.example.voiceassistant.features.safety;

import android.content.Context;

import com.example.voiceassistant.utils.FlashlightHelper;

/** Plays a Morse pattern on the torch from a background thread; one run at a time. */
final class TorchSos {
    private static Thread runner;

    private TorchSos() {}

    static synchronized boolean isRunning() {
        return runner != null && runner.isAlive();
    }

    /**
     * Returns false when the torch can't be used (no flash, or the camera is busy in another app).
     * The probe switches the torch off, which fails in the same cases switching it on would.
     */
    static synchronized boolean start(Context context, long[] pattern) {
        Context ctx = context.getApplicationContext();
        stop();
        if (!FlashlightHelper.setFlashlight(ctx, false)) return false;
        Thread t = new Thread(() -> run(ctx, pattern), "torch-sos");
        runner = t;
        t.start();
        return true;
    }

    static synchronized boolean stop() {
        Thread t = runner;
        runner = null;
        if (t == null || !t.isAlive()) return false;
        t.interrupt();
        return true;
    }

    private static void run(Context ctx, long[] pattern) {
        try {
            for (int i = 0; i < pattern.length; i++) {
                if (Thread.currentThread().isInterrupted()) break;
                boolean on = i % 2 == 0;
                // Another app grabbed the camera mid-signal: give up quietly.
                if (!FlashlightHelper.setFlashlight(ctx, on) && on) break;
                Thread.sleep(pattern[i]);
            }
        } catch (InterruptedException ignored) {
            // Stopped by the user.
        } finally {
            FlashlightHelper.setFlashlight(ctx, false);
        }
    }
}
