package com.example.voiceassistant.features.wordquiz;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.ai.LocalAi;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.language.WordOfTheDay;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;
import java.util.Calendar;

/**
 * The word quiz's phone side: remembers the words the user hears ({@link #remember}, called by
 * the dictionary's "word of the day" / "teach me a new word"), keeps the score in its JsonStore,
 * and at 7 PM, when Jarvis is idle, asks about yesterday's word. "Stop the evening word quiz"
 * turns the evening question off; the voice quiz always works.
 */
public final class WordQuiz {
    private WordQuiz() {}

    private static final String TAG = "WordQuiz";
    private static final String STORE = "wordquiz";
    private static final String KEY_WORDS = "words";
    private static final String KEY_SCORE = "score";
    private static final String KEY_ON = "evening_on";
    private static final int HOUR = 19;
    private static final int REQUEST = 0x57D1;
    private static final int REQUEST_RETRY = 0x57D2;
    /** When Jarvis is busy at 7 PM, try again every 20 minutes until 8:30. */
    private static final long RETRY_MS = 20 * 60_000L;
    private static final int LAST_RETRY_HOUR = 20;
    /** A late alarm (Doze, a phone that was off) never quizzes after 9 PM, the diary's check-in time. */
    private static final int LAST_HOUR = 21;
    /** The on-device model gets this long before the answer is judged on keywords alone. */
    private static final long AI_TIMEOUT_MS = 45_000;

    private static WordBook cached;

    // ------------------------------------------------------------------ hooks

    /**
     * The user just heard a word (word of the day, a new word). Safe on any thread; never throws.
     * The Tamil meaning and example are filled in from the curated list when the word is in it.
     */
    public static void remember(Context context, String word, String meaning) {
        try {
            Context app = context.getApplicationContext();
            WordOfTheDay.Word w = WordList.find(word);
            String tamil = w != null ? w.tamil : "";
            String m = meaning != null && !meaning.trim().isEmpty() ? meaning : (w != null ? w.meaning : "");
            synchronized (WordQuiz.class) {
                WordBook b = book(app);
                b.remember(word, m, tamil, today());
                save(app, b);
            }
        } catch (RuntimeException e) {
            Log.e(TAG, "remember failed", e);
        }
    }

    /** Books the next 7 PM (from app start, boot and after each evening); nothing while it's turned off. */
    public static void schedule(Context context) {
        Context app = context.getApplicationContext();
        if (!isOn(app)) return;
        Jarvis.scheduleDaily(app, EveningReceiver.class, REQUEST, HOUR, 0);
    }

    // ------------------------------------------------------------------ evening

