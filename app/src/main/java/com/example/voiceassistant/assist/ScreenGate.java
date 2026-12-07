package com.example.voiceassistant.assist;

import android.app.KeyguardManager;
import android.content.Context;
import android.os.PowerManager;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.utils.Conversation;

/**
 * Screen work (reading Gmail, switching accounts, pressing Send) can't happen behind the lock
 * screen: the app opens underneath and Jarvis would read nothing and wrongly say "no emails".
 * This asks the user to unlock, waits up to 30 seconds, then carries on.
 */
public final class ScreenGate {
    private ScreenGate() {}

    static final long WAIT_MS = 30_000;
    private static final long POLL_MS = 500;

    /** Whether the phone is locked or its screen is off. */
    public static boolean locked(Context context) {
        KeyguardManager km = context.getSystemService(KeyguardManager.class);
        PowerManager pm = context.getSystemService(PowerManager.class);
        return (km != null && (km.isKeyguardLocked() || km.isDeviceLocked())) || (pm != null && !pm.isInteractive());
    }

    /**
     * Runs {@code then} at once when the phone is unlocked; otherwise says "Please unlock your
     * phone so I can open Gmail", waits, and runs it after the unlock (or gives up kindly).
     */
    public static void whenUnlocked(Conversation c, String appName, Runnable then) {
        Context ctx = c.context();
        if (ctx == null || !locked(ctx)) {
            then.run();
            return;
        }
        c.progress(c.t(appName + " திறக்க உங்கள் போனை அன்லாக் செய்யுங்கள்.",
                "Please unlock your phone so I can open " + appName + "."), null);
        long deadline = System.currentTimeMillis() + WAIT_MS;
        Runnable[] poll = new Runnable[1];
        poll[0] = () -> {
            if (!locked(ctx)) {
                // A moment for the home screen to settle before opening the app.
                MainThread.get().postDelayed(then, 700);
            } else if (System.currentTimeMillis() < deadline) {
                MainThread.get().postDelayed(poll[0], POLL_MS);
            } else {
                c.reply(c.t("போன் இன்னும் லாக் ஆக உள்ளது. அன்லாக் செய்த பிறகு மீண்டும் கேளுங்கள்.",
                        "Your phone is still locked. Ask me again once it's unlocked."));
            }
        };
        MainThread.get().postDelayed(poll[0], POLL_MS);
    }
}
