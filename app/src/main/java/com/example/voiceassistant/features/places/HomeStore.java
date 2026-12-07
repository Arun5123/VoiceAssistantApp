package com.example.voiceassistant.features.places;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.voiceassistant.utils.ConfigManager;

/** The user's home address for "take me home" (falls back to the home city from Settings). */
final class HomeStore {
    private static final String PREFS = "feature_places";
    private static final String KEY_HOME = "home";

    private HomeStore() {}

    /** The saved home address, else the home city, else "". */
    static String home(Context context) {
        String home = prefs(context).getString(KEY_HOME, "");
        if (home != null && !home.trim().isEmpty()) return home.trim();
        String city = ConfigManager.getHomeCity(context);
        return city == null ? "" : city.trim();
    }

    static void setHome(Context context, String address) {
        prefs(context).edit().putString(KEY_HOME, address == null ? "" : address.trim()).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
