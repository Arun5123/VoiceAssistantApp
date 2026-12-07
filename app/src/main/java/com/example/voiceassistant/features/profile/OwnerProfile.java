package com.example.voiceassistant.features.profile;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.utils.ConfigManager;

/**
 * What Jarvis knows about its owner: name (from Settings), mobile number, email, home address,
 * birthday, blood group, email signature and any other "remember my ..." detail. Stored on the
 * phone only (JsonStore "profile", included in backups).
 *
 * <p>Contract for other features (batch 7): {@link #name}, {@link #mobile}, {@link #email},
 * {@link #signature}, {@link #get}, {@link #set}. The profile agent owns and extends this class
 * but keeps these signatures.
 */
public final class OwnerProfile {
    private OwnerProfile() {}

    /** The owner's name: lives in Settings ({@link #name}), not in the profile store. */
    public static final String NAME = "name";
    public static final String MOBILE = "mobile";
    public static final String EMAIL = "email";
    public static final String ADDRESS = "address";
    public static final String BIRTHDAY = "birthday";
    public static final String BLOOD_GROUP = "blood_group";
    public static final String SIGNATURE = "signature";

    private static JsonStore store(Context context) {
        return JsonStore.of(context, "profile");
    }

    /** The owner's name from Settings, or "". */
    public static String name(Context context) {
        String n = ConfigManager.getOwnerName(context);
        return n == null ? "" : n.trim();
    }

    /** A saved detail ("" when unknown). */
    public static String get(Context context, String key) {
        String v = store(context).object("fields").optString(key, "");
        return v == null ? "" : v.trim();
    }

    /** Saves a detail; an empty value forgets it. */
    public static void set(Context context, String key, String value) {
        // Batch 12 (OutboundGuard): the owner's own number and email never leave the phone in a web request.
        if ((MOBILE.equals(key) || EMAIL.equals(key)) && value != null) com.example.voiceassistant.utils.Secrets.addPrivate(value);
        JsonStore s = store(context);
        org.json.JSONObject o = s.object("fields");
        try {
            if (value == null || value.trim().isEmpty()) o.remove(key);
            else o.put(key, value.trim());
        } catch (org.json.JSONException ignored) {
            // keys are plain strings
        }
        s.put("fields", o);
    }

    /** The owner's mobile number as saved, e.g. "98765 43210" ("" when unknown). */
    public static String mobile(Context context) {
        return get(context, MOBILE);
    }

    /**
     * The SIM's own number ("98765 43210"), only when READ_PHONE_NUMBERS is already granted; null
     * otherwise or when the SIM doesn't know it. Never asks for the permission.
     */
    public static String simNumber(Context context) {
        return OwnNumber.fromSim(context);
    }

    /** All saved profile fields (key -> value), in the order they are spoken. */
    public static java.util.Map<String, String> fields(Context context) {
        java.util.Map<String, String> out = new java.util.LinkedHashMap<>();
        for (String key : ProfileText.FIELDS) {
            String v = get(context, key);
            if (!v.isEmpty()) out.put(key, v);
        }
        return out;
    }

    public static String email(Context context) {
        return get(context, EMAIL);
    }

    /**
     * Batch 12 (OutboundGuard, NEEDS-guard 4): at app start, registers the owner's saved mobile number, email and the
     * SIM's own number as private, so no web request can carry them and debug logs scrub them. Off the main thread.
     */
    public static void registerPrivateAsync(Context context) {
        Context app = context.getApplicationContext();
        new Thread(() -> {
            try {
                com.example.voiceassistant.utils.Secrets.addPrivate(mobile(app));
                com.example.voiceassistant.utils.Secrets.addPrivate(email(app));
                com.example.voiceassistant.utils.Secrets.addPrivate(simNumber(app));
            } catch (RuntimeException e) {
                android.util.Log.w("OwnerProfile", "Couldn't register the private values: " + e.getClass().getSimpleName());
            }
        }, "owner-private").start();
    }

    /**
     * The email sign-off, ready to append under the body: the saved signature, or
     * "Best regards,\n<name>" (plus the mobile number when known).
     */
    public static String signature(Context context) {
        String saved = get(context, SIGNATURE);
        if (!saved.isEmpty()) return saved;
        StringBuilder sb = new StringBuilder("Best regards,");
        String n = name(context);
        if (!n.isEmpty()) sb.append('\n').append(n);
        String m = mobile(context);
        if (!m.isEmpty()) sb.append('\n').append(m);
        return sb.toString();
    }
}
