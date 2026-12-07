package com.example.voiceassistant.features.practice;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * English speaking practice: Jarvis says a sentence, the user repeats it, and Jarvis points out the
 * words it heard differently, with a tip for the sounds Tamil speakers often swap (v/w, th, z).
 * The check is only as good as the speech recogniser, which tends to hear what it expects.
 */
public class PronunciationFeature implements Feature {
    private static final String PREFS = "feature_practice";
    private static final Pattern START = TextMatcher.keywords("practice english", "practise english", "pronunciation practice",
            "practice pronunciation", "practise pronunciation", "help me speak english", "english speaking practice",
            "speaking practice", "improve my english", "ஆங்கிலம் பயிற்சி");
    private static final Pattern AGAIN = TextMatcher.keywords("again", "repeat", "try again", "once more", "மீண்டும்");
    private static final Pattern NEXT = TextMatcher.keywords("next", "another", "skip", "new one", "அடுத்து");
    private static final Pattern STOP = TextMatcher.keywords("stop", "enough", "that's all", "quit", "போதும்");

    static final String[] SENTENCES = {
            "We visited the village last weekend.", "Very well, I will wait for you.", "The weather is wonderful this evening.",
            "Thank you for the three thick books.", "Think about the things that matter.", "Please close the zip on the bag.",
            "The zoo is closed on Thursdays.", "Would you like some vegetables with your rice?", "I usually travel by van.",
            "She sells seashells by the seashore.", "The vase is on the wooden table.", "Which way is the railway station?",
            "I have a question about the schedule.", "The world is a beautiful place.", "Can you pass the water bottle?",
            "My brother bought a new watch.", "Let us work together on this project.", "The video was very funny.",
            "I asked him to measure the distance.", "Their house is over there.",
    };

    @Override
    public String id() {
        return "practice";
    }

    @Override
    public boolean matches(String command) {
        return TextMatcher.contains(command, START);
    }

    @Override
    public void handle(Conversation c, String command) {
        c.say(c.t("சரி! நான் ஒரு வாக்கியம் சொல்வேன், நீங்கள் திரும்பச் சொல்லுங்கள்.",
                "Let's practise! I'll say a sentence, and you say it back."), true, () -> ask(c, next(c.context()), true));
    }

    private void ask(Conversation c, String sentence, boolean first) {
        c.ask(c.t("சொல்லுங்கள்: ", first ? "Say: " : "Your turn. Say: ") + sentence,
                reply -> check(c, sentence, c.original() != null ? c.original() : reply));
    }

    private boolean check(Conversation c, String target, String heard) {
        if (TextMatcher.contains(heard, STOP) && heard.split("\\s+").length <= 3) {
            c.reply(c.t("நல்ல பயிற்சி! மீண்டும் சந்திப்போம்.", "Good practice today! Come back any time."));
            return true;
        }
        if (TextMatcher.contains(heard, NEXT) && heard.split("\\s+").length <= 3) {
            ask(c, next(c.context()), false);
            return true;
        }
        List<String> missed = missedWords(target, heard);
        String feedback;
        if (missed.isEmpty()) {
            feedback = c.t("அருமை! சரியாகச் சொன்னீர்கள்.", "Excellent! That was clear.");
        } else {
            String words = String.join(", ", missed.subList(0, Math.min(3, missed.size())));
            String tip = tip(missed);
            feedback = c.t("நான் கேட்டது: " + heard + ". கவனிக்க: " + words + ". " + tip,
                    "I heard: " + heard + ". Let's work on: " + words + ". " + tip);
        }
        c.ask(feedback + c.t(" மீண்டும், அடுத்து, அல்லது போதும்?", " Say again, next, or stop."), reply -> {
            if (TextMatcher.contains(reply, AGAIN)) ask(c, target, false);
            else if (TextMatcher.contains(reply, NEXT) || c.isYes(reply)) ask(c, next(c.context()), false);
            else if (TextMatcher.contains(reply, STOP) || c.isNo(reply)) c.reply(c.t("நல்ல பயிற்சி!", "Good practice today!"));
            else return false;
            return true;
        });
        return true;
    }

    /** Target words not heard, in order (a longest-common-subsequence alignment of the two). */
    static List<String> missedWords(String target, String heard) {
        String[] t = words(target);
        String[] h = words(heard);
        int[][] lcs = new int[t.length + 1][h.length + 1];
        for (int i = t.length - 1; i >= 0; i--) {
            for (int j = h.length - 1; j >= 0; j--) {
                lcs[i][j] = t[i].equals(h[j]) ? lcs[i + 1][j + 1] + 1 : Math.max(lcs[i + 1][j], lcs[i][j + 1]);
            }
        }
        List<String> missed = new ArrayList<>();
        int i = 0, j = 0;
        while (i < t.length) {
            if (j < h.length && t[i].equals(h[j])) {
                i++;
                j++;
            } else if (j < h.length && lcs[i][j + 1] >= lcs[i + 1][j]) {
                j++;
            } else {
                missed.add(t[i++]);
            }
        }
        return missed;
    }

    private static String[] words(String s) {
        String t = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z' ]", " ").trim();
        return t.isEmpty() ? new String[0] : t.split("\\s+");
    }

    /** A tip for the trickiest sound among the missed words. */
    static String tip(List<String> missed) {
        for (String w : missed) {
            if (w.startsWith("th") || w.contains("th")) return "For 'th', put the tip of your tongue lightly between your teeth and blow gently.";
        }
        for (String w : missed) {
            if (w.startsWith("v")) return "For 'v', touch your top teeth to your lower lip and hum: vvv.";
            if (w.startsWith("w") || w.startsWith("wh")) return "For 'w', round your lips like saying 'oo', without touching your teeth.";
        }
        for (String w : missed) {
            if (w.contains("z") || w.endsWith("s")) return "For 'z', make a buzzing 's': zzz, like a bee.";
            if (w.endsWith("ed")) return "Say the ending clearly: asked sounds like 'askt'.";
        }
        return "Say it slowly, one word at a time, then try the whole sentence again.";
    }

    /** Takes turns through the sentences from where the last session stopped. */
    private static String next(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int i = prefs.getInt("next", 0);
        prefs.edit().putInt("next", (i + 1) % SENTENCES.length).apply();
        return SENTENCES[i % SENTENCES.length];
    }
}
