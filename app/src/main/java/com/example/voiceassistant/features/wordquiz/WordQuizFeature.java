package com.example.voiceassistant.features.wordquiz;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

/**
 * Word quiz: the day after hearing a word of the day, at 7 PM Jarvis asks "Quick quiz! Yesterday's
 * word was 'serendipity'. What does it mean?" and offers a new word. Voice: "quiz me on my words",
 * "test my vocabulary" (up to five questions over the last seven words), "how many words have I
 * learned", "which words have I learned", "stop / start the evening word quiz" ("stop the word
 * quiz" as a new command also turns the evening question off). During a quiz: "what?" repeats the
 * question, "not now" / "stop" ends it without scoring.
 */
public class WordQuizFeature implements Feature {
    @Override
    public String id() {
        return "wordquiz";
    }

    @Override
    public boolean matches(String command) {
        return WordQuizCommands.parse(command) != null;
    }

    /** Early pass: the games feature takes any "quiz me" / "test me". */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        WordQuizCommands.Type type = WordQuizCommands.parse(command);
        if (type == null) {
            c.reply(c.t("மன்னிக்கவும், புரியவில்லை.", "Sorry, I didn't catch that."));
            return;
        }
        switch (type) {
            case ON:
            case OFF: {
                boolean on = type == WordQuizCommands.Type.ON;
                WordQuiz.setOn(c.context(), on);
                c.reply(on ? c.t("சரி, முந்தைய நாள் கற்ற சொல்லைப் பற்றி மாலை 7 மணிக்குக் கேட்கிறேன்.",
                                "Okay, I'll quiz you on the day's word around 7 every evening.")
                        : c.t("சரி, மாலை வினாடி வினாவை நிறுத்தினேன். 'என் சொற்களில் வினாடி வினா' என்று எப்போது வேண்டுமானாலும் கேட்கலாம்.",
                                "Okay, no more evening word quizzes. You can still say 'quiz me on my words' any time."));
                return;
            }
            case STATS:
                QuizFlow.stats(c, WordQuiz.plan(c.context().getApplicationContext()));
                return;
            case LIST:
                QuizFlow.list(c, WordQuiz.plan(c.context().getApplicationContext()));
                return;
            default:
                QuizFlow.round(c, WordQuiz.plan(c.context().getApplicationContext()));
        }
    }
}
