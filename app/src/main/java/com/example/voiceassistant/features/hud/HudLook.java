package com.example.voiceassistant.features.hud;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.concurrent.CopyOnWriteArrayList;

/** The "Look" setting: Technical HUD (default) or Friendly buddy (the particle mascot). */
public final class HudLook {
    private static final String PREFS = "hud";
    private static final String KEY = "look";
    private static final CopyOnWriteArrayList<Runnable> LISTENERS = new CopyOnWriteArrayList<>();

    private HudLook() {}

    public static boolean isHud(Context c) {
        try {
            return !"buddy".equals(c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "hud"));
        } catch (RuntimeException e) {
            return true;
        }
    }

    public static void set(Context c, boolean hud) {
        try {
            SharedPreferences p = c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            p.edit().putString(KEY, hud ? "hud" : "buddy").apply();
        } catch (RuntimeException e) {
            Log.w("HudLook", "look not saved: " + e.getMessage());
        }
        Handler h = new Handler(Looper.getMainLooper());
        for (Runnable r : LISTENERS) h.post(r);
    }

    /** Called on the main thread after the look changes (the bubble swaps live). */
    public static void addListener(Runnable r) {
        if (r != null && !LISTENERS.contains(r)) LISTENERS.add(r);
    }

    public static void removeListener(Runnable r) {
        LISTENERS.remove(r);
    }

    public static String label(boolean hud, boolean tamil) {
        if (hud) return tamil ? "தோற்றம்: தொழில்நுட்ப HUD" : "Look: Technical HUD";
        return tamil ? "தோற்றம்: நட்பு நண்பன்" : "Look: Friendly buddy";
    }
}
