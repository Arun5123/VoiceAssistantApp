package com.example.voiceassistant.features.briefing;

import android.Manifest;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;
import android.text.TextUtils;
import android.util.Log;

import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.voiceassistant.answers.Http;
import com.example.voiceassistant.utils.ConfigManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.Locale;

/** The opt-in 07:00 rain check: setting, alarm scheduling and the forecast lookup. */
public final class RainAlerts {
    private static final String TAG = "RainAlerts";
    private static final String PREFS = "feature_briefing";
    private static final String KEY_ON = "rain_alerts";
    private static final int REQUEST_CODE = 0x0B21E;
    /** Fallback when there is neither a location nor a home city: Chennai. */
    private static final double DEFAULT_LAT = 13.08;
    private static final double DEFAULT_LON = 80.27;

    private RainAlerts() {}

    public static boolean isEnabled(Context context) {
        return prefs(context).getBoolean(KEY_ON, false);
    }

    public static void setEnabled(Context context, boolean on) {
        prefs(context).edit().putBoolean(KEY_ON, on).apply();
        rescheduleAll(context);
    }

    /** Boot / app-start hook: alarms don't survive a reboot. */
    public static void rescheduleAll(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = pendingIntent(context);
        am.cancel(pi);
        if (!isEnabled(context)) return;
        // Inexact is fine for a morning heads-up and needs no exact-alarm grant.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, RainForecast.nextTrigger(ZonedDateTime.now()), pi);
    }

    private static PendingIntent pendingIntent(Context context) {
        Intent intent = new Intent(context, RainAlertReceiver.class);
        return PendingIntent.getBroadcast(context, REQUEST_CODE, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Blocking (network): the alert text when rain is likely later today, else null. */
    static String check(Context context, boolean tamil) {
        double[] where = coordinates(context);
        String json = Http.get(String.format(Locale.ROOT,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                        + "&hourly=precipitation_probability&forecast_days=1&timezone=auto", where[0], where[1]));
        if (json == null) return null;
        List<RainForecast.Hour> hours = RainForecast.parseHourly(json);
        int hour = RainForecast.firstRainyHour(hours, ZonedDateTime.now().getHour(), RainForecast.THRESHOLD);
        return hour < 0 ? null : RainForecast.message(hour, tamil);
    }

    /** Last known location, else the home city from Settings, else Chennai. */
    private static double[] coordinates(Context context) {
        Location location = lastKnownLocation(context);
        if (location != null) return new double[]{location.getLatitude(), location.getLongitude()};
        String city = ConfigManager.getHomeCity(context);
        if (city != null && !city.trim().isEmpty()) {
            try {
                String geo = Http.get("https://geocoding-api.open-meteo.com/v1/search?count=1&language=en&format=json&name="
                        + Http.enc(city.trim()));
                JSONArray results = geo == null ? null : new JSONObject(geo).optJSONArray("results");
                if (results != null && results.length() > 0) {
                    JSONObject r = results.getJSONObject(0);
                    return new double[]{r.getDouble("latitude"), r.getDouble("longitude")};
                }
            } catch (Exception e) {
                Log.w(TAG, "Geocoding the home city failed: " + e.getMessage());
            }
        }
        return new double[]{DEFAULT_LAT, DEFAULT_LON};
    }

    private static Location lastKnownLocation(Context context) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            return null;
        }
        LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return null;
        Location best = null;
        for (String provider : lm.getProviders(true)) {
            try {
                Location l = lm.getLastKnownLocation(provider);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            } catch (SecurityException ignored) {
            }
        }
        return best;
    }

    static boolean hasLocationOrCity(Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED || !TextUtils.isEmpty(trimmed(ConfigManager.getHomeCity(context)));
    }

    private static String trimmed(String s) {
        return s == null ? "" : s.trim();
    }

    /** POST_NOTIFICATIONS is a runtime permission only from Android 13; before that notifications are on by default. */
    static boolean canNotify(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
