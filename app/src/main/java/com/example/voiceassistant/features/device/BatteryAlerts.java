package com.example.voiceassistant.features.device;

import android.Manifest;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.BatteryManager;
import android.os.Build;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.example.voiceassistant.ApplicationClass;
import com.example.voiceassistant.R;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.DeviceControlHelper;

/**
 * "Battery is fully charged" / "battery is low" announcements. ACTION_BATTERY_CHANGED can't be
 * declared in the manifest, so the assistant service registers this receiver while it runs.
 */
public final class BatteryAlerts {
    private BatteryAlerts() {}

    private static final String TAG = "BatteryAlerts";
    static final String PREFS = "feature_device";
    private static final String KEY_ENABLED = "battery_alerts";
    private static final String KEY_FULL = "battery_full_said";
    private static final String KEY_LOW = "battery_low_said";
    private static final int NOTIFICATION_ID = 0x0D3B;

    private static BroadcastReceiver receiver;

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean isEnabled(Context context) {
        return prefs(context).getBoolean(KEY_ENABLED, true);
    }

    /** Voice toggle; also (un)registers right away when the service is running. */
    public static void setEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply();
        if (enabled && VoiceAssistantService.isRunning()) registerBatteryAlerts(context);
        if (!enabled) unregisterBatteryAlerts(context);
    }

    /** Service-start hook. Safe to call repeatedly. */
    public static synchronized void registerBatteryAlerts(Context context) {
        if (receiver != null || !isEnabled(context)) return;
        Context app = context.getApplicationContext();
        receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                onBattery(ctx, intent);
            }
        };
        try {
            // A system broadcast: RECEIVER_NOT_EXPORTED is still delivered for it.
            ContextCompat.registerReceiver(app, receiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                    ContextCompat.RECEIVER_NOT_EXPORTED);
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't register battery receiver", e);
            receiver = null;
        }
    }

    /** Service-stop hook. */
    public static synchronized void unregisterBatteryAlerts(Context context) {
        if (receiver == null) return;
        try {
            context.getApplicationContext().unregisterReceiver(receiver);
        } catch (RuntimeException ignored) {
            // Already gone with the process.
        }
        receiver = null;
    }

    private static void onBattery(Context context, Intent intent) {
        if (!isEnabled(context)) return;
        int pct = BatteryAlertLogic.percent(intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1),
                intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1));
        boolean plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        SharedPreferences p = prefs(context);
        BatteryAlertLogic.Decision d = BatteryAlertLogic.evaluate(pct, plugged,
                p.getBoolean(KEY_FULL, false), p.getBoolean(KEY_LOW, false));
        p.edit().putBoolean(KEY_FULL, d.fullAnnounced).putBoolean(KEY_LOW, d.lowAnnounced).apply();
        if (d.alert == BatteryAlertLogic.Alert.NONE) return;

        boolean tamil = ConfigManager.isTamilReplies(context);
        String text = d.alert == BatteryAlertLogic.Alert.FULL
                ? (tamil ? "பேட்டரி முழுமையாக சார்ஜ் ஆகிவிட்டது. சார்ஜரை எடுத்துவிடலாம்."
                        : "Battery is fully charged, you can unplug it.")
                : (tamil ? "பேட்டரி குறைவாக உள்ளது, " + pct + " சதவீதம் தான். சார்ஜ் போடுங்கள்."
                        : "Battery is low, " + pct + " percent. Please plug in the charger.");
        notify(context, text);
        // Don't talk over a phone call; the notification is enough then.
        if (!DeviceControlHelper.isInCall(context)) VoiceAssistantService.announce(text);
    }

    private static void notify(Context context, String text) {
        // POST_NOTIFICATIONS is a runtime permission only from Android 13; before that it reads as denied.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm == null) return;
        try {
            nm.notify(NOTIFICATION_ID, new NotificationCompat.Builder(context, ApplicationClass.CHANNEL_ALERTS)
                .setSmallIcon(R.drawable.ic_mic)
                .setContentTitle("Battery")
                .setContentText(text)
                .setAutoCancel(true)
                .build());
        } catch (RuntimeException e) {
            Log.w(TAG, "Battery notification failed", e);
        }
    }
}
