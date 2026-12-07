package com.example.voiceassistant.features.lockscreen;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;

/** The user's lock-screen choices (off by default): "read messages on the lock screen". */
public final class LockSettings {
    private LockSettings() {}

    private static final String KEY_READ = "readMessagesOnLock";

    public static boolean readMessagesOnLock(Context context) {
        try {
            return JsonStore.of(context, "lockscreen").flag(KEY_READ, false);
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static void setReadMessagesOnLock(Context context, boolean on) {
        JsonStore.of(context, "lockscreen").put(KEY_READ, on);
    }
}
