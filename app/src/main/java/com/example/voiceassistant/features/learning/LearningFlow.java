package com.example.voiceassistant.features.learning;

import android.content.Context;

import com.example.voiceassistant.features.language.WordOfTheDay;
import com.example.voiceassistant.features.wordquiz.WordQuiz;
import com.example.voiceassistant.features.wordquiz.WordQuizFeature;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.util.List;

/**
 * The lessons: a new English word (from the dictionary's curated list, then handed to the word
 * quiz so the evening quiz asks about it too) or a new Tamil word, a one-question check on an
 * earlier word, and a short quiz round.
 */
final class LearningFlow {
    private LearningFlow() {}

    /** One taught word: what to say and what to quiz on later. */
    static final class Lesson {
        final String text;
        final LearningBook.Entry entry;

        Lesson(String text, LearningBook.Entry entry) {
            this.text = text;
            this.entry = entry;
        }
    }

    static long today() {
        return LocalDate.now().toEpochDay();
    }

    /** Which language today: the user's choice; "both" alternates by day. */
    static String langFor(LearningCommands.Lang asked, LearningCommands.Lang setting, long day) {
        LearningCommands.Lang l = asked == null || asked == LearningCommands.Lang.ANY ? setting : asked;
        if (l == LearningCommands.Lang.TA) return LearningBook.TA;
        if (l == LearningCommands.Lang.EN) return LearningBook.EN;
        return Math.floorMod(day, 2L) == 0 ? LearningBook.EN : LearningBook.TA;
    }

    /** Picks, records and words a new lesson. Safe on the main thread (small prefs). */
    static Lesson teachNew(Context app, String lang, boolean tamil, String intro) {
        long day = today();
        LearningBook book = LearningStore.book(app);
        Lesson lesson;
        if (LearningBook.TA.equals(lang)) {
            int i = book.next(LearningBook.TA, TamilWords.size(), day, idx -> TamilWords.get(idx).roman);
            TamilWords.Word w = TamilWords.get(i);
            book.add(LearningBook.TA, w.roman, w.meaning, day);
            lesson = new Lesson(tamilText(w, tamil, intro), book.entries.get(book.entries.size() - 1));
        } else {
            int i = book.next(LearningBook.EN, WordOfTheDay.size(), day, idx -> WordOfTheDay.random(idx).word);
            WordOfTheDay.Word w = WordOfTheDay.random(i);
            book.add(LearningBook.EN, w.word, w.meaning, day);
            WordQuiz.remember(app, w.word, w.meaning);
            String text = tamil ? WordOfTheDay.tamil(w, intro == null ? "புதிய சொல்" : "இன்றைய சொல்")
                    : WordOfTheDay.english(w, intro == null ? "Here's a word for you:" : intro);
            lesson = new Lesson(text, book.entries.get(book.entries.size() - 1));
        }
        LearningStore.save(app, book);
        return lesson;
    }

    static String tamilText(TamilWords.Word w, boolean tamil, String intro) {
        if (tamil) {
            return (intro == null ? "ஒரு தமிழ்ச் சொல்: " : "இன்றைய தமிழ்ச் சொல்: ") + w.script + ". ஆங்கிலத்தில் '" + w.meaning + "'. " + w.hint;
        }
        return (intro == null ? "Here's a Tamil word:" : intro + " a Tamil one:") + " '" + w.roman + "', which means " + w.meaning
                + ". " + w.hint;
    }

    /** The scheduled lesson for the notification fallback (still recorded, so it isn't repeated). */
    static Lesson todaysLesson(Context app, boolean tamil) {
        String lang = langFor(LearningCommands.Lang.ANY, LearningStore.lang(app), today());
        return teachNew(app, lang, tamil, "Today's word is");
    }

    /** "Teach me a word": the lesson, then an offer to check an earlier word. */
    static void teach(Conversation c, LearningCommands.Lang asked) {
        Context app = c.context().getApplicationContext();
        String lang = langFor(asked, LearningStore.isOn(app) ? LearningStore.lang(app) : LearningCommands.Lang.EN, today());
        Lesson lesson = teachNew(app, lang, c.tamil(), null);
        LearningBook.Entry old = LearningStore.book(app).quizWord(null, today());
        if (old == null) {
            c.reply(lesson.text + " " + c.t("நாளை இதைப் பற்றிக் கேட்கிறேன்!", "I'll check you on it another day!"));
            return;
        }
        c.ask(lesson.text + " " + c.t("முன்பு கற்ற ஒரு சொல்லில் ஒரு சின்ன கேள்வி கேட்கட்டுமா?",
                "Want a quick question on an earlier word?"), reply -> {
            if (c.isYes(reply) || reply.toLowerCase(java.util.Locale.ROOT).matches(".*\\b(?:go on|go ahead|sure|ok|okay|quiz)\\b.*")) {
                askOne(c, old, null);
                return true;
            }
            if (c.isNo(reply) || reply.toLowerCase(java.util.Locale.ROOT).matches(".*\\b(?:later|not now|enough|skip)\\b.*")) {
                c.reply(c.t("சரி, பிறகு பார்க்கலாம்.", "Okay, another time."));
                return true;
            }
            return false;
        });
    }

