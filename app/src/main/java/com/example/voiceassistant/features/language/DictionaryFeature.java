package com.example.voiceassistant.features.language;


import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.assist.LanguageTools;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * English dictionary help: "meaning of serendipity", "define ubiquitous", "what does procrastinate
 * mean", "synonyms for happy", "opposite of brave", "spell necessary", "how do you pronounce
 * Worcestershire", "word of the day", "teach me a new word". Free keyless APIs (dictionaryapi.dev,
 * Datamuse); only the looked-up word is sent.
 */
public class DictionaryFeature implements Feature {
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final MainThread MAIN = MainThread.get();
    private static final long TAMIL_TIMEOUT_MS = 15_000;

    @Override
    public String id() {
        return "dictionary";
    }

    @Override
    public boolean matches(String command) {
        LanguageCommands.Command cmd = LanguageCommands.parse(command);
        return cmd != null && cmd.type != LanguageCommands.Type.TRANSLATE;
    }

    /** Early pass: looked-up words can be "alarm", "call", "message", "schedule"... */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        LanguageCommands.Command cmd = LanguageCommands.parse(command);
        if (cmd == null || cmd.type == LanguageCommands.Type.TRANSLATE) {
            c.reply(c.t("மன்னிக்கவும், எந்தச் சொல் என்று புரியவில்லை.", "Sorry, I didn't catch the word."));
            return;
        }
        boolean tamil = c.tamil();
        switch (cmd.type) {
            case WORD_OF_DAY: {
                WordOfTheDay.Word w = WordOfTheDay.forDay(LocalDate.now().toEpochDay());
                // The evening word quiz asks about the words the user has heard.
                com.example.voiceassistant.features.wordquiz.WordQuiz.remember(c.context(), w.word, w.meaning);
                c.reply(tamil ? WordOfTheDay.tamil(w, "இன்றைய சொல்") : WordOfTheDay.english(w, "Today's word is"));
                return;
            }
            case NEW_WORD: {
                WordOfTheDay.Word w = WordOfTheDay.random(System.nanoTime() / 1000);
                // The evening word quiz asks about the words the user has heard.
                com.example.voiceassistant.features.wordquiz.WordQuiz.remember(c.context(), w.word, w.meaning);
                c.reply(tamil ? WordOfTheDay.tamil(w, "புதிய சொல்") : WordOfTheDay.english(w, "Here's a new word:"));
                return;
            }
            case SPELL:
                c.reply(DictionaryText.spellReply(cmd.text, tamil));
                return;
            case PRONOUNCE:
                pronounce(c, cmd.text, tamil);
                return;
            case SYNONYMS:
            case ANTONYMS:
                related(c, cmd.text, cmd.type == LanguageCommands.Type.ANTONYMS, tamil);
                return;
            default:
                define(c, cmd.text, tamil);
        }
    }

    private void define(Conversation c, String word, boolean tamil) {
        background(c, () -> {
            DictionaryClient.Lookup lookup = DictionaryClient.meanings(word);
            String english = DictionaryText.meaningReply(word, lookup.senses);
            MAIN.post(() -> {
                if (lookup.offline) {
                    c.reply(offline(c));
                } else if (english.isEmpty()) {
                    c.reply(c.t("மன்னிக்கவும், அகராதியில் '" + word + "' என்ற சொல் கிடைக்கவில்லை.",
                            "Sorry, I couldn't find '" + word + "' in the dictionary."));
                } else if (!tamil) {
                    c.reply(english);
                } else {
                    tamilMeaning(c, word, english);
                }
            });
        });
    }

    /** Tamil replies: the Tamil word for it plus the definition translated on the device. */
    private void tamilMeaning(Conversation c, String word, String english) {
        boolean[] done = {false};
        Runnable timeout = () -> {
            if (done[0]) return;
            done[0] = true;
            c.reply(english);
        };
        MAIN.postDelayed(timeout, TAMIL_TIMEOUT_MS);
        LanguageTools.translate(word, true, (tamilWord, ok1) ->
                LanguageTools.translate(english, true, (tamilDef, ok2) -> MAIN.post(() -> {
                    if (done[0]) return;
                    done[0] = true;
                    MAIN.removeCallbacks(timeout);
                    if (!ok2) {
                        c.reply(english);
                        return;
                    }
                    String head = ok1 && !tamilWord.equalsIgnoreCase(word)
                            ? word + " — தமிழில்: " + tamilWord + ". " : "";
                    c.reply(head + "பொருள்: " + tamilDef);
                })));
    }

    private void related(Conversation c, String word, boolean antonyms, boolean tamil) {
        background(c, () -> {
            DictionaryClient.Lookup lookup = DictionaryClient.related(word, antonyms);
            List<String> words = antonyms ? lookup.antonyms : lookup.synonyms;
            String text = DictionaryText.relatedReply(word, words, antonyms, tamil);
            MAIN.post(() -> c.reply(lookup.offline ? offline(c) : text));
        });
    }

    private void pronounce(Conversation c, String word, boolean tamil) {
        background(c, () -> {
            String arpabet = DictionaryClient.pronunciation(word);
            // Offline or unknown: the phone's voice still says the word itself.
            String text = DictionaryText.pronounceReply(word, arpabet == null ? "" : arpabet, tamil);
            MAIN.post(() -> c.reply(text));
        });
    }

    /** Runs a lookup off the main thread; an unexpected error still ends the turn with one reply. */
    private static void background(Conversation c, Runnable work) {
        EXECUTOR.execute(() -> {
            try {
                work.run();
            } catch (RuntimeException e) {
                MAIN.post(() -> c.reply(c.t("மன்னிக்கவும், அந்தச் சொல்லைத் தேடும்போது ஏதோ தவறு நடந்தது.",
                        "Sorry, something went wrong while looking that up.")));
            }
        });
    }

    private static String offline(Conversation c) {
        return c.t("மன்னிக்கவும், அகராதியை அணுக இணைய இணைப்பு தேவை. சிறிது நேரம் கழித்து முயற்சிக்கவும்.",
                "Sorry, I need the internet to look that up. Please try again in a moment.");
    }
}