    public static class EveningReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Context app = context.getApplicationContext();
            try {
                if (!intent.getBooleanExtra("retry", false)) schedule(app);
                if (!isOn(app)) return;
                eveningQuiz(app);
            } catch (RuntimeException e) {
                Log.e(TAG, "evening quiz failed", e);
            }
        }
    }

    /** Starts tonight's quiz when a word is due and Jarvis is idle; otherwise retries a little later. */
    static void eveningQuiz(Context app) {
        if (!inEvening(Calendar.getInstance())) return;
        long today = today();
        WordBook b = book(app);
        if (b.lastEveningDay == today) return;
        WordBook.Entry due = b.dueForEvening(today);
        if (due == null) return;
        QuizFlow.Plan p = plan(app);
        boolean started = Jarvis.converse(c -> QuizFlow.evening(c, p, due));
        if (started) {
            b.lastEveningDay = today;
            save(app, b);
        } else if (beforeLastRetry(Calendar.getInstance())) {
            Intent retry = new Intent().putExtra("retry", true);
            Jarvis.scheduleAt(app, EveningReceiver.class, REQUEST_RETRY, System.currentTimeMillis() + RETRY_MS, retry);
        }
    }

    /** 7 to 9 PM: an alarm delivered hours late stays quiet, and the word waits for the next evening. */
    static boolean inEvening(Calendar now) {
        int h = now.get(Calendar.HOUR_OF_DAY);
        return h >= HOUR && h < LAST_HOUR;
    }

    /** Busy at 7 PM: keep trying until 8:30 PM, then leave the word for "quiz me on my words". */
    static boolean beforeLastRetry(Calendar now) {
        int h = now.get(Calendar.HOUR_OF_DAY);
        return h < LAST_RETRY_HOUR || (h == LAST_RETRY_HOUR && now.get(Calendar.MINUTE) < 30);
    }

    static boolean isOn(Context context) {
        return JsonStore.of(context, STORE).flag(KEY_ON, true);
    }

    static void setOn(Context context, boolean on) {
        JsonStore.of(context, STORE).put(KEY_ON, on);
        if (on) {
            schedule(context);
        } else {
            Jarvis.cancel(context, EveningReceiver.class, REQUEST);
            Jarvis.cancel(context, EveningReceiver.class, REQUEST_RETRY);
        }
    }

    // ------------------------------------------------------------------ the conversation's needs

    static QuizFlow.Plan plan(Context app) {
        QuizFlow.Plan p = new QuizFlow.Plan();
        p.book = book(app);
        p.today = today();
        p.name = Jarvis.ownerName(app);
        p.save = () -> save(app, p.book);
        p.ai = aiReady(app) ? (word, meaning, answer, done) -> {
            // A model that hangs must not leave the quiz waiting: judge on keywords alone after a while.
            MainThread.get().postDelayed(() -> done.accept(null), AI_TIMEOUT_MS);
            new Thread(() -> {
                Boolean ok = null;
                try {
                    ok = AnswerJudge.parseAi(Jarvis.ai(app, AnswerJudge.AI_SYSTEM, AnswerJudge.aiPrompt(word, meaning, answer)));
                } catch (RuntimeException | LinkageError e) {
                    Log.w(TAG, "AI judge failed", e);
                }
                Boolean result = ok;
                MainThread.get().post(() -> done.accept(result));
            }, "wordquiz-ai").start();
        } : null;
        return p;
    }

    private static boolean aiReady(Context app) {
        try {
            return LocalAi.isReady(app);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ storage

    static synchronized WordBook book(Context context) {
        if (cached == null) cached = load(JsonStore.of(context, STORE));
        return cached;
    }

    static synchronized void save(Context context, WordBook b) {
        JsonStore store = JsonStore.of(context, STORE);
        JSONArray words = new JSONArray();
        try {
            for (WordBook.Entry e : b.all()) {
                words.put(new JSONObject().put("w", e.word).put("m", e.meaning).put("ta", e.tamil).put("d", e.day)
                        .put("r", e.right).put("x", e.wrong).put("q", e.quizDay));
            }
            store.put(KEY_WORDS, words);
            store.put(KEY_SCORE, new JSONObject().put("asked", b.asked).put("right", b.right).put("evening", b.lastEveningDay));
        } catch (JSONException e) {
            Log.e(TAG, "save failed", e);
        }
    }

    private static WordBook load(JsonStore store) {
        WordBook b = new WordBook();
        JSONArray words = store.array(KEY_WORDS);
        for (int i = 0; i < words.length(); i++) {
            JSONObject o = words.optJSONObject(i);
            if (o == null) continue;
            WordBook.Entry e = b.remember(o.optString("w"), o.optString("m"), o.optString("ta"), o.optLong("d"));
            if (e == null) continue;
            e.right = o.optInt("r");
            e.wrong = o.optInt("x");
            e.quizDay = o.optLong("q", -1);
        }
        JSONObject score = store.object(KEY_SCORE);
        b.asked = score.optInt("asked");
        b.right = score.optInt("right");
        b.lastEveningDay = score.optLong("evening", -1);
        return b;
    }

    static long today() {
        return LocalDate.now().toEpochDay();
    }
}
