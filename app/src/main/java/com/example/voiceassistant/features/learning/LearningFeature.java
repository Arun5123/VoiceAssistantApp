package com.example.voiceassistant.features.learning;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.digest.DigestTime;
import com.example.voiceassistant.utils.Conversation;

/**
 * Learning mode: a new English or Tamil word each day at a time the user picks, a quick quiz on
 * the words learned, and today's news explained in simple words. English words also join the word
 * quiz's list, so its evening quiz asks about them too.
 *
 * <p>Say: "teach me a word", "teach me a Tamil word", "teach me an English word", "teach me a word
 * every day at 8 am", "daily Tamil word at 7", "start learning mode" (Jarvis asks the time and the
 * language), "change my word time", "stop learning mode" / "stop the daily word", "when is my daily
 * word?", "quick quiz", "Tamil word quiz", "quiz me on what I learned", "explain today's news
 * simply", "news in simple words".
 */
public class LearningFeature implements Feature {
    @Override
    public String id() {
        return "learning";
    }

    @Override
    public boolean matches(String command) {
        return LearningCommands.parse(command) != null;
    }

    /** Early: "stop learning mode" must not reach the stop built-in, the news phrases not the web. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        LearningCommands.Command cmd = LearningCommands.parse(command);
        Context app = c.context().getApplicationContext();
        if (cmd == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        switch (cmd.type) {
            case NEWS:
                NewsExplainer.explain(c);
                return;
            case QUIZ:
                LearningFlow.quiz(c, cmd.lang);
                return;
            case TEACH:
                LearningFlow.teach(c, cmd.lang);
                return;
            case SCHEDULE:
                if (cmd.lang == LearningCommands.Lang.ANY && !LearningStore.isOn(app)) askLang(c, app, cmd.hour, cmd.minute);
                else set(c, app, cmd.hour, cmd.minute, cmd.lang);
                return;
            case CHANGE:
                askTime(c, app, cmd.lang);
                return;
            case OFF:
                if (!LearningStore.isOn(app)) {
                    c.reply(c.t("தினசரி சொல் ஏற்கனவே நிறுத்தப்பட்டுள்ளது.", "Learning mode is already off."));
                    return;
                }
                LearningSchedule.off(app);
                c.reply(c.t("சரி, தினசரி சொல்லை நிறுத்திவிட்டேன். 'ஒரு சொல் சொல்லிக் கொடு' என்று எப்போது வேண்டுமானாலும் கேட்கலாம்.",
                        "Okay, learning mode is off. You can still say 'teach me a word' any time."));
                return;
            default:
                status(c, app);
        }
    }

    private static void status(Conversation c, Context app) {
        if (!LearningStore.isOn(app)) {
            c.reply(c.t("தினசரி சொல் அமைக்கப்படவில்லை. 'தினமும் காலை 8 மணிக்கு ஒரு சொல் சொல்லிக் கொடு' என்று சொல்லுங்கள்.",
                    "Learning mode isn't on. Say 'teach me a word every day at 8 am' to start."));
            return;
        }
        int h = LearningStore.hour(app);
        int m = LearningStore.minute(app);
        c.reply(c.t("தினமும் " + DigestTime.tamil(h, m) + "க்கு " + langTa(LearningStore.lang(app)) + " சொல் சொல்கிறேன்.",
                "Every day at " + DigestTime.english(h, m) + " I teach you " + langEn(LearningStore.lang(app)) + " word."));
    }

    private static void set(Conversation c, Context app, int hour, int minute, LearningCommands.Lang lang) {
        LearningSchedule.set(app, hour, minute, lang);
        LearningCommands.Lang l = LearningStore.lang(app);
        c.reply(c.t("சரி! தினமும் " + DigestTime.tamil(hour, minute) + "க்கு " + langTa(l) + " சொல்லும், முன்பு கற்ற சொல்லில் ஒரு சின்ன கேள்வியும்.",
                "Done! Every day at " + DigestTime.english(hour, minute) + " I'll teach you " + langEn(l)
                        + " word and ask a quick question on an earlier one."));
    }

    private static void askLang(Conversation c, Context app, int hour, int minute) {
        c.ask(c.t("ஆங்கிலச் சொல்லா, தமிழ்ச் சொல்லா, அல்லது இரண்டும் மாறி மாறியா?",
                "English words, Tamil words, or both on alternate days?"), reply -> {
            LearningCommands.Lang l = LearningCommands.langReply(reply);
            if (l == null && c.isYes(reply)) l = LearningCommands.Lang.BOTH;
            if (l == null) {
                if (c.isNo(reply) || reply.toLowerCase(java.util.Locale.ROOT).matches(".*\\b(?:cancel|never ?mind|forget it)\\b.*")) {
                    c.reply(c.t("சரி, அமைக்கவில்லை.", "Okay, I won't set it up."));
                    return true;
                }
                return false;
            }
            set(c, app, hour, minute, l);
            return true;
        });
    }

    private static void askTime(Conversation c, Context app, LearningCommands.Lang lang) {
        c.ask(c.t("எந்த நேரத்தில் தினசரி சொல் வேண்டும்?", "What time would you like your daily word?"), reply -> {
            int[] t = DigestTime.parse(reply);
            if (t != null) {
                LearningCommands.Lang said = LearningCommands.langReply(reply);
                LearningCommands.Lang l = said != null ? said : lang;
                if (l == LearningCommands.Lang.ANY && !LearningStore.isOn(app)) askLang(c, app, t[0], t[1]);
                else set(c, app, t[0], t[1], l);
                return true;
            }
            if (c.isNo(reply) || reply.toLowerCase(java.util.Locale.ROOT).matches(".*\\b(?:cancel|never ?mind|forget it|leave it)\\b.*")) {
                c.reply(c.t("சரி, மாற்றவில்லை.", "Okay, I'll leave it."));
                return true;
            }
            return false;
        });
    }

    static String langEn(LearningCommands.Lang l) {
        return l == LearningCommands.Lang.TA ? "a Tamil" : l == LearningCommands.Lang.EN ? "an English" : "an English or Tamil";
    }

    static String langTa(LearningCommands.Lang l) {
        return l == LearningCommands.Lang.TA ? "ஒரு தமிழ்" : l == LearningCommands.Lang.EN ? "ஒரு ஆங்கில" : "ஒரு ஆங்கில அல்லது தமிழ்";
    }
}
