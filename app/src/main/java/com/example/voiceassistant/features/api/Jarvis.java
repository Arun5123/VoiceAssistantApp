package com.example.voiceassistant.features.api;

import android.Manifest;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.voiceassistant.ApplicationClass;
import com.example.voiceassistant.R;
import com.example.voiceassistant.activities.MainActivity;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.ai.LocalAi;
import com.example.voiceassistant.services.AssistantAccessibilityService;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.Conversation;

import java.util.Calendar;
import java.util.List;
import java.util.function.Consumer;

/**
 * The developer API for feature packages: everything a feature needs from Jarvis's core without
 * touching core classes. Features call only this (plus {@link Conversation}, {@link JsonStore} and
 * {@link com.example.voiceassistant.features.Feature}).
 *
 * <ul>
 *   <li>Talking: {@link #converse} starts a conversation Jarvis begins itself (only while idle),
 *       {@link #announce} speaks one line, {@link #notify} posts a notification.</li>
 *   <li>Time: {@link #scheduleAt} / {@link #scheduleDaily} wake a feature's BroadcastReceiver.</li>
 *   <li>The user: {@link #ownerName}, {@link #tamil}.</li>
 *   <li>The phone: {@link #unreadNotifications}, {@link #screenText}.</li>
 *   <li>Brains: {@link #ai} asks the on-device language model (null when it isn't installed).</li>
 * </ul>
 */
public final class Jarvis {
    private Jarvis() {}

    // ------------------------------------------------------------------ talking

    /** Starts a conversation Jarvis begins itself, only while it's resting. False when it can't talk now. */
    public static boolean converse(Consumer<Conversation> flow) {
        return VoiceAssistantService.converseWhenIdle(flow);
    }

    /** Speaks one line if the assistant is running (main thread is handled for you). */
    public static void announce(String text) {
        MainThread.get().post(() -> VoiceAssistantService.announce(text));
    }

    /** Posts a reminder-style notification that opens Jarvis; quietly skipped without permission. */
    public static void notify(Context context, int id, String title, String text) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        PendingIntent open = PendingIntent.getActivity(context, id,
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE);
        try {
            NotificationManagerCompat.from(context).notify(id, new NotificationCompat.Builder(context, ApplicationClass.CHANNEL_REMINDERS)
                    .setSmallIcon(R.drawable.ic_mic)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build());
        } catch (SecurityException ignored) {
            // permission revoked meanwhile
        }
    }

    // ------------------------------------------------------------------ time

    /**
     * Wakes {@code receiver} at {@code atMillis} (inexact by up to a few minutes in Doze). Use a
     * unique {@code requestCode} per feature; scheduling again replaces the earlier alarm.
     */
    public static void scheduleAt(Context context, Class<? extends BroadcastReceiver> receiver, int requestCode,
                                  long atMillis, Intent extras) {
        AlarmManager am = context.getSystemService(AlarmManager.class);
        if (am == null) return;
        Intent i = new Intent(context, receiver);
        if (extras != null) i.putExtras(extras);
        PendingIntent pi = PendingIntent.getBroadcast(context, requestCode, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi);
    }

    /**
     * Wakes {@code receiver} at the next {@code hour}:{@code minute}; call again from the receiver for the day after.
     * Batch 12: "now" is {@link com.example.voiceassistant.utils.JarvisClock} (the system clock in release; the debug
     * build's QA fake clock while one is set), like the schedulers that call this; see {@link #nextDailyReal}.
     */
    public static void scheduleDaily(Context context, Class<? extends BroadcastReceiver> receiver, int requestCode,
                                     int hour, int minute) {
        scheduleAt(context, receiver, requestCode, nextDailyReal(hour, minute), null);
    }

    /**
     * The real epoch millis of the next {@code hour}:{@code minute} on {@link com.example.voiceassistant.utils.JarvisClock}.
     * While a debug fake time is set this is the real moment at which the fake clock will show that time (AlarmManager
     * runs on the real clock), so a test window never pushes a real alarm days ahead; DebugQa books every alarm again
     * when the fake time ends.
     */
    public static long nextDailyReal(int hour, int minute) {
        Calendar at = com.example.voiceassistant.utils.JarvisClock.calendar();
        at.set(Calendar.HOUR_OF_DAY, hour);
        at.set(Calendar.MINUTE, minute);
        at.set(Calendar.SECOND, 0);
        at.set(Calendar.MILLISECOND, 0);
        if (at.getTimeInMillis() <= com.example.voiceassistant.utils.JarvisClock.millis()) at.add(Calendar.DAY_OF_MONTH, 1);
        return com.example.voiceassistant.utils.JarvisClock.toReal(at.getTimeInMillis());
    }

    public static void cancel(Context context, Class<? extends BroadcastReceiver> receiver, int requestCode) {
        AlarmManager am = context.getSystemService(AlarmManager.class);
        PendingIntent pi = PendingIntent.getBroadcast(context, requestCode, new Intent(context, receiver),
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (am != null && pi != null) am.cancel(pi);
    }

    // ------------------------------------------------------------------ the user

    /** The name from Settings, or "" (address the user by it, never "sir"). */
    public static String ownerName(Context context) {
        return ConfigManager.getOwnerName(context).trim();
    }

    /** Whether replies should be in Tamil (Conversation.tamil() inside a conversation). */
    public static boolean tamil(Context context) {
        return ConfigManager.isTamilReplies(context);
    }

    // ------------------------------------------------------------------ the phone

    /** Unread notifications the reader has seen (empty without notification access). */
    public static List<NotificationReaderService.Item> unreadNotifications(Context context) {
        return NotificationReaderService.isEnabled(context) ? NotificationReaderService.unread() : java.util.Collections.emptyList();
    }

    /** The text of the app in front, top to bottom; null without accessibility access or text. */
    public static List<String> screenText(Context context) {
        return AssistantAccessibilityService.screenText(context.getPackageName());
    }

    // ------------------------------------------------------------------ brains

    /** The on-device model's answer (seconds; background thread only), or null when it isn't installed. */
    public static String ai(Context context, String system, String prompt) {
        return LocalAi.generate(context, system, prompt);
    }
}
