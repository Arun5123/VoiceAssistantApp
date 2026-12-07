package com.example.voiceassistant.features.callfollow;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.callguard.CallGuard;

import java.util.Map;

/**
 * Jarvis's own block list. Android gives a normal app no way to write the phone's block list, so "block" means: this list, which
 * {@code CallGuard} (the call-screening service, and the ringing hook when Jarvis may end calls) consults and rejects.
 */
public final class BlockList {
    private BlockList() {}

    private static final String KEY = "blocked";

    private static JsonStore store(Context context) {
        return JsonStore.of(context, "callfollow");
    }

    /** Whether this number is on Jarvis's block list. Safe on any thread. */
    public static boolean isBlocked(Context context, String number) {
        try {
            String key = CallFollowRules.key(number);
            if (key.length() < 6) return false;
            synchronized (BlockList.class) {
                return NumberList.active(NumberList.decode(store(context).string(KEY, "")), key, System.currentTimeMillis());
            }
        } catch (RuntimeException e) {
            return false;
        }
    }

    static void add(Context context, String number) {
        String key = CallFollowRules.key(number);
        if (key.length() < 6) return;
        synchronized (BlockList.class) {
            Map<String, Long> m = NumberList.decode(store(context).string(KEY, ""));
            store(context).put(KEY, NumberList.encode(NumberList.put(m, key, NumberList.FOREVER, System.currentTimeMillis())));
        }
    }

    /** Whether Jarvis can really reject a call from a listed number: it is the call-screening app, or may end calls. */
    static boolean canEnforce(Context context) {
        try {
            if (CallGuard.hasScreeningRole(context)) return true;
            return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                    && ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
