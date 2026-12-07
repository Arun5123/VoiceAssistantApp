package com.example.voiceassistant.features.safety;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Emergency contacts, SOS template and the find-my-phone on/off switch (SharedPreferences "feature_safety"). The
 * find-my-phone code itself is in {@link FindPhoneStore} ("feature_findphone", never backed up).
 */
public final class SafetyStore {
    public static final String PREFS = "feature_safety";
    public static final int MAX_CONTACTS = 3;
    private static final String KEY_CONTACTS = "contacts";
    private static final String KEY_TEMPLATE = "template";
    private static final String KEY_SMS_ON = "sms_commands";

    private SafetyStore() {}

    public static final class EmergencyContact {
        public final String name;
        public final String number;

        public EmergencyContact(String name, String number) {
            this.name = name;
            this.number = number;
        }
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static List<EmergencyContact> contacts(Context ctx) {
        List<EmergencyContact> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs(ctx).getString(KEY_CONTACTS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                String number = o.optString("number", "");
                if (!number.isEmpty()) out.add(new EmergencyContact(o.optString("name", number), number));
            }
        } catch (Exception ignored) {
            // Corrupt prefs: behave as if no contacts were saved.
        }
        return out;
    }

    private static void save(Context ctx, List<EmergencyContact> list) {
        JSONArray arr = new JSONArray();
        try {
            for (EmergencyContact c : list) arr.put(new JSONObject().put("name", c.name).put("number", c.number));
        } catch (Exception ignored) {
        }
        prefs(ctx).edit().putString(KEY_CONTACTS, arr.toString()).apply();
    }

    /** Returns an error message, or null when added. */
    public static String addContact(Context ctx, String name, String number) {
        List<EmergencyContact> list = contacts(ctx);
        if (list.size() >= MAX_CONTACTS) return "You can add up to " + MAX_CONTACTS + " emergency contacts.";
        String clean = SafetyText.cleanNumber(number);
        if (clean.isEmpty()) return "That contact has no phone number.";
        for (EmergencyContact c : list) {
            if (SafetyText.sameNumber(c.number, clean)) return c.name + " is already an emergency contact.";
        }
        String n = name == null || name.trim().isEmpty() ? clean : name.trim();
        list.add(new EmergencyContact(n, clean));
        save(ctx, list);
        return null;
    }

    public static void removeContact(Context ctx, int index) {
        List<EmergencyContact> list = contacts(ctx);
        if (index >= 0 && index < list.size()) {
            list.remove(index);
            save(ctx, list);
        }
    }

    public static String template(Context ctx) {
        return prefs(ctx).getString(KEY_TEMPLATE, SafetyText.DEFAULT_TEMPLATE);
    }

    public static void setTemplate(Context ctx, String template) {
        String t = template == null || template.trim().isEmpty() ? SafetyText.DEFAULT_TEMPLATE : template.trim();
        prefs(ctx).edit().putString(KEY_TEMPLATE, t).apply();
    }

    /** The find-my-phone code lives in its own file that stays out of every backup ({@link FindPhoneStore}). */
    public static String code(Context ctx) {
        return FindPhoneStore.code(ctx);
    }

    public static void setCode(Context ctx, String code) {
        FindPhoneStore.setCode(ctx, code);
    }

    public static boolean smsCommandsOn(Context ctx) {
        return prefs(ctx).getBoolean(KEY_SMS_ON, false);
    }

    public static void setSmsCommandsOn(Context ctx, boolean on) {
        prefs(ctx).edit().putBoolean(KEY_SMS_ON, on).apply();
    }
}
