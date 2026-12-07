package com.example.voiceassistant.features.learning;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.answers.Http;
import com.example.voiceassistant.answers.QueryParsers;
import com.example.voiceassistant.assist.LanguageTools;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.ai.LocalAi;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * "Explain today's news simply": the top Google News India headlines (searched in English, like
 * every answer), rewritten in plain words: by the on-device model when it's installed (with a time
 * limit), else by {@link NewsSimplifier}. Tamil replies are translated on the phone.
 */
final class NewsExplainer {
    private NewsExplainer() {}

    private static final String TAG = "NewsExplainer";
    private static final String FEED = "https://news.google.com/rss?hl=en-IN&gl=IN&ceid=IN:en";
    private static final long AI_TIMEOUT_MS = 25_000;
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    static void explain(Conversation c) {
        Context app = c.context().getApplicationContext();
        MainThread main = MainThread.get();
        c.progress(c.t("ஒரு நொடி, இன்றைய செய்திகளை எளிமையாகச் சொல்லத் தயார் செய்கிறேன்...",
                "One moment, I'll put today's news in simple words..."), null);
        boolean[] done = {false};
        EXECUTOR.execute(() -> {
            List<String> headlines;
            try {
                headlines = NewsSimplifier.pick(QueryParsers.rssHeadlines(Http.get(FEED), 10), 3);
            } catch (RuntimeException e) {
                Log.w(TAG, "news fetch failed", e);
                headlines = new ArrayList<>();
            }
            if (headlines.isEmpty()) {
                main.post(() -> c.reply(c.t("இப்போது செய்திகளைப் பெற முடியவில்லை. இணையம் இருக்கிறதா எனப் பாருங்கள்.",
                        "I couldn't get the news just now. Please check the internet and ask me again.")));
                return;
            }
            List<String> simple = new ArrayList<>();
            for (String h : headlines) simple.add(NewsSimplifier.simplify(h));
            String plain = NewsSimplifier.english(simple);
            if (!LocalAi.isReady(app)) {
                main.post(() -> speak(c, plain, done));
                return;
            }
            main.postDelayed(() -> speak(c, plain, done), AI_TIMEOUT_MS);
            List<String> fromAi;
            try {
                fromAi = NewsSimplifier.parseAi(Jarvis.ai(app, NewsSimplifier.AI_SYSTEM, NewsSimplifier.aiPrompt(headlines)),
                        headlines.size());
            } catch (RuntimeException e) {
                Log.w(TAG, "on-device model failed", e);
                fromAi = new ArrayList<>();
            }
            String text = fromAi.isEmpty() ? plain : NewsSimplifier.english(fromAi);
            main.post(() -> speak(c, text, done));
        });
    }

    /** Main thread; only the first call speaks. */
    private static void speak(Conversation c, String english, boolean[] done) {
        if (done[0]) return;
        done[0] = true;
        if (!c.tamil()) {
            c.reply(english);
            return;
        }
        LanguageTools.translate(english, true, (text, ok) -> MainThread.get().post(() -> c.reply(ok ? text : english)));
    }
}