    /** The daily alarm: greeting, today's word, then one question on an earlier word. */
    static void dailyLesson(Conversation c) {
        Context app = c.context().getApplicationContext();
        String lang = langFor(LearningCommands.Lang.ANY, LearningStore.lang(app), today());
        LearningBook.Entry old = LearningStore.book(app).quizWord(null, today());
        Lesson lesson = teachNew(app, lang, c.tamil(), "Today's word is");
        String opener = c.t("கற்கும் நேரம்! ", "Learning time! ");
        if (old == null) {
            c.reply(opener + lesson.text);
            return;
        }
        askOne(c, old, opener + lesson.text + " " + c.t("இப்போது ஒரு சின்ன கேள்வி.", "Now a quick one."));
    }

    /** "Quick quiz": up to three learned words; English-only learners go to the word quiz instead. */
    static void quiz(Conversation c, LearningCommands.Lang asked) {
        Context app = c.context().getApplicationContext();
        String lang = asked == LearningCommands.Lang.TA ? LearningBook.TA : asked == LearningCommands.Lang.EN ? LearningBook.EN : null;
        List<LearningBook.Entry> words = LearningStore.book(app).quizRound(lang, 3);
        if (words.isEmpty()) {
            if (LearningBook.TA.equals(lang)) {
                c.reply(c.t("நீங்கள் இன்னும் என்னிடம் தமிழ்ச் சொற்கள் கற்கவில்லை. 'ஒரு தமிழ்ச் சொல் சொல்லிக் கொடு' என்று சொல்லுங்கள்.",
                        "You haven't learned any Tamil words with me yet. Say 'teach me a Tamil word' to start."));
            } else {
                new WordQuizFeature().handle(c, "quiz me on my words");
            }
            return;
        }
        round(c, words, 0, new int[1], c.t("சின்ன வினாடி வினா! ", "Quick quiz! "));
    }

    private static void round(Conversation c, List<LearningBook.Entry> words, int i, int[] score, String lead) {
        if (i >= words.size()) {
            int n = words.size();
            String result = score[0] == n
                    ? c.t("அருமை! " + n + " க்கு " + n + "!", "Brilliant, " + n + " out of " + n + "!")
                    : c.t(n + " க்கு " + score[0] + ". நன்றாக முயற்சித்தீர்கள்!", score[0] + " out of " + n + ". Nice effort, keep going!");
            c.reply(lead + result);
            return;
        }
        ask(c, words.get(i), lead, (feedback, verdict) -> {
            if (verdict == LearningBook.Verdict.SKIP) {
                c.reply(c.t("சரி, இதோடு நிறுத்துகிறேன்.", "Okay, we'll stop there."));
                return;
            }
            if (verdict == LearningBook.Verdict.RIGHT) score[0]++;
            round(c, words, i + 1, score, feedback + " ");
        });
    }

    /** One question; the reply ends the conversation. */
    static void askOne(Conversation c, LearningBook.Entry e, String lead) {
        ask(c, e, lead == null ? "" : lead + " ", (feedback, verdict) -> c.reply(verdict == LearningBook.Verdict.SKIP
                ? c.t("சரி, பிறகு கேட்கிறேன்.", "Okay, I'll ask another day.") : feedback));
    }

    interface Done {
        void done(String feedback, LearningBook.Verdict verdict);
    }

    private static void ask(Conversation c, LearningBook.Entry e, String lead, Done done) {
        c.ask(lead + question(c, e), reply -> {
            LearningBook.Verdict v = LearningBook.judge(reply, e.meaning);
            done.done(feedback(c, e, v), v);
            return true;
        });
    }

    static String question(Conversation c, LearningBook.Entry e) {
        if (LearningBook.TA.equals(e.lang)) {
            return c.t("'" + e.word + "' என்ற தமிழ்ச் சொல்லுக்கு ஆங்கிலத்தில் என்ன பொருள்?", "What does the Tamil word '" + e.word + "' mean?");
        }
        return c.t("'" + e.word + "' என்றால் என்ன?", "What does '" + e.word + "' mean?");
    }

    static String feedback(Conversation c, LearningBook.Entry e, LearningBook.Verdict v) {
        String meaning = "'" + e.word + "' " + c.t("என்றால் " + e.meaning + ".", "means " + e.meaning + ".");
        switch (v) {
            case RIGHT:
                return c.t("சரி! ", "That's right! ") + meaning;
            case DONT_KNOW:
                return c.t("பரவாயில்லை. ", "No problem. ") + meaning;
            case WRONG:
                return c.t("கிட்டத்தட்ட. ", "Not quite. ") + meaning;
            default:
                return "";
        }
    }
}
