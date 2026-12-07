package com.example.voiceassistant.features.health;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.core.content.ContextCompat;

import java.time.LocalDateTime;

/** One-shot reads of the hardware step counter, stored into the daily {@link StepLedger}. */
final class StepSensor {
    private static final String TAG = "StepSensor";
    private static final long TIMEOUT_MS = 4000;

    interface Callback {
        /** {@code ledger} is null when the sensor could not be read. Runs on the main thread. */
        void done(StepLedger ledger);
    }

    private StepSensor() {}

    static boolean hasSensor(Context ctx) {
        SensorManager sm = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
        return sm != null && sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null;
    }

    static boolean hasPermission(Context ctx) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                || ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACTIVITY_RECOGNITION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Reads the counter once (the sensor reports its current value on registration). */
    static void read(Context context, Callback callback) {
        Context ctx = context.getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());
        SensorManager sm = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
        Sensor sensor = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        if (sensor == null || !hasPermission(ctx)) {
            main.post(() -> callback.done(null));
            return;
        }
        final boolean[] finished = {false};
        SensorEventListener listener = new SensorEventListener() {
            @Override
            public void onSensorChanged(SensorEvent event) {
                if (finished[0] || event.values == null || event.values.length == 0) return;
                finished[0] = true;
                sm.unregisterListener(this);
                StepLedger ledger = record(ctx, (long) event.values[0]);
                callback.done(ledger);
            }

            @Override
            public void onAccuracyChanged(Sensor s, int accuracy) {
            }
        };
        try {
            if (!sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL, main)) {
                main.post(() -> callback.done(null));
                return;
            }
        } catch (SecurityException e) {
            Log.w(TAG, "Step counter not allowed: " + e.getMessage());
            main.post(() -> callback.done(null));
            return;
        }
        main.postDelayed(() -> {
            if (finished[0]) return;
            finished[0] = true;
            sm.unregisterListener(listener);
            // No new event (some phones only report on a step): fall back to today's stored count.
            StepLedger stored = HealthStore.ledger(ctx);
            boolean today = stored.day == java.time.LocalDate.now().toEpochDay();
            callback.done(today ? stored : null);
        }, TIMEOUT_MS);
    }

    static StepLedger record(Context ctx, long counter) {
        LocalDateTime now = LocalDateTime.now();
        StepLedger ledger = HealthStore.ledger(ctx);
        ledger.update(now.toLocalDate().toEpochDay(), now.getHour() * 60 + now.getMinute(), counter);
        HealthStore.saveLedger(ctx, ledger);
        // Daily history for "how many steps this week" and the weekly summary.
        if (ledger.prevDay >= 0 && ledger.prevTotal >= 0) HealthStore.recordStepDay(ctx, ledger.prevDay, ledger.prevTotal);
        HealthStore.recordStepDay(ctx, ledger.day, ledger.today());
        return ledger;
    }

    private static SensorEventListener watcher;

    /**
     * Keeps a batched listener on the counter while Jarvis runs, so every walk is recorded even on
     * phones whose counter only reports while stepping (a one-off read then gets nothing).
     * Batched up to 10 minutes, so it costs almost no battery.
     */
    static synchronized void watch(Context context) {
        if (watcher != null) return;
        Context ctx = context.getApplicationContext();
        SensorManager sm = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
        Sensor sensor = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        if (sensor == null || !hasPermission(ctx)) return;
        android.os.HandlerThread thread = new android.os.HandlerThread("steps");
        thread.start();
        SensorEventListener l = new SensorEventListener() {
            @Override
            public void onSensorChanged(SensorEvent event) {
                if (event.values != null && event.values.length > 0) record(ctx, (long) event.values[0]);
            }

            @Override
            public void onAccuracyChanged(Sensor s, int accuracy) {
            }
        };
        try {
            if (sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_NORMAL, 600_000_000, new Handler(thread.getLooper()))) {
                watcher = l;
            } else {
                thread.quitSafely();
            }
        } catch (SecurityException e) {
            Log.w(TAG, "Step counter not allowed: " + e.getMessage());
            thread.quitSafely();
        }
    }

    /** Service-start / alarm hook: refresh the baseline quietly. */
    static void snapshot(Context ctx, Runnable after) {
        read(ctx, ledger -> {
            if (after != null) after.run();
        });
    }
}
