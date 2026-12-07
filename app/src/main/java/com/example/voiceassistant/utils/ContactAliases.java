package com.example.voiceassistant.utils;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Nicknames for contacts ("Amma" -> "Lakshmi Kumar"), used when calling or messaging by name. */
public final class ContactAliases {
    private static final String PREFS = "ContactAliases";

    private ContactAliases() {}

    public static void set(Context context, String alias, String contactName) {
        prefs(context).edit().putString(key(alias), contactName.trim()).apply();
    }

    public static void remove(Context context, String alias) {
        prefs(context).edit().remove(key(alias)).apply();
    }

    /** The contact name for this nickname, or null when it isn't one. */
    public static String resolve(Context context, String spokenName) {
        if (spokenName == null) return null;
        String k = key(spokenName.replaceAll("(?i)^(my|en|என்|என்னுடைய)\\s+", ""));
        return prefs(context).getString(k, null);
    }

    public static Map<String, String> all(Context context) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Map.Entry<String, ?> e : prefs(context).getAll().entrySet()) out.put(e.getKey(), String.valueOf(e.getValue()));
        return out;
    }

    private static String key(String alias) {
        return alias.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
