package com.example.voiceassistant.features.persona;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.easy.EasyStore;

/**
 * Who Jarvis is mostly talking to. Several can be on at once. A tiny public API for the other features:
 * <pre>
 *   if (Persona.has(ctx, Persona.TRADER)) { ... }
 * </pre>
 * SIMPLE is kept in step with easy mode: switching it on or off here calls {@link EasyStore#setSimple}, and
 * {@link #has} also answers true when the user said "speak simply" to the easy feature.
 */
public final class Persona {
    private Persona() {}

    public static final int DEVELOPER = 1, TRADER = 2, SIMPLE = 4;

    private static final String STORE = "persona";
    private static final String KEY_MASK = "mask", KEY_TOURED = "toured", KEY_OFFERED = "offered";

    public static boolean has(Context ctx, int persona) {
        try {
            if ((mask(ctx) & persona) != 0) return true;
            return persona == SIMPLE && EasyStore.isSimple(ctx);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** The personas that are on, as an OR of the constants. */
    public static int mask(Context ctx) {
        return (int) JsonStore.of(ctx, STORE).number(KEY_MASK, 0);
    }

    public static void set(Context ctx, int persona, boolean on) {
        int m = mask(ctx);
        m = on ? m | persona : m & ~persona;
        JsonStore.of(ctx, STORE).put(KEY_MASK, (long) m);
        if ((persona & SIMPLE) != 0) EasyStore.setSimple(ctx, on);
    }

    public static void setAll(Context ctx, int mask) {
        for (int p : new int[] {DEVELOPER, TRADER, SIMPLE}) set(ctx, p, (mask & p) != 0);
    }

    public static boolean toured(Context ctx) {
        return JsonStore.of(ctx, STORE).flag(KEY_TOURED, false);
    }

    public static void setToured(Context ctx) {
        JsonStore.of(ctx, STORE).put(KEY_TOURED, true);
    }

    /** True once the tour has been offered (so it is offered only once). */
    public static boolean tourOffered(Context ctx) {
        return JsonStore.of(ctx, STORE).flag(KEY_OFFERED, false);
    }

    public static void setTourOffered(Context ctx) {
        JsonStore.of(ctx, STORE).put(KEY_OFFERED, true);
    }

    public static String name(int persona, boolean tamil) {
        switch (persona) {
            case DEVELOPER: return tamil ? "டெவலப்பர்" : "developer";
            case TRADER: return tamil ? "டிரேடர்" : "trader";
            default: return tamil ? "எளிய முறை" : "simple mode";
        }
    }
}
