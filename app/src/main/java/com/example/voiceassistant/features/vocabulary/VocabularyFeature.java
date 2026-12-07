package com.example.voiceassistant.features.vocabulary;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.utils.Conversation;

/**
 * Teaching Jarvis names it mishears. The user can say: "learn the name Thiruvalluvar",
 * "remember how to spell Kaushik", "learn the name k a u s h i k" (spelled), "add Ezhil to your
 * vocabulary", "teach you a new name" (Jarvis asks which), "what words have you learned",
 * "forget the word Kaushik" (asks first). After learning, Jarvis spells the word back and asks
 * "Is that right?"; "no" lets the user spell it letter by letter.
 *
 * Taught words go to the top of the speech recogniser's hints ({@link Vocabulary#hints}), along
 * with contact names, nicknames, list names, saved places and app names picked up automatically.
 */
public class VocabularyFeature implements Feature {
    @Override
    public String id() {
        return "vocabulary";
    }

    @Override
    public boolean matches(String command) {
        return VocabularyCommands.parse(command) != null;
    }

    /** "remember the name ..." and "learn ..." would otherwise become notes or web searches. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        VocabularyCommands.Parsed p = VocabularyCommands.fromOriginal(c.original(), VocabularyCommands.parse(command));
        WordBook book = new VocabularyStore(c.context());
        Vocabulary.refreshAsync(c.context());
        if (p == null) {
            LearnFlow.ask(c, book);
            return;
        }
        switch (p.type) {
            case LEARN:
                LearnFlow.learn(c, book, VocabularyCommands.phraseAsSpoken(c.original(), p.phrase));
                break;
            case FORGET:
                LearnFlow.forget(c, book, p.phrase);
                break;
            case LIST:
                LearnFlow.list(c, book);
                break;
            case ASK:
            default:
                LearnFlow.ask(c, book);
                break;
        }
    }
}
