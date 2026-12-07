package com.example.voiceassistant.features.health;

import android.Manifest;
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
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.ConfigManager;

import java.time.LocalDateTime;

/**
 * Water, eye-break and bedtime nudges, the 00:05 step-counter snapshot, and the coach: wind-down
 * (asks about Do Not Disturb), the 8:35 late-night check, the 6:50 PM step nudge / Sunday summary
 * and the 6:30 AM Do-Not-Disturb off.
 */
public class HealthAlarmReceiver extends BroadcastReceiver {
    private static final int NOTE_WATER = 0x4EB1;
    private static final int NOTE_EYES = 0x4EB2;
    private static final int NOTE_BEDTIME = 0x4EB3;
    private static final int NOTE_WIND = 0x4EB4;
    private static final int NOTE_STEPS = 0x4EB5;

    @Override
    public void onReceive(Context context, Intent intent) {
        Context ctx = context.getApplicationContext();
        String action = intent.getAction();
        if (action == null) return;
        boolean tamil = ConfigManager.isTamilReplies(ctx);
        LocalDateTime now = LocalDateTime.now();
        switch (action) {
            case HealthAlarms.ACTION_WATER: {
                if (!HealthStore.waterRemindersOn(ctx)) return;
                HealthAlarms.scheduleWater(ctx, now);
                if (!HealthSchedule.inWaterWindow(now.toLocalTime())) return; // a late alarm after 9 PM
                int had = HealthStore.waterToday(ctx);
                // Ask, like a person would; only announce when Jarvis can't hold a conversation now.
                if (HealthCoach.askAboutWater(ctx)) break;
                String text = tamil
                        ? "தண்ணீர் குடிக்கும் நேரம். இன்று இதுவரை " + HealthText.glasses(had, true) + ", இலக்கு 8."
                        : "Time for a glass of water. You've had " + HealthText.glasses(had, false) + " of 8 today.";
                nudge(ctx, NOTE_WATER, tamil ? "தண்ணீர் நினைவூட்டல்" : "Drink water", text);
                break;
            }
            case HealthAlarms.ACTION_EYES: {
                if (HealthStore.eyesUntil(ctx) <= 0) return;
                boolean more = HealthAlarms.scheduleEyes(ctx, now);
                if (HealthCoach.offerEyeBreak(!more)) break;
                String text = tamil
                        ? "கண் ஓய்வு நேரம்: 20 அடி தொலைவில் உள்ள ஒன்றை 20 நொடிகள் பாருங்கள்."
                        : "Eye break: look at something about 20 feet away for 20 seconds.";
                if (!more) text += tamil ? " இதுவே கடைசி கண் ஓய்வு நினைவூட்டல்." : " That was the last eye break reminder.";
                nudge(ctx, NOTE_EYES, tamil ? "கண் ஓய்வு" : "Eye break", text);
                break;
            }
            case HealthAlarms.ACTION_BEDTIME: {
                if (!HealthStore.bedtimeOn(ctx)) return;
                HealthAlarms.scheduleBedtime(ctx, now.plusMinutes(1));
                int[] t = HealthStore.bedtime(ctx);
                String text = tamil
                        ? HealthText.clock(t[0], t[1], true) + " ஆகிவிட்டது. போனை வைத்துவிட்டு தூங்கும் நேரம். இனிய இரவு!"
                        : "It's " + HealthText.clock(t[0], t[1], false) + ". Time to put the phone away and get some sleep. Good night!";
                nudge(ctx, NOTE_BEDTIME, tamil ? "தூங்கும் நேரம்" : "Bedtime", text);
                break;
            }
            case HealthAlarms.ACTION_WIND: {
                if (!HealthStore.windDownOn(ctx)) return;
                HealthAlarms.scheduleWindDown(ctx, now.plusMinutes(1));
                if (SleepCoach.windDownNow(ctx)) break;
                int[] t = HealthStore.windDown(ctx);
                String text = tamil
                        ? HealthText.clock(t[0], t[1], true) + " ஆகிவிட்டது. போனை வைத்துவிட்டு ஓய்வெடுக்கும் நேரம்."
                        : "It's " + HealthText.clock(t[0], t[1], false) + ". Time to put the phone down and start winding down.";
                nudge(ctx, NOTE_WIND, tamil ? "ஓய்வெடுக்கும் நேரம்" : "Wind down", text);
                break;
            }
            case HealthAlarms.ACTION_SLEEP_CHECK: {
                HealthAlarms.scheduleSleepCheck(ctx, now.plusMinutes(1));
                PendingResult result = goAsync();
                new Thread(() -> {
                    try {
                        SleepCoach.morningCheck(ctx);
                    } finally {
                        result.finish();
                    }
                }, "sleep-check").start();
                break;
            }
            case HealthAlarms.ACTION_STEP_NUDGE: {
                HealthAlarms.scheduleStepNudge(ctx, now.plusMinutes(1));
                int goal = HealthStore.stepGoal(ctx);
                if (goal <= 0 || !HealthStore.stepNudgesOn(ctx)) return;
                PendingResult result = goAsync();
                StepSensor.read(ctx, ledger -> {
                    try {
                        if (ledger != null) StepNudge.evening(ctx, ledger, goal, now.getDayOfWeek() == java.time.DayOfWeek.SUNDAY,
                                (title, text) -> nudge(ctx, NOTE_STEPS, title, text));
                    } finally {
                        result.finish();
                    }
                });
                break;
            }
            case HealthAlarms.ACTION_DND_OFF:
                SleepCoach.morningDndOff(ctx);
                break;
            case HealthAlarms.ACTION_STEPS: {
                HealthAlarms.scheduleSteps(ctx, now.plusMinutes(1));
                PendingResult result = goAsync();
                StepSensor.snapshot(ctx, result::finish);
                break;
            }
            default:
                break;
        }
    }

    private static void nudge(Context ctx, int id, String title, String text) {
        VoiceAssistantService.State state = VoiceAssistantService.getState();
        // Don't talk over a conversation in progress; the notification still arrives.
        if (state == VoiceAssistantService.State.WAKE || state == VoiceAssistantService.State.IDLE) {
            VoiceAssistantService.announce(text);
        }
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        PendingIntent open = PendingIntent.getActivity(ctx, id,
                new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE);
        NotificationManagerCompat.from(ctx).notify(id, new NotificationCompat.Builder(ctx, ApplicationClass.CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_mic)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build());
    }
}
