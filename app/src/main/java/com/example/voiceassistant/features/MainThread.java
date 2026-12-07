package com.example.voiceassistant.features;

import android.os.Handler;
import android.os.Looper;

/**
 * Posts work to the main thread. The {@link Handler} is created on first use, not when a feature
 * class loads, so features can be constructed (and their matches() unit-tested) without Android.
 */
public final class MainThread {
    private static final MainThread INSTANCE = new MainThread();
    private volatile Handler handler;

    private MainThread() {}

    public static MainThread get() {
        return INSTANCE;
    }

    private Handler handler() {
        Handler h = handler;
        if (h == null) {
            synchronized (this) {
                if (handler == null) handler = new Handler(Looper.getMainLooper());
                h = handler;
            }
        }
        return h;
    }

    public boolean post(Runnable r) {
        return handler().post(r);
    }

    public boolean postDelayed(Runnable r, long delayMillis) {
        return handler().postDelayed(r, delayMillis);
    }

    public void removeCallbacks(Runnable r) {
        handler().removeCallbacks(r);
    }
}
