package com.example.voiceassistant.features.routines;

import android.Manifest;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.voiceassistant.ApplicationClass;
import com.example.voiceassistant.R;
import com.example.voiceassistant.activities.MainActivity;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.DeviceControlHelper;

import java.util.TimeZone;

/** Rings recurring reminders (notification + speech, then books the next one), snoozes, hourly chimes. */
public class RoutineReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (action == null) return;
        int id = intent.getIntExtra(RoutineScheduler.EXTRA_ID, 0);
        switch (action) {
            case RoutineScheduler.ACTION_FIRE: {
                RoutineStore.Entry e = RoutineStore.get(context, id);
                if (e == null) return;   // cancelled meanwhile
                try {
                    ring(context, id, e.text, e.textTamil, e.recurrence);
                } catch (RuntimeException ex) {
                    Log.e("RoutineReceiver", "Ring failed", ex);
                } finally {
                    // Book the next one even if this ring failed, so the routine never silently stops.
                    RoutineScheduler.scheduleNext(context, id);
                }
                break;
            }
            case RoutineScheduler.ACTION_SNOOZE:
                NotificationManagerCompat.from(context).cancel(id);
                RoutineScheduler.snooze(context, id, intent.getStringExtra(RoutineScheduler.EXTRA_TEXT),
                        intent.getStringExtra(RoutineScheduler.EXTRA_TEXT_TA));
                break;
            case RoutineScheduler.ACTION_SNOOZED:
                if (RoutineStore.get(context, id) == null) return;   // cancelled while snoozed
                try {
                    ring(context, id, intent.getStringExtra(RoutineScheduler.EXTRA_TEXT),
                            intent.getStringExtra(RoutineScheduler.EXTRA_TEXT_TA), null);
                } catch (RuntimeException ex) {
                    Log.e("RoutineReceiver", "Snoozed ring failed", ex);
                }
                break;
            case RoutineScheduler.ACTION_HOURLY:
                hourly(context);
                break;
            default:
                break;
        }
    }

    private static void ring(Context context, int id, String text, String textTamil, Recurrence r) {
        if (text == null || text.isEmpty()) text = "Reminder";
        boolean tamil = ConfigManager.isTamil(context);
        String shown = tamil && textTamil != null && !textTamil.isEmpty()
                ? textTamil : ReminderCommands.capitalize(RecurrenceParser.forSpeech(text));

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) {
            PendingIntent open = PendingIntent.getActivity(context, id,
                    new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE);
            Intent snooze = new Intent(context, RoutineReceiver.class)
                    .setAction(RoutineScheduler.ACTION_SNOOZE)
                    .putExtra(RoutineScheduler.EXTRA_ID, id)
                    .putExtra(RoutineScheduler.EXTRA_TEXT, text)
                    .putExtra(RoutineScheduler.EXTRA_TEXT_TA, textTamil);
            PendingIntent snoozePi = PendingIntent.getBroadcast(context, id, snooze,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            NotificationCompat.Builder b = new NotificationCompat.Builder(context, ApplicationClass.CHANNEL_REMINDERS)
                    .setSmallIcon(R.drawable.ic_mic)
                    .setContentTitle(tamil ? "நினைவூட்டல்" : "Reminder")
                    .setContentText(shown)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(shown))
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .addAction(0, tamil ? "10 நிமிடம் கழித்து" : "Snooze 10 min", snoozePi);
            if (r != null) {
                b.setSubText(ReminderCommands.capitalize(tamil ? r.describeTamil() : r.describe()));
            }
            NotificationManagerCompat.from(context).notify(id, b.build());
        }

        // Spoken too when the assistant is running (announce is a no-op otherwise).
        VoiceAssistantService.announce(tamil ? "நினைவூட்டல்: " + shown : "A reminder: " + shown + ".");
    }

    private static void hourly(Context context) {
        if (!RoutineStore.isHourlyOn(context)) return;
        int hour = ReminderCommands.announcedHour(System.currentTimeMillis(), /* the chime is a real alarm: real hour */ TimeZone.getDefault());
        if (ReminderCommands.isAnnouncedHour(hour) && VoiceAssistantService.isRunning()
                && !DeviceControlHelper.isInCall(context)) {
            VoiceAssistantService.announce(ReminderCommands.hourlySpeech(hour, ConfigManager.isTamil(context)));
        }
        RoutineScheduler.scheduleHourly(context);
    }
}
