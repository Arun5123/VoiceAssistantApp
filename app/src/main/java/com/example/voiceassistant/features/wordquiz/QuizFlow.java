package com.example.voiceassistant.features.wordquiz;

import com.example.voiceassistant.features.language.WordOfTheDay;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * The word-quiz conversations:
 * <ul>
 *   <li>evening: "Quick quiz! Yesterday's word was 'serendipity'. What does it mean?" -> praise or
 *       explain -> "Want a new word for tomorrow?" -> a new word to be quizzed on tomorrow;</li>
 *   <li>"quiz me on my words": up to five questions over the last seven words, then the score;</li>
 *   <li>"how many words have I learned" and "which words have I learned".</li>
 * </ul>
 * Storage and the on-device model come in through {@link Plan}, so it all runs in JVM tests.
 */
final class QuizFlow {
    private QuizFlow() {}

    /** Questions in one "quiz me" round, drawn from the last {@link #POOL} words. */
    static final int ROUND = 5;
    static final int POOL = 7;

    private static final Pattern WANT = TextMatcher.keywords("new word", "teach me", "go on", "go ahead", "tell me",
            "another", "why not", "of course", "புதிய சொல்", "சொல்லுங்கள்");
    private static final Pattern NOT_NOW = TextMatcher.keywords("not now", "later", "skip", "no need", "enough",
            "that's all", "thats all", "tomorrow", "பிறகு", "போதும்");

    /**
     * Asks the on-device model whether an answer is right; {@code done} gets null when it can't
     * tell. Main thread. Only the first call of {@code done} counts (a time-out may call it first).
     */
    interface AiJudge {
        void judge(String word, String meaning, String answer, Consumer<Boolean> done);
    }

    /** What the flow needs from the phone. */
    static final class Plan {
        WordBook book = new WordBook();
        /** LocalDate.now().toEpochDay(). */
        long today;
        /** The owner's name from Settings, or "". */
        String name = "";
        /** Persists the book after every change. */
        Runnable save = () -> {};
        /** Second opinion for answers the keywords call wrong; null when no model is installed. */
        AiJudge ai;
        Random random = new Random();
    }

    // ------------------------------------------------------------------ the evening quiz

    static void evening(Conversation c, Plan p, WordBook.Entry e) {
        boolean yesterday = e.day >= p.today - 1;
        String name = p.name.isEmpty() ? "" : ", " + p.name;
        c.ask(c.t("சின்ன வினாடி வினா" + name + "! " + (yesterday ? "நேற்றைய" : "முந்தைய நாளின்") + " சொல் '" + e.word
                        + "'. அதன் பொருள் என்ன?",
                "Quick quiz" + name + "! " + (yesterday ? "Yesterday's word was" : "The word from the other day was")
                        + " '" + e.word + "'. What does it mean?"),
                reply -> answer(c, p, e, reply, (feedback, ok) -> offerNewWord(c, p, feedback),
                        () -> c.say(c.t("சரி, வேறொரு நாள் கேட்கிறேன்.", "Okay, we'll do it another time."), false, null)));
    }

    private static void offerNewWord(Conversation c, Plan p, String feedback) {
        c.ask(feedback + " " + c.t("நாளைக்கு ஒரு புதிய சொல் வேண்டுமா?", "Want a new word for tomorrow?"), reply -> {
            if (c.isYes(reply) || (!c.isNo(reply) && TextMatcher.contains(reply, WANT))) {
                teach(c, p);
                return true;
            }
            if (c.isNo(reply) || TextMatcher.contains(reply, NOT_NOW)) {
                c.say(c.t("சரி. நாளை சந்திப்போம்!", "Okay. See you tomorrow!"), false, null);
                return true;
            }
            return false; // something else entirely: run it as a command
        });
    }

    /** A word the user hasn't learned yet, kept for tomorrow's quiz. */
    static void teach(Conversation c, Plan p) {
        WordOfTheDay.Word w = WordList.next(p.book, p.today);
        p.book.remember(w.word, w.meaning, w.tamil, p.today);
        p.save.run();
        String text = c.tamil() ? WordOfTheDay.tamil(w, "புதிய சொல்") : WordOfTheDay.english(w, "Here's your new word:");
        c.say(text + c.t(" நாளை இதைப் பற்றி கேட்கிறேன்!", " I'll ask you about it tomorrow!"), false, null);
    }

    // ------------------------------------------------------------------ "quiz me on my words"

