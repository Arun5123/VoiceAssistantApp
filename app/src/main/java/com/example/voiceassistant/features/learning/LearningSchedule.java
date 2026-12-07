package com.example.voiceassistant.features.learning;

import android.content.Context;
import android.content.Intent;

import com.example.voiceassistant.features.api.Jarvis;

/**
 * When the daily word comes: off until the user picks a time ("teach me a word every day at
 * 8 am"). Spoken when Jarvis is idle; when busy it tries again every 20 minutes (three times),
 * then posts the word as a notification so the day's lesson isn't lost.
 */
public final class LearningSchedule {
    private LearningSchedule() {}

    static final int REQUEST = 0x1EA1;
    static final int REQUEST_RETRY = 0x1EA2;
    static final int NOTIFY_ID = 0x1EA1;
    static final String EXTRA_ATTEMPT = "learning_attempt";
    private static final int MAX_ATTEMPTS = 3;
    private static final long RETRY_MS = 20 * 60_000L;

    /** App start, boot and after each lesson; nothing while it's off. */
    public static void schedule(Context context) {
        Context app = context.getApplicationContext();
        if (!LearningStore.isOn(app)) return;
        Jarvis.scheduleDaily(app, LearningReceiver.class, REQUEST, LearningStore.hour(app), LearningStore.minute(app));
    }

    static void set(Context context, int hour, int minute, LearningCommands.Lang lang) {
        LearningStore.set(context, hour, minute, lang);
        Jarvis.cancel(context, LearningReceiver.class, REQUEST_RETRY);
        schedule(context);
    }

    static void off(Context context) {
        LearningStore.off(context);
        Jarvis.cancel(context, LearningReceiver.class, REQUEST);
        Jarvis.cancel(context, LearningReceiver.class, REQUEST_RETRY);
    }

    /** Main thread. */
    static void deliver(Context app, int attempt) {
        boolean talking = Jarvis.converse(c -> LearningFlow.dailyLesson(c));
        if (talking) return;
        if (attempt < MAX_ATTEMPTS) {
            Intent retry = new Intent().putExtra(EXTRA_ATTEMPT, attempt + 1);
            Jarvis.scheduleAt(app, LearningReceiver.class, REQUEST_RETRY, System.currentTimeMillis() + RETRY_MS, retry);
            return;
        }
        boolean tamil = Jarvis.tamil(app);
        LearningFlow.Lesson lesson = LearningFlow.todaysLesson(app, tamil);
        Jarvis.notify(app, NOTIFY_ID, tamil ? "இன்றைய சொல்" : "Today's word", lesson.text);
    }
}
