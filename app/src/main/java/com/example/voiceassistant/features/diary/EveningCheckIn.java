package com.example.voiceassistant.features.diary;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import com.example.voiceassistant.assist.SmallTalk;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.Conversation;

import java.util.Calendar;

/**
 * The evening journal: at the chosen time (9 PM unless the user said "ask me about my day at
 * 10 pm"), if Jarvis is idle and nothing was written today, it asks "How was your day?", asks one
 * gentle follow-up, and keeps both answers in the voice diary with a mood score. "Stop the
 * journal" / "stop evening check-ins" turns it off. The same receiver also wakes the morning
 * "on this day" mention ({@link com.example.voiceassistant.features.photos.OnThisDayMorning}).
 */
public final class EveningCheckIn {
    private EveningCheckIn() {}

    private static final String PREFS = "feature_diary";
    private static final String KEY_ON = "evening_checkin";
    private static final String KEY_HOUR = "evening_hour";
    private static final String KEY_MINUTE = "evening_minute";
    private static final int HOUR = 21;
    private static final int REQUEST = 0xD1A7;
    /** Extra that marks the morning "on this day" alarm sharing this receiver. */
    public static final String EXTRA_ON_THIS_DAY = "on_this_day";

    static boolean isOn(Context context) {
        return prefs(context).getBoolean(KEY_ON, true);
    }

    static void setOn(Context context, boolean on) {
        prefs(context).edit().putBoolean(KEY_ON, on).apply();
        if (on) schedule(context);
    }

    /** {hour, minute} of the evening prompt. */
    static int[] time(Context context) {
        return new int[]{prefs(context).getInt(KEY_HOUR, HOUR), prefs(context).getInt(KEY_MINUTE, 0)};
    }

    /** "Ask me about my day at 10 pm": turns it on at that time. */
    static void setTime(Context context, int hour, int minute) {
        prefs(context).edit().putInt(KEY_HOUR, hour).putInt(KEY_MINUTE, minute).putBoolean(KEY_ON, true).apply();
        schedule(context);
    }

    /** Books the next evening prompt and morning "on this day" check (from app start, boot, and after each one). */
    public static void schedule(Context context) {
        try {
            com.example.voiceassistant.features.photos.OnThisDayMorning.schedule(context);
        } catch (RuntimeException ignored) {
            // the evening prompt must still be booked
        }
        AlarmManager am = context.getSystemService(AlarmManager.class);
        if (am == null) return;
        int[] time = time(context);
        Calendar at = Calendar.getInstance();
        at.set(Calendar.HOUR_OF_DAY, time[0]);
        at.set(Calendar.MINUTE, time[1]);
        at.set(Calendar.SECOND, 0);
        if (at.getTimeInMillis() <= System.currentTimeMillis()) at.add(Calendar.DAY_OF_MONTH, 1);
        PendingIntent pi = PendingIntent.getBroadcast(context, REQUEST, new Intent(context, Receiver.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.getTimeInMillis(), pi);
    }

    public static class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Context app = context.getApplicationContext();
            if (intent.getBooleanExtra(EXTRA_ON_THIS_DAY, false)) {
                com.example.voiceassistant.features.photos.OnThisDayMorning.fire(app);
                return;
            }
            schedule(app);
            if (!isOn(app) || wroteToday(app)) return;
            // Not while driving, busy, in focus, in a call or late at night.
            if (!com.example.voiceassistant.features.friend.FriendApi.mayStartConversation(app)) return;
            VoiceAssistantService.converseWhenIdle(c -> ask(c, app));
        }
    }

    static void ask(Conversation c, Context context) {
        String name = SmallTalk.name(c);
        c.ask(c.t("வணக்கம்" + (name.isEmpty() ? "" : " " + name) + "! இன்று உங்கள் நாள் எப்படி இருந்தது?",
                "Hey" + (name.isEmpty() ? "" : " " + name) + ", how was your day today?"), reply -> {
            if ((c.isNo(reply) || reply.contains("later")) && reply.split("\\s+").length <= 3) {
                c.say(c.t("சரி, நிம்மதியான இரவாக இருக்கட்டும்!", "Okay! Have a relaxing evening."), false, null);
                return true;
            }
            listen(c, context, spoken(c, reply));
            return true;
        });
    }

    /** After the first answer: one gentle follow-up, then both go in the diary together. */
    static void listen(Conversation c, Context context, String first) {
        String[] q = JournalCommands.followUp(first);
        c.ask(c.t(q[0], q[1]), more -> {
            String text = JournalCommands.nothingMore(more.trim()) || (c.isNo(more) && more.split("\\s+").length <= 2)
                    ? first : first.replaceAll("[.!?\\s]*$", "") + ". " + spoken(c, more);
            save(c, context, text);
            return true;
        });
    }

    private static void save(Conversation c, Context context, String text) {
        Diary.Entry e = Diary.add(context, text, System.currentTimeMillis());
        String answer;
        switch (e.mood) {
            case GOOD: answer = c.t("கேட்க மகிழ்ச்சி! டைரியில் சேர்த்தேன். இனிய இரவு!", "Thanks for telling me. I've saved it in your diary. Have a good night!"); break;
            case LOW: answer = c.t("சொன்னதற்கு நன்றி. டைரியில் சேர்த்தேன். நன்றாக ஓய்வெடுங்கள், நாளை நல்லதாக இருக்கும்.",
                    "Thanks for sharing that. I've saved it. Get some good rest; tomorrow's a fresh start."); break;
            default: answer = c.t("டைரியில் சேர்த்தேன். இனிய இரவு!", "Thanks for sharing. I've saved it in your diary. Good night!");
        }
        // React to what they said like a friend would; keeps the line above if anything goes wrong.
        answer = com.example.voiceassistant.features.friend.FriendApi.checkInReaction(c, text, answer);
        c.say(answer, false, null);
    }

    /** The answer as spoken (Tamil stays Tamil). */
    private static String spoken(Conversation c, String reply) {
        return c.original() != null && !c.original().isEmpty() ? c.original() : reply;
    }

    private static boolean wroteToday(Context context) {
        Calendar day = Calendar.getInstance();
        day.set(Calendar.HOUR_OF_DAY, 0);
        day.set(Calendar.MINUTE, 0);
        day.set(Calendar.SECOND, 0);
        return !Diary.between(context, day.getTimeInMillis(), System.currentTimeMillis() + 1).isEmpty();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
