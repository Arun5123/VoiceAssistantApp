package com.example.voiceassistant.features.language;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class LanguageTextTest {
    @Test
    public void spellsLetters() {
        assertEquals("N, E, C, E, S, S, A, R, Y", WordSounds.spell("necessary"));
        assertEquals("G, I, V, E, space, U, P", WordSounds.spell("give  up"));
        assertEquals("D, O, N, apostrophe, T", WordSounds.spell("don't"));
        assertEquals("Necessary is spelled: N, E, C, E, S, S, A, R, Y.", DictionaryText.spellReply("necessary", false));
    }

    @Test
    public void respellsArpabet() {
        assertEquals("WOOS-tuh-sher", WordSounds.respell("W UH1 S T AH0 SH ER0"));
        assertEquals("NEH-suh-seh-ree", WordSounds.respell("N EH1 S AH0 S EH0 R IY0"));
        assertEquals("yoo-BIH-kwih-tuhs", WordSounds.respell("Y UW0 B IH1 K W IH0 T AH0 S"));
        assertEquals("kat", WordSounds.respell("K AE1 T"));
        assertEquals("ih-LEH-guhnt", WordSounds.respell("IH0 L EH1 G AH0 N T"));
        assertEquals("AH-pruhn", WordSounds.respell("AA1 P R AH0 N"));
        assertEquals("ehks-TREEM", WordSounds.respell("EH0 K S T R IY1 M"));
        assertEquals("", WordSounds.respell("XX YY"));
        assertEquals("", WordSounds.respell(""));
        assertEquals("N EH1 S", WordSounds.pronFromTag("pron:N EH1 S "));
        assertNull(WordSounds.pronFromTag("adj"));
    }

    @Test
    public void pronounceReply() {
        String r = DictionaryText.pronounceReply("worcestershire", "W UH1 S T AH0 SH ER0", false);
        assertEquals("Worcestershire is said in 3 parts: woos, tuh, sher. The stress is on 'woos'. All together: worcestershire.", r);
        assertEquals("It's pronounced: quinoa.", DictionaryText.pronounceReply("quinoa", "", false));
        assertTrue(DictionaryText.pronounceReply("cat", "K AE1 T", false).startsWith("Cat is one syllable: kat."));
        assertTrue(DictionaryText.pronounceReply("cat", "K AE1 T", true).contains("உச்சரிப்பு"));
    }

    @Test
    public void meaningReplyCoversTwoPartsOfSpeech() {
        List<DictionaryText.Sense> senses = Arrays.asList(
                new DictionaryText.Sense("verb", "To delay taking action; to wait until later.", ""),
                new DictionaryText.Sense("verb", "To put off.", "He procrastinated until the last minute."),
                new DictionaryText.Sense("noun", "A delay.", ""));
        assertEquals("Procrastinate, a verb: To delay taking action; to wait until later. As a noun, it means: a delay."
                + " For example: He procrastinated until the last minute.", DictionaryText.meaningReply("procrastinate", senses));
        assertEquals("", DictionaryText.meaningReply("x", new ArrayList<>()));
    }

    @Test
    public void datamuseDefinitions() {
        DictionaryText.Sense s = DictionaryText.fromDatamuseDef("adj\tBeing everywhere at once. ");
        assertNotNull(s);
        assertEquals("adjective", s.partOfSpeech);
        assertEquals("Being everywhere at once.", s.definition);
        assertTrue(DictionaryText.meaningReply("ubiquitous", Arrays.asList(s)).startsWith("Ubiquitous, an adjective: "));
    }

    @Test
    public void relatedWords() {
        List<String> merged = DictionaryText.mergeWords("happy", 4, Arrays.asList("Glad", "happy", "joyful"),
                Arrays.asList("glad", "content", "bright", "elysian"));
        assertEquals(Arrays.asList("glad", "joyful", "content", "bright"), merged);
        assertEquals("Some words that mean happy: glad, joyful, content and bright.",
                DictionaryText.relatedReply("happy", merged, false, false));
        assertEquals("The opposite of brave is timid. Other opposites: cautious and fearful.",
                DictionaryText.relatedReply("brave", Arrays.asList("timid", "cautious", "fearful"), true, false));
        assertEquals("Another word for big is large.", DictionaryText.relatedReply("big", Arrays.asList("large"), false, false));
        assertTrue(DictionaryText.relatedReply("zzz", new ArrayList<>(), true, false).startsWith("Sorry"));
    }

    @Test
    public void translationReplies() {
        Languages.Language hi = Languages.find("hindi");
        assertEquals("In Hindi: नमस्ते", Languages.translationReply(hi, "नमस्ते", false));
        assertEquals("இந்தி மொழியில்: नमस्ते", Languages.translationReply(hi, "नमस्ते", true));
        assertEquals("தமிழில்: வணக்கம்", Languages.translationReply(Languages.find("tamil"), "வணக்கம்", true));
        assertEquals("In Haitian Creole: bonjou", Languages.translationReply(Languages.find("haitian creole"), "bonjou", false));
        assertEquals("fa", Languages.find("Farsi language").code);
        assertNull(Languages.find("klingon"));
        assertNull(Languages.find("malayalam").code);
    }

    @Test
    public void wordOfTheDay() {
        assertTrue(WordOfTheDay.size() >= 60);
        Set<String> seen = new HashSet<>();
        for (int d = 0; d < WordOfTheDay.size(); d++) seen.add(WordOfTheDay.forDay(20000 + d).word);
        assertEquals("every word appears once per cycle", WordOfTheDay.size(), seen.size());
        assertEquals(WordOfTheDay.forDay(20391).word, WordOfTheDay.forDay(20391).word);
        for (WordOfTheDay.Word w : WordOfTheDay.WORDS) {
            assertTrue(w.word, !w.tamil.isEmpty() && !w.meaning.isEmpty() && !w.example.isEmpty());
        }
        WordOfTheDay.Word w = WordOfTheDay.WORDS.get(0);
        assertEquals("Today's word is 'diligent', an adjective meaning hard-working and careful. For example: "
                + "She is a diligent student who never misses a class.", WordOfTheDay.english(w, "Today's word is"));
        assertTrue(WordOfTheDay.tamil(w, "இன்றைய சொல்").contains("விடாமுயற்சி"));
        assertNotNull(WordOfTheDay.random(-5));
    }
}
