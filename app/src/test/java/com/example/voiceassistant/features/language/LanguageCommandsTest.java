package com.example.voiceassistant.features.language;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LanguageCommandsTest {
    private static LanguageCommands.Command p(String s) {
        return LanguageCommands.parse(s);
    }

    private static void translate(String cmd, String text, String code, String name) {
        LanguageCommands.Command c = p(cmd);
        assertEquals(cmd, LanguageCommands.Type.TRANSLATE, c.type);
        assertEquals(cmd, text, c.text);
        assertEquals(cmd, code, c.language.code);
        assertEquals(cmd, name, c.language.name);
    }

    private static void word(String cmd, LanguageCommands.Type type, String text) {
        LanguageCommands.Command c = p(cmd);
        assertEquals(cmd, type, c == null ? null : c.type);
        assertEquals(cmd, text, c.text);
    }

    @Test
    public void translations() {
        translate("translate good morning to hindi", "good morning", "hi", "hindi");
        translate("how do you say thank you in malayalam", "thank you", null, "malayalam");
        translate("what is how are you in french", "how are you", "fr", "french");
        translate("say i love you in telugu", "i love you", "te", "telugu");
        translate("translate where is the bus stand to tamil", "where is the bus stand", "ta", "tamil");
        translate("translate where is the bus stand into tamil language", "where is the bus stand", "ta", "tamil");
        translate("can you translate call me later to kannada", "call me later", "kn", "kannada");
        translate("jarvis translate to german good night", "good night", "de", "german");
        translate("what's the hindi word for water", "water", "hi", "hindi");
        translate("what is the meaning of serendipity in tamil", "serendipity", "ta", "tamil");
        translate("how would i say where is the hospital in arabic please", "where is the hospital", "ar", "arabic");
        translate("translate hello to haitian creole", "hello", "ht", "haitian creole");
        translate("how to say sorry in japanese", "sorry", "ja", "japanese");
    }

    @Test
    public void unsupportedLanguagesAreStillRecognised() {
        LanguageCommands.Command c = p("translate good morning to punjabi");
        assertFalse(c.language.supported());
        assertEquals("Punjabi", c.language.displayName());
    }

    @Test
    public void dictionaryCommands() {
        word("meaning of serendipity", LanguageCommands.Type.DEFINE, "serendipity");
        word("what is the meaning of the word alarm", LanguageCommands.Type.DEFINE, "alarm");
        word("define ubiquitous", LanguageCommands.Type.DEFINE, "ubiquitous");
        word("what does procrastinate mean", LanguageCommands.Type.DEFINE, "procrastinate");
        word("what's the definition of give up", LanguageCommands.Type.DEFINE, "give up");
        word("synonyms for happy", LanguageCommands.Type.SYNONYMS, "happy");
        word("what is another word for big", LanguageCommands.Type.SYNONYMS, "big");
        word("give me a synonym of quick", LanguageCommands.Type.SYNONYMS, "quick");
        word("opposite of brave", LanguageCommands.Type.ANTONYMS, "brave");
        word("what's the opposite of ancient", LanguageCommands.Type.ANTONYMS, "ancient");
        word("antonyms for generous", LanguageCommands.Type.ANTONYMS, "generous");
        word("spell necessary", LanguageCommands.Type.SPELL, "necessary");
        word("how do you spell accommodation", LanguageCommands.Type.SPELL, "accommodation");
        word("what is the spelling of rhythm", LanguageCommands.Type.SPELL, "rhythm");
        word("how do you pronounce worcestershire", LanguageCommands.Type.PRONOUNCE, "worcestershire");
        word("pronunciation of quinoa", LanguageCommands.Type.PRONOUNCE, "quinoa");
        word("word of the day", LanguageCommands.Type.WORD_OF_DAY, "");
        word("what's today's word of the day", LanguageCommands.Type.WORD_OF_DAY, "");
        word("teach me a new word", LanguageCommands.Type.NEW_WORD, "");
    }

    @Test
    public void doesNotStealOtherCommands() {
        String[] others = {
                "what is the weather in chennai", "what time is it in london", "what is 5 dollars in rupees",
                "call amma", "send a message to ravi", "set an alarm for 6", "what is the meaning of life",
                "who is the prime minister of india", "translate", "how are you", "speak in tamil",
                "what is the capital of france", "open spotify", "define", "say hello",
                "what does this button do", "spell check my notes now please today", "word", "meaning",
                "remind me to learn a new word", "what is the population of japan",
        };
        for (String o : others) assertNull(o, p(o));
    }

    @Test
    public void translationWithoutTextAsksForIt() {
        translate("translate to hindi", "", "hi", "hindi");
        translate("translate this to french", "", "fr", "french");
        translate("how do you say time in hindi", "time", "hi", "hindi");
    }

    @Test
    public void replyLanguageRequestsAreNotTranslations() {
        String[] others = {
                "what's the news in tamil", "what is the weather in hindi", "what is the latest news in tamil",
                "say it in tamil", "say that again in hindi", "what is it in french", "what does that word mean",
        };
        for (String o : others) assertNull(o, p(o));
    }

    @Test
    public void cleanStripsFillers() {
        assertEquals("translate hi to hindi", LanguageCommands.clean("Jarvis, please translate hi to Hindi please"));
        assertEquals("the meaning of zeal", LanguageCommands.clean("tell me the meaning of zeal"));
        assertTrue(p("could you tell me the meaning of zeal") != null);
    }
}
