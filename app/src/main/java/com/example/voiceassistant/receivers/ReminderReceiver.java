package com.example.voiceassistant.receivers;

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
import com.example.voiceassistant.utils.ReminderScheduler;

public class ReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        int id = intent.getIntExtra(ReminderScheduler.EXTRA_ID, 0);
        String text = intent.getStringExtra(ReminderScheduler.EXTRA_TEXT);
        if (text == null) text = context.getString(R.string.reminder_default_text);
        ReminderScheduler.remove(context, id);

        PendingIntent open = PendingIntent.getActivity(context, id,
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE);
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) {
            NotificationManagerCompat.from(context).notify(id, new NotificationCompat.Builder(
                    context, ApplicationClass.CHANNEL_REMINDERS)
                    .setSmallIcon(R.drawable.ic_mic)
                    .setContentTitle(context.getString(R.string.reminder_title))
                    .setContentText(text)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build());
        }

        // Talk about it, like a person would: done, or remind again later?
        String task = text;
        Context app = context.getApplicationContext();
        boolean asked = VoiceAssistantService.converseWhenIdle(c -> askDone(c, app, task));
        if (!asked) {
            String spoken = ConfigManager.isTamil(context) ? "நினைவூட்டல்: " + text : "Reminder: " + text;
            VoiceAssistantService.announce(spoken);
        }
    }

    private static final java.util.regex.Pattern SNOOZE = com.example.voiceassistant.utils.TextMatcher.keywords(
            "later", "again", "snooze", "remind me", "in 10 minutes", "not yet", "after some time", "பிறகு", "மீண்டும்");
    private static final java.util.regex.Pattern DONE = com.example.voiceassistant.utils.TextMatcher.keywords(
            "done", "did it", "finished", "completed", "already", "yes", "ok", "okay", "got it", "முடிந்தது", "செய்தேன்");

    /** "Reminder: pay the bill. Done, or shall I remind you again in 10 minutes?" */
    static void askDone(com.example.voiceassistant.utils.Conversation c, Context context, String task) {
        c.ask(c.t("நினைவூட்டல்: " + task + ". முடிந்ததா, அல்லது 10 நிமிடத்தில் மீண்டும் நினைவூட்டட்டுமா?",
                "Reminder: " + task + ". Is it done, or shall I remind you again in 10 minutes?"), reply -> {
            if (com.example.voiceassistant.utils.TextMatcher.contains(reply, SNOOZE)) {
                int minutes = com.example.voiceassistant.utils.TimeParser.parseDurationSeconds(reply) > 0
                        ? (int) Math.max(1, com.example.voiceassistant.utils.TimeParser.parseDurationSeconds(reply) / 60) : 10;
                ReminderScheduler.schedule(context, task, System.currentTimeMillis() + minutes * 60_000L);
                c.say(c.t(minutes + " நிமிடத்தில் மீண்டும் நினைவூட்டுகிறேன்.", "Okay, I'll remind you again in " + minutes + " minutes."),
                        false, null);
            } else if (com.example.voiceassistant.utils.TextMatcher.contains(reply, DONE) || c.isYes(reply)) {
                c.say(c.t("சூப்பர்!", "Great, one less thing to worry about!"), false, null);
            } else if (c.isNo(reply)) {
                c.say(c.t("சரி, மறக்காதீர்கள்!", "Okay. Don't forget it!"), false, null);
            } else {
                return false;
            }
            return true;
        });
    }
}
