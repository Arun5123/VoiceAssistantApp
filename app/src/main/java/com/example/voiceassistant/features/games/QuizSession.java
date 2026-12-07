package com.example.voiceassistant.features.games;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Five questions, the score so far and the wording of every quiz line. Pure Java. */
public final class QuizSession {
    public static final int LENGTH = 5;
    private static final String[] LETTERS_EN = {"A", "B", "C", "D"};
    private static final String[] LETTERS_TA = {"ஏ", "பி", "சி", "டி"};

    public final boolean tamil;
    public final String topic;
    private final List<QuizQuestion> questions;
    private int index;
    private int score;
    /** Unrecognised answers to the current question. */
    public int retries;

    private QuizSession(List<QuizQuestion> questions, boolean tamil, String topic) {
        this.questions = questions;
        this.tamil = tamil;
        this.topic = topic;
    }

    /**
     * Picks {@link #LENGTH} questions on {@code topic} ("" for a mix), topping up from other topics
     * when the topic has too few, avoiding the {@code recent} question texts when possible.
     */
    public static QuizSession create(List<QuizQuestion> bank, String topic, boolean tamil, List<String> recent, Random r) {
        List<QuizQuestion> pool = new ArrayList<>(bank);
        Collections.shuffle(pool, r);
        List<QuizQuestion> chosen = new ArrayList<>();
        // Passes: on-topic & fresh, on-topic, fresh, anything.
        for (int pass = 0; pass < 4 && chosen.size() < LENGTH; pass++) {
            for (QuizQuestion q : pool) {
                if (chosen.size() >= LENGTH) break;
                if (chosen.contains(q)) continue;
                boolean onTopic = topic == null || topic.isEmpty() || q.topic.equals(topic);
                boolean fresh = recent == null || !recent.contains(q.question);
                if ((pass == 0 && onTopic && fresh) || (pass == 1 && onTopic) || (pass == 2 && fresh) || pass == 3) {
                    chosen.add(q);
                }
            }
        }
        List<QuizQuestion> shuffled = new ArrayList<>();
        for (QuizQuestion q : chosen) shuffled.add(q.shuffled(r));
        return new QuizSession(shuffled, tamil, topic == null ? "" : topic);
    }

    public QuizQuestion current() {
        return questions.get(index);
    }

    public int number() {
        return index + 1;
    }

    public int score() {
        return score;
    }

    public int asked() {
        return index;
    }

    public int size() {
        return questions.size();
    }

    /** Records the answer to the current question and moves on. Returns whether it was right. */
    public boolean answer(int choice) {
        boolean right = choice == current().answer;
        if (right) score++;
        index++;
        retries = 0;
        return right;
    }

    public boolean finished() {
        return index >= questions.size();
    }

    public List<String> questionTexts() {
        List<String> out = new ArrayList<>();
        for (QuizQuestion q : questions) out.add(q.question);
        return out;
    }

    // ------------------------------------------------------------------ wording

    private String t(String ta, String en) {
        return tamil ? ta : en;
    }

    public String letter(int i) {
        return (tamil ? LETTERS_TA : LETTERS_EN)[i];
    }

    /** "Question 2. Which planet ...? A: Venus. B: Mars. C: Jupiter. D: Saturn." */
    public String questionText() {
        QuizQuestion q = current();
        StringBuilder sb = new StringBuilder();
        sb.append(t("கேள்வி ", "Question ")).append(number()).append(". ").append(q.question);
        for (int i = 0; i < 4; i++) sb.append(' ').append(letter(i)).append(": ").append(q.options[i]).append('.');
        return sb.toString();
    }

    public String intro(String topicName) {
        String about = topicName == null || topicName.isEmpty() ? "" : topicName;
        return t("சரி, " + (about.isEmpty() ? "" : about + " ") + "வினாடி வினா! " + LENGTH + " கேள்விகள். ஏ, பி, சி, டி அல்லது பதிலைச் சொல்லுங்கள். நிறுத்த, 'நிறுத்து' என்று சொல்லுங்கள். ",
                "Let's play a " + (about.isEmpty() ? "" : about + " ") + "quiz! " + LENGTH
                        + " questions. Say A, B, C, D or the answer itself, and say stop to end the quiz. ");
    }

    /** Spoken after an answer: right, or the correct option. */
    public String feedback(boolean right, QuizQuestion asked, int variant) {
        if (right) {
            String[] en = {"Correct!", "Spot on!", "Well done, that's right!", "Excellent, correct!"};
            String[] ta = {"சரியான பதில்!", "அருமை, சரி!", "சூப்பர், சரியான விடை!", "பிரமாதம், சரி!"};
            return t(ta[variant % ta.length], en[variant % en.length]);
        }
        String which = letter(asked.answer) + ", " + asked.correctOption();
        return t("தவறு. சரியான விடை " + which + ".", "Not quite. The answer is " + which + ".");
    }

    public String skipped(QuizQuestion asked) {
        String which = letter(asked.answer) + ", " + asked.correctOption();
        return t("பரவாயில்லை. சரியான விடை " + which + ".", "No problem. The answer was " + which + ".");
    }

    public String notUnderstood() {
        return t("மன்னிக்கவும், ஏ, பி, சி அல்லது டி என்று சொல்லுங்கள்.",
                "Sorry, please say A, B, C or D.");
    }

    /** The closing line with the score. */
    public String finalText() {
        int total = Math.max(1, asked());
        String scoreText = t(total + " கேள்விகளில் " + score + " சரி.", "You got " + score + " out of " + total + ".");
        String verdict;
        if (score == total && total >= 3) {
            verdict = t("முழு மதிப்பெண்! நீங்கள் ஒரு சாம்பியன்!", "A perfect score! You're a champion!");
        } else if (score * 10 >= total * 6) {
            verdict = t("அருமையான ஆட்டம்!", "Well played!");
        } else {
            verdict = t("நல்ல முயற்சி, அடுத்த முறை இன்னும் அதிகம் பெறலாம்!", "Good try. You'll score more next time!");
        }
        return t("வினாடி வினா முடிந்தது. ", "That's the end of the quiz. ") + scoreText + " " + verdict;
    }

    /** Said when the user stops early. */
    public String stoppedText() {
        if (asked() == 0) return t("சரி, வினாடி வினா நிறுத்தப்பட்டது.", "Okay, quiz stopped.");
        return t("சரி, நிறுத்துகிறேன். " + asked() + " கேள்விகளில் " + score + " சரி.",
                "Okay, stopping the quiz. You got " + score + " out of " + asked() + ".");
    }

    /** Spoken name of a bank topic. */
    public static String topicName(String topic, boolean tamil) {
        switch (topic == null ? "" : topic) {
            case "science": return tamil ? "அறிவியல்" : "science";
            case "india": return tamil ? "இந்தியா" : "India";
            case "tamilnadu": return tamil ? "தமிழ்நாடு" : "Tamil Nadu";
            case "world": return tamil ? "உலகம்" : "world";
            case "general": return tamil ? "பொது அறிவு" : "general knowledge";
            case "tamil": return tamil ? "தமிழ்" : "Tamil";
            default: return "";
        }
    }
}
