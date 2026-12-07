package com.example.voiceassistant.features.easy;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.utils.ConfigManager;

/**
 * What easy mode remembers (JsonStore "easy"): the simple-mode switch, whether we slowed the voice and the speed before.
 * Batch 17 (P16b): turning simple mode on also turns on Tamil replies and a slower voice (see {@link ReplyLanguage});
 * turning it off puts back what simple mode changed, and nothing the owner chose himself.
 */
public final class EasyStore {
    private EasyStore() {}

    private static final String STORE = "easy";
    private static final String KEY_SIMPLE = "simple", KEY_SLOWED = "slowed", KEY_RATE_BEFORE = "rate_before_x1000";

    /** Cached so Feature.matches (no Context) and the lead's reply hook can read it cheaply. */
    private static volatile boolean simpleCache;

    public static boolean isSimple() {
        return simpleCache;
    }

    /** Warm the cache at app start (see NEEDS-easy.md). */
    public static void init(Context c) {
        try {
            simpleCache = JsonStore.of(c, STORE).flag(KEY_SIMPLE, false);
        } catch (RuntimeException e) {
            simpleCache = false;
        }
    }

    public static boolean isSimple(Context c) {
        return JsonStore.of(c, STORE).flag(KEY_SIMPLE, false);
    }

    /** Persona SIMPLE (workstream E) may call this too. */
    public static void setSimple(Context c, boolean on) {
        boolean was;
        try {
            was = isSimple(c);
        } catch (RuntimeException e) {
            was = !on; // unknown: apply the defaults
        }
        simpleCache = on;
        JsonStore.of(c, STORE).put(KEY_SIMPLE, on);
        syncPersona(c, on);
        if (was != on) applyDefaults(c, on);
    }

    /** Tamil replies and a slower voice when simple mode goes on; back to the old ones when it goes off (only what it set). */
    private static void applyDefaults(Context c, boolean on) {
        try {
            ReplyLanguage.State before = ConfigManager.replyLanguage(c);
            ReplyLanguage.State after = on ? ReplyLanguage.simpleOn(before) : ReplyLanguage.simpleOff(before);
            if (!after.sameAs(before)) ConfigManager.setReplyLanguage(c, after);
        } catch (RuntimeException ignored) {
            // the language stays as it was; simple mode itself is set
        }
        try {
            float rate = ConfigManager.getTtsRate(c);
            if (on) {
                float slower = ReplyLanguage.slowerRate(rate);
                if (slower > 0f) {
                    JsonStore.of(c, STORE).put(KEY_RATE_BEFORE, Math.round(rate * 1000f));
                    ConfigManager.setTtsRate(c, slower);
                    setSlowed(c, true);
                }
            } else {
                float back = ReplyLanguage.restoreRate(slowed(c), rate, rateBefore(c));
                if (back > 0f) ConfigManager.setTtsRate(c, back);
                setSlowed(c, false);
            }
        } catch (RuntimeException ignored) {
            // the speed stays as it was
        }
    }

    /** The speed before simple mode slowed it (1.0 when not recorded, as older versions only ever slowed from normal). */
    public static float rateBefore(Context c) {
        long v = JsonStore.of(c, STORE).number(KEY_RATE_BEFORE, 1000);
        return v > 0 ? v / 1000f : 1.0f;
    }

    /** "Is this speed okay?" "No": back to the speed before simple mode slowed it. */
    public static void undoSlower(Context c) {
        try {
            if (slowed(c)) ConfigManager.setTtsRate(c, rateBefore(c));
            setSlowed(c, false);
        } catch (RuntimeException ignored) {
            // the speed stays
        }
    }

    /**
     * Keeps persona SIMPLE (features/persona, store "persona", key "mask", bit 4) the same as this switch, so "stop speaking simply"
     * also clears it from "what am I set up as". Written directly: Persona.set calls setSimple, so calling Persona here would loop.
     */
    private static void syncPersona(Context c, boolean on) {
        try {
            JsonStore p = JsonStore.of(c, "persona");
            long mask = p.number("mask", 0);
            long next = on ? (mask | 4) : (mask & ~4L);
            if (next != mask) p.put("mask", next);
        } catch (RuntimeException ignored) {
            // the persona note is secondary
        }
    }

    /** For tests and the pure routing check. */
    public static void setSimpleCacheForTest(boolean on) {
        simpleCache = on;
    }

    public static boolean slowed(Context c) {
        return JsonStore.of(c, STORE).flag(KEY_SLOWED, false);
    }

    public static void setSlowed(Context c, boolean on) {
        JsonStore.of(c, STORE).put(KEY_SLOWED, on);
    }
}
