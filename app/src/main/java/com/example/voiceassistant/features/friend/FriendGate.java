package com.example.voiceassistant.features.friend;

import com.example.voiceassistant.utils.JarvisClock;
import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.PowerManager;

import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.autoreply.AutoReply;
import com.example.voiceassistant.features.timetools.FocusScheduler;
import com.example.voiceassistant.utils.DeviceControlHelper;

import java.util.Calendar;

/** Reads the phone's busy states into {@link GateRules}: when Jarvis starts a conversation on its own it asks here first. */
public final class FriendGate {
    private FriendGate() {}

    /**
     * Why Jarvis should not speak up now ("driving", "busy", "focus", "call", "dnd", "auto-reply", "night"), or null when it is fine.
     * {@code nightOk}: for the late-night nudge itself.
     */
    public static String blocker(Context context, boolean nightOk) {
        GateRules.State s = new GateRules.State();
        long now = JarvisClock.millis();
        s.hour = JarvisClock.calendar().get(Calendar.HOUR_OF_DAY);
        try {
            s.inCall = DeviceControlHelper.isInCall(context);
        } catch (RuntimeException ignored) {
            // treat as free
        }
        try {
            // features.comms driving / busy mode: stored as "mode\tdriving\n...until\t<millis>"
            SharedPreferences p = context.getSharedPreferences("feature_comms", Context.MODE_PRIVATE);
            String st = p.getString("mode_state", "");
            if (st != null && !st.isEmpty()) {
                long until = 0;
                String mode = "";
                for (String line : st.split("\n")) {
                    if (line.startsWith("mode\t")) mode = line.substring(5).trim();
                    else if (line.startsWith("until\t")) until = parseLong(line.substring(6).trim());
                }
                if (until > now) {
                    if (mode.equals("driving")) s.driving = true;
                    else if (!mode.isEmpty()) s.busy = true;
                }
            }
        } catch (RuntimeException ignored) {
            // treat as free
        }
        try {
            JsonStore f = JsonStore.of(context, "focusfilter");
            s.focus = f.flag("focus_on", false) && f.number("focus_until", 0) > now;
            if (!s.focus) s.focus = FocusScheduler.load(context) != null;
        } catch (RuntimeException ignored) {
            // treat as free
        }
        try {
            s.autoReply = AutoReply.isActive(context);
        } catch (RuntimeException ignored) {
            // treat as free
        }
        try {
            NotificationManager nm = context.getSystemService(NotificationManager.class);
            int filter = nm == null ? NotificationManager.INTERRUPTION_FILTER_ALL : nm.getCurrentInterruptionFilter();
            s.dnd = filter == NotificationManager.INTERRUPTION_FILTER_NONE || filter == NotificationManager.INTERRUPTION_FILTER_ALARMS
                    || filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY;
        } catch (RuntimeException ignored) {
            // treat as free
        }
        return GateRules.blocker(s, nightOk);
    }

    /** True when the screen is on (the user is holding the phone). */
    static boolean screenOn(Context context) {
        PowerManager pm = context.getSystemService(PowerManager.class);
        return pm != null && pm.isInteractive();
    }

    private static long parseLong(String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
