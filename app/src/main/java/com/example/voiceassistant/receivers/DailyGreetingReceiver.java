package com.example.voiceassistant.receivers;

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
import com.example.voiceassistant.assist.CallAssistant;
import com.example.voiceassistant.assist.InboxStore;
import com.example.voiceassistant.assist.Proverbs;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.ConfigManager;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Good-morning (07:00, with the date and a Thirukkural/proverb) and good-night (23:00) greetings.
 * Spoken when the assistant is listening; otherwise posted as a notification.
 */
public class DailyGreetingReceiver extends BroadcastReceiver {
    private static final String EXTRA_KIND = "kind";
    private static final int MORNING = 0;
    private static final int NIGHT = 1;
    private static final int CHECK_IN = 2;
    private static final String[] CHECK_INS_EN = {
            "Hi sir! It's been a day since we last talked. How are you doing?",
            "Hello sir, hope your day is going well. Is there anything I can help you with?",
            "Hi sir, just checking in. Any issues I can sort out, or something you'd like me to remind you about?",
            "Hey sir, I'm here whenever you need me. Shall I read today's news for you?"};
    private static final String[] CHECK_INS_TA = {
            "வணக்கம் சார்! நாம் பேசி ஒரு நாள் ஆகிவிட்டது. எப்படி இருக்கிறீர்கள்?",
            "வணக்கம் சார், இன்றைய நாள் நன்றாக போகிறதா? ஏதாவது உதவி வேண்டுமா?",
            "சார், ஏதாவது பிரச்சனை இருக்கா? ஏதாவது நினைவூட்ட வேண்டுமா?",
            "சார், உங்களுக்கு எப்போதும் உதவ நான் தயார். இன்றைய செய்திகளைச் சொல்லட்டுமா?"};

    public static void schedule(Context context) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        for (int kind : new int[]{MORNING, NIGHT, CHECK_IN}) {
            PendingIntent pi = pendingIntent(context, kind);
            if (!ConfigManager.isDailyGreetings(context)) {
                am.cancel(pi);
                continue;
            }
            Calendar at = Calendar.getInstance();
            at.set(Calendar.HOUR_OF_DAY, kind == MORNING ? 7 : kind == NIGHT ? 23 : 18);
            at.set(Calendar.MINUTE, kind == CHECK_IN ? 30 : 0);
            at.set(Calendar.SECOND, 0);
            if (at.getTimeInMillis() <= System.currentTimeMillis()) at.add(Calendar.DAY_OF_MONTH, 1);
            am.setInexactRepeating(AlarmManager.RTC_WAKEUP, at.getTimeInMillis(), AlarmManager.INTERVAL_DAY, pi);
        }
    }

    private static PendingIntent pendingIntent(Context context, int kind) {
        Intent intent = new Intent(context, DailyGreetingReceiver.class).putExtra(EXTRA_KIND, kind);
        return PendingIntent.getBroadcast(context, 100 + kind, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** The app hasn't been opened for a day: a friendly message, saved in the inbox. */
    private static void checkIn(Context context, boolean tamil) {
        if (System.currentTimeMillis() - ConfigManager.getLastOpened(context) < 24 * 3600_000L) return;
        String[] options = tamil ? CHECK_INS_TA : CHECK_INS_EN;
        String message = options[(int) (System.currentTimeMillis() / 1000 % options.length)];
        InboxStore.addJarvisMessage(context, message);
        CallAssistant.post(context, 400, "Jarvis", message);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!ConfigManager.isDailyGreetings(context)) return;
        boolean tamil = ConfigManager.isTamilReplies(context);
        int kind = intent.getIntExtra(EXTRA_KIND, MORNING);
        if (kind == CHECK_IN) {
            checkIn(context, tamil);
            return;
        }
        String title;
        String message;
        if (kind == MORNING) {
            String date = new SimpleDateFormat("EEEE, d MMMM", tamil ? new Locale("ta", "IN") : Locale.ENGLISH).format(new Date());
            title = tamil ? "காலை வணக்கம் சார்!" : "Good morning, sir!";
            message = (tamil ? "இன்று " + date + ". " : "Today is " + date + ". ") + Proverbs.ofTheDay(tamil);
        } else {
            title = tamil ? "இனிய இரவு சார்!" : "Good night, sir!";
            message = tamil ? "நன்றாக ஓய்வெடுங்கள். நாளைக்கான அலாரம் வைத்துவிட்டீர்களா?"
                    : "Time to rest. Have you set your alarm for tomorrow?";
        }

        VoiceAssistantService.State state = VoiceAssistantService.getState();
        boolean listening = state == VoiceAssistantService.State.WAKE || state == VoiceAssistantService.State.IDLE;
        if (listening) {
            VoiceAssistantService.announce(title + " " + message);
            return;
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        PendingIntent open = PendingIntent.getActivity(context, 200 + kind,
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE);
        NotificationManagerCompat.from(context).notify(300 + kind, new NotificationCompat.Builder(context, ApplicationClass.CHANNEL_ALERTS)
                .setSmallIcon(R.drawable.ic_mic)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(message))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build());
    }
}
