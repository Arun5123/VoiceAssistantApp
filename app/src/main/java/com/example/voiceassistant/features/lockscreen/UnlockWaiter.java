package com.example.voiceassistant.features.lockscreen;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.features.MainThread;

/**
 * Waits for the user to unlock, then runs the held command once. Shows the unlock prompt
 * ({@link KeyguardManager#requestDismissKeyguard}) through the given activity, or through
 * {@link UnlockActivity} over the lock screen; also watches the lock itself, so unlocking any other
 * way (fingerprint on the lock screen, face) continues the command too. Main thread only.
 */
final class UnlockWaiter {
    private UnlockWaiter() {}

    private static final String TAG = "UnlockWaiter";
    static final long WAIT_MS = 30_000;
    private static final long POLL_MS = 500;
    /** A moment for the home screen to settle before the command opens anything. */
    private static final long SETTLE_MS = 700;
    /** A cancel sooner than this came from the system (screen asleep), not from the user. */
    private static final long QUICK_CANCEL_MS = 2_000;

    /** What to do when the wait ends. */
    interface Outcome {
        void unlocked();

        /** {@code cancelled} true when the user backed out of the unlock prompt; false on timeout. */
        void gaveUp(boolean cancelled);
    }

    private static Waiting current;

    private static final class Waiting {
        final Context context;
        final Outcome outcome;
        final long deadline;
        boolean done;

        Waiting(Context context, Outcome outcome) {
            this.context = context.getApplicationContext() != null ? context.getApplicationContext() : context;
            this.outcome = outcome;
            this.deadline = System.currentTimeMillis() + WAIT_MS;
        }
    }

    static void start(Context context, Activity activity, Outcome outcome) {
        if (current != null) current.done = true; // a newer request replaces the older one
        Waiting w = new Waiting(context, outcome);
        current = w;
        if (activity != null && !activity.isFinishing()) {
            dismissFrom(activity);
        } else {
            try {
                context.startActivity(new Intent(context, UnlockActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
            } catch (RuntimeException e) {
                // Background start refused: the user can still unlock by hand; the poll below notices.
                Log.w(TAG, "Couldn't show the unlock prompt", e);
            }
        }
        MainThread.get().postDelayed(() -> poll(w), POLL_MS);
    }

    /** Asks the system to show the PIN/fingerprint prompt over the lock screen. */
    static void dismissFrom(Activity activity) {
        KeyguardManager km = activity.getSystemService(KeyguardManager.class);
        if (km == null) return;
        long asked = System.currentTimeMillis();
        km.requestDismissKeyguard(activity, new KeyguardManager.KeyguardDismissCallback() {
            @Override
            public void onDismissSucceeded() {
                finish(true, false);
                if (activity instanceof UnlockActivity) activity.finish();
            }

            @Override
            public void onDismissCancelled() {
                // With the screen asleep the system cancels at once, before the user saw anything:
                // keep waiting for the unlock instead of giving up. A real "back" takes longer.
                if (System.currentTimeMillis() - asked >= QUICK_CANCEL_MS) finish(false, true);
                if (activity instanceof UnlockActivity) activity.finish();
            }

            @Override
            public void onDismissError() {
                // Keep watching: the user may still unlock another way.
                if (activity instanceof UnlockActivity) activity.finish();
            }
        });
    }

    private static void poll(Waiting w) {
        if (w.done || w != current) return;
        if (!LockGate.isLocked(w.context)) {
            finish(true, false);
        } else if (System.currentTimeMillis() >= w.deadline) {
            finish(false, false);
        } else {
            MainThread.get().postDelayed(() -> poll(w), POLL_MS);
        }
    }

    private static void finish(boolean unlocked, boolean cancelled) {
        Waiting w = current;
        if (w == null || w.done) return;
        w.done = true;
        current = null;
        if (unlocked) MainThread.get().postDelayed(w.outcome::unlocked, SETTLE_MS);
        else w.outcome.gaveUp(cancelled);
    }

    /** Whether a held command is waiting for the unlock. */
    static boolean waiting() {
        return current != null && !current.done;
    }
}