    static void round(Conversation c, Plan p) {
        List<WordBook.Entry> pool = new ArrayList<>(p.book.recent(POOL));
        if (pool.isEmpty()) {
            c.reply(c.t("நீங்கள் இன்னும் என்னிடம் எந்தச் சொல்லும் கற்கவில்லை. 'இன்றைய சொல்' என்று கேளுங்கள், நாளை அதைப் பற்றி கேட்கிறேன்.",
                    "You haven't learned any words with me yet. Ask for the 'word of the day' and I'll quiz you on it tomorrow."));
            return;
        }
        Collections.shuffle(pool, p.random);
        List<WordBook.Entry> qs = pool.subList(0, Math.min(ROUND, pool.size()));
        String lead = qs.size() == 1
                ? c.t("சரி, ஒரு கேள்வி. ", "Okay, one question. ")
                : c.t("சரி, உங்கள் சமீபத்திய சொற்களில் இருந்து " + qs.size() + " கேள்விகள். ",
                "Okay, " + qs.size() + " questions on your recent words. ");
        ask(c, p, qs, 0, new int[1], lead);
    }

    private static void ask(Conversation c, Plan p, List<WordBook.Entry> qs, int i, int[] score, String lead) {
        WordBook.Entry e = qs.get(i);
        c.ask(lead + question(c, e, i, qs.size()), reply -> answer(c, p, e, reply, (feedback, ok) -> {
            if (ok) score[0]++;
            if (i + 1 < qs.size()) {
                ask(c, p, qs, i + 1, score, feedback + " ");
            } else {
                c.reply(feedback + " " + summary(c, p, score[0], qs.size()));
            }
        }, () -> c.reply(i == 0
                ? c.t("சரி, வேறொரு நேரம் செய்யலாம்.", "Okay, we'll do it another time.")
                : c.t("சரி, இத்துடன் நிறுத்துகிறேன். " + i + " இல் " + score[0] + " சரி.",
                "Okay, stopping here. You got " + score[0] + " out of " + i + "."))));
    }

    static String question(Conversation c, WordBook.Entry e, int i, int n) {
        String q = c.t("'" + e.word + "' என்றால் என்ன?", "what does '" + e.word + "' mean?");
        if (n == 1) return c.t(q, "What does '" + e.word + "' mean?");
        if (i == 0) return c.t("முதல் கேள்வி: ", "First, ") + q;
        if (i == n - 1) return c.t("கடைசி கேள்வி: ", "Last one: ") + q;
        return c.t("அடுத்து: ", "Next, ") + q;
    }

    static String summary(Conversation c, Plan p, int got, int of) {
        String verdict = got == of ? c.t("முழு மதிப்பெண்!", "Perfect score!")
                : got * 2 >= of ? c.t("நன்றாகச் செய்தீர்கள்!", "Nicely done!")
                : c.t("தொடர்ந்து பயிற்சி செய்யுங்கள், வந்துவிடும்.", "Keep practising, you'll get there.");
        return c.t(of + " இல் " + got + " சரி. " + verdict + " மொத்தம் " + p.book.asked + " இல் " + p.book.right + " சரி.",
                "You got " + got + " out of " + of + ". " + verdict + " Overall, " + p.book.right + " out of "
                        + p.book.asked + " right.");
    }

    // ------------------------------------------------------------------ one answer

    /**
     * Judges a reply and hands {@code done} the spoken feedback and whether it counted as right.
     * False when the reply is a new command ("call Ravi") rather than a guess. "What?" or "okay"
     * asks the question once more; "stop", "no" or "not now" run {@code stop} without scoring.
     */
    static boolean answer(Conversation c, Plan p, WordBook.Entry e, String reply, BiConsumer<String, Boolean> done,
                          Runnable stop) {
        return answer(c, p, e, reply, done, stop, false);
    }

    private static boolean answer(Conversation c, Plan p, WordBook.Entry e, String reply, BiConsumer<String, Boolean> done,
                                  Runnable stop, boolean repeated) {
        String spoken = c.original();
        if (!repeated && (AnswerJudge.isRepeat(reply) || AnswerJudge.isRepeat(spoken))) {
            c.ask(c.t("சொல் '" + e.word + "'. அதன் பொருள் என்ன?", "The word is '" + e.word + "'. What does it mean?"),
                    r -> answer(c, p, e, r, done, stop, true));
            return true;
        }
        AnswerJudge.Verdict v = AnswerJudge.judge(reply, spoken, e.word, e.meaning, e.tamil);
        boolean guessed = v == AnswerJudge.Verdict.RIGHT || v == AnswerJudge.Verdict.CLOSE;
        // "enough" is a fine answer for 'adequate', so a reply that matches the meaning is never a stop.
        if (!guessed && (AnswerJudge.isStop(reply) || AnswerJudge.isStop(spoken)
                || AnswerJudge.isDecline(reply) || AnswerJudge.isDecline(spoken))) {
            stop.run();
            return true;
        }
        if (v == AnswerJudge.Verdict.WRONG && AnswerJudge.looksLikeCommand(reply)) return false;
        if (v == AnswerJudge.Verdict.WRONG && p.ai != null) {
            c.progress(c.t("ம்ம், யோசிக்கிறேன்...", "Hmm, let me think about that."), null);
            AtomicBoolean once = new AtomicBoolean();
            p.ai.judge(e.word, e.meaning, reply, ok -> {
                if (!once.compareAndSet(false, true)) return; // a late answer after the time-out
                finish(c, p, e, Boolean.TRUE.equals(ok) ? AnswerJudge.Verdict.RIGHT : AnswerJudge.Verdict.WRONG, done);
            });
            return true;
        }
        finish(c, p, e, v, done);
        return true;
    }

