package com.example.voiceassistant.features.safety;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Find-my-phone's private state in its own preference file, {@value #PREFS}.xml: the secret code, the wrong-code
 * counters ({@link FindPhoneGuard}) and the request history ({@link FindPhoneHistory}). Kept apart from
 * feature_safety.xml so the whole file can stay out of the encrypted .jvbk backup (review S10 / S2) while emergency
 * contacts are still backed up. Android backup is off for everything (S1).
 */
final class FindPhoneStore {
    static final String PREFS = "feature_findphone";
    private static final String KEY_CODE = "code";
    private static final String KEY_GUARD = "guard";
    private static final String KEY_HISTORY = "history";
    /** Where the code lived before batch 16 (feature_safety.xml); also what an old backup restores. */
    private static final String OLD_KEY_CODE = "code";

    private FindPhoneStore() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static synchronized String code(Context ctx) {
        migrate(ctx);
        return prefs(ctx).getString(KEY_CODE, "");
    }

    static synchronized void setCode(Context ctx, String code) {
        migrate(ctx);
        prefs(ctx).edit().putString(KEY_CODE, code == null ? "" : code.trim()).apply();
    }

    /**
     * Moves a code found in feature_safety.xml (older app, or an old backup restored) into this file, then removes it there.
     * A code already set here wins.
     */
    private static void migrate(Context ctx) {
        try {
            SharedPreferences old = ctx.getApplicationContext().getSharedPreferences(SafetyStore.PREFS, Context.MODE_PRIVATE);
            if (!old.contains(OLD_KEY_CODE)) return;
            String c = old.getString(OLD_KEY_CODE, "");
            if (prefs(ctx).getString(KEY_CODE, "").isEmpty() && c != null && !c.trim().isEmpty()) {
                prefs(ctx).edit().putString(KEY_CODE, c.trim()).commit();
            }
            old.edit().remove(OLD_KEY_CODE).apply();
        } catch (RuntimeException ignored) {
            // a damaged old file: the code simply has to be set again
        }
    }

    /** Decides one find-my-phone shaped SMS and saves the counters. */
    static synchronized FindPhoneGuard.Decision decide(Context ctx, String from, boolean codeRight, long now) {
        FindPhoneGuard g = FindPhoneGuard.parse(prefs(ctx).getString(KEY_GUARD, ""));
        FindPhoneGuard.Decision d = g.decide(from, codeRight, now);
        prefs(ctx).edit().putString(KEY_GUARD, g.serialize()).apply();
        return d;
    }

    static synchronized void addHistory(Context ctx, FindPhoneHistory.Entry e) {
        FindPhoneHistory h = history(ctx);
        h.add(e);
        prefs(ctx).edit().putString(KEY_HISTORY, h.serialize()).apply();
    }

    static synchronized FindPhoneHistory history(Context ctx) {
        return FindPhoneHistory.parse(prefs(ctx).getString(KEY_HISTORY, ""));
    }

    /** The owner's "clear": the history list and every wrong-code block. The code stays. */
    static synchronized void clearHistoryAndBlocks(Context ctx) {
        prefs(ctx).edit().remove(KEY_HISTORY).remove(KEY_GUARD).apply();
    }
}