    private static void finish(Conversation c, Plan p, WordBook.Entry e, AnswerJudge.Verdict v, BiConsumer<String, Boolean> done) {
        boolean ok = v == AnswerJudge.Verdict.RIGHT || v == AnswerJudge.Verdict.CLOSE;
        p.book.record(e, ok, p.today);
        p.save.run();
        String feedback;
        switch (v) {
            case RIGHT:
                feedback = praise(c, p.book.asked) + " " + meaning(c, e);
                break;
            case CLOSE:
                feedback = c.t("கிட்டத்தட்ட சரி! சரியாகச் சொன்னால், ", "Close enough! To be exact, ") + meaning(c, e);
                break;
            case DONT_KNOW:
                feedback = c.t("பரவாயில்லை. ", "No problem. ") + meaning(c, e) + example(c, e);
                break;
            default:
                feedback = c.t("இல்லை, அது சரியில்லை. ", "Not quite. ") + meaning(c, e) + example(c, e);
        }
        done.accept(feedback, ok);
    }

    private static String praise(Conversation c, int n) {
        switch (n % 3) {
            case 0: return c.t("மிகச் சரி!", "Spot on!");
            case 1: return c.t("சரி! அருமை.", "Correct! Well done.");
            default: return c.t("சரியான பதில், நல்ல நினைவாற்றல்!", "That's right, great memory!");
        }
    }

    /** "'serendipity' means finding something good by chance." */
    static String meaning(Conversation c, WordBook.Entry e) {
        String m = e.meaning.replaceAll("[.\\s]+$", "");
        return c.t("'" + e.word + "' என்றால் " + (e.tamil.isEmpty() ? m : e.tamil) + ".",
                "'" + e.word + "' means " + m + ".");
    }

    private static String example(Conversation c, WordBook.Entry e) {
        WordOfTheDay.Word w = WordList.find(e.word);
        if (w == null || w.example == null || w.example.isEmpty()) return "";
        return c.t(" உதாரணம்: ", " For example: ") + w.example;
    }

    // ------------------------------------------------------------------ progress

    static void stats(Conversation c, Plan p) {
        WordBook b = p.book;
        int n = b.learned();
        if (n == 0) {
            c.reply(c.t("இன்னும் எந்தச் சொல்லும் கற்கவில்லை. 'இன்றைய சொல்' என்று கேட்டுத் தொடங்குங்கள்!",
                    "You haven't learned any words with me yet. Say 'word of the day' to start!"));
            return;
        }
        int week = b.learnedThisWeek(p.today);
        String latest = b.recent(1).get(0).word;
        StringBuilder sb = new StringBuilder(c.t("நீங்கள் என்னிடம் " + n + " சொற்கள் கற்றிருக்கிறீர்கள், இந்த வாரம் " + week + ". ",
                "You've learned " + n + " word" + (n == 1 ? "" : "s") + " with me, " + week + " this week. "));
        sb.append(c.t("சமீபத்தியது '" + latest + "'. ", "The latest is '" + latest + "'. "));
        if (b.asked == 0) {
            sb.append(c.t("'என் சொற்களில் வினாடி வினா' என்று சொல்லிச் சோதித்துப் பாருங்கள்.",
                    "Say 'quiz me on my words' to test yourself."));
        } else {
            sb.append(c.t("வினாடி வினா மதிப்பெண்: " + b.asked + " இல் " + b.right + ", அதாவது " + b.percent() + " சதவீதம்.",
                    "Your quiz score is " + b.right + " out of " + b.asked + ", that's " + b.percent() + " percent."));
        }
        c.reply(sb.toString());
    }

    static void list(Conversation c, Plan p) {
        List<WordBook.Entry> recent = p.book.recent(POOL);
        if (recent.isEmpty()) {
            stats(c, p);
            return;
        }
        List<String> words = new ArrayList<>();
        for (WordBook.Entry e : recent) words.add(e.word);
        String joined = words.size() == 1 ? words.get(0)
                : String.join(", ", words.subList(0, words.size() - 1)) + c.t(" மற்றும் ", " and ") + words.get(words.size() - 1);
        c.reply(c.t("உங்கள் சமீபத்திய சொற்கள்: " + joined + ".", "Your recent words: " + joined + "."));
    }
}
