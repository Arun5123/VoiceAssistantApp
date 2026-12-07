package com.example.voiceassistant.features.vocabulary;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Review tests: the learn/forget conversations answered the way people really answer, with the
 * app's own yes/no word lists (copied from SpeechProcessor), where "that's not right" contains
 * "right" and "yes, forget it" contains "forget it".
 */
public class LearnFlowAnswersTest {
    /** Like LearnFlowTest.Fake, but yes/no behave like SpeechProcessor's. */
    static final class RealFake implements Conversation {
        private static final Pattern YES = TextMatcher.keywords("yes", "yeah", "yep", "yup", "ya", "yah", "ok", "okay",
                "sure", "confirm", "go ahead", "do it", "do that", "please do", "yes please", "of course", "absolutely",
                "definitely", "certainly", "alright", "all right", "fine", "correct", "right", "proceed", "go on", "carry on",
                "let's go", "lets go", "why not", "sounds good", "perfect", "great", "sure thing", "go for it", "please",
                "ஆம்", "ஆமா", "சரி", "ஓகே", "பண்ணு", "செய்", "கண்டிப்பா", "கண்டிப்பாக", "அனுப்பு", "போடு", "ஆமாம்");
        private static final Pattern NO = TextMatcher.keywords("no", "nope", "nah", "cancel", "don't", "dont", "do not",
                "stop", "not now", "not yet", "later", "leave it", "never mind", "nevermind", "not needed", "no need",
                "skip it", "forget it", "வேண்டாம்", "வேணாம்", "இல்லை", "இல்ல", "நிறுத்து", "கேன்சல்", "பிறகு", "அப்புறம்");

        final List<String> said = new ArrayList<>();
        private Reply pending;
        private String original;

        /** The user speaks: the handler gets the text lower-cased with punctuation gone, as route() passes it. */
        boolean user(String text) {
            original = text;
            Reply p = pending;
            pending = null;
            return p != null && p.handle(TextMatcher.normalize(text));
        }

        String last() { return said.isEmpty() ? "" : said.get(said.size() - 1); }
        boolean waiting() { return pending != null; }

        @Override public Context context() { return null; }
        @Override public boolean tamil() { return false; }
        @Override public String t(String tamil, String english) { return english; }
        @Override public void reply(String text) { said.add(text); }
        @Override public void say(String text, boolean keep, Runnable after) { said.add(text); if (after != null) after.run(); }
        @Override public void progress(String text, Runnable after) { said.add(text); if (after != null) after.run(); }
        @Override public void ask(String q, Reply handler) { said.add(q); pending = handler; }
        @Override public void launchAndEnd(boolean launched, String message) { said.add(message); }
        @Override public String original() { return original; }
        @Override public boolean isYes(String r) { return !TextMatcher.contains(r, NO) && TextMatcher.contains(r, YES); }
        @Override public boolean isNo(String r) { return TextMatcher.contains(r, NO); }
    }

    private static LearnFlowTest.Book book(String... words) {
        LearnFlowTest.Book b = new LearnFlowTest.Book();
        for (int i = words.length - 1; i >= 0; i--) b.add(words[i]);
        return b;
    }

    @Test
    public void thatsNotRightAsksForTheSpelling() {
        RealFake c = new RealFake();
        LearnFlowTest.Book b = book();
        LearnFlow.learn(c, b, "Kaushik");
        assertTrue(c.user("That's not right."));
        assertEquals("Please spell it for me, letter by letter.", c.last());
        assertTrue(c.user("wrong"));
        assertEquals("Say each letter on its own, like K, A, U.", c.last());
        assertTrue(c.user("still wrong"));
        assertEquals("Okay, I'll keep it as Kaushik for now.", c.last());
        assertFalse(c.waiting());
        assertEquals(Arrays.asList("Kaushik"), b.words());
    }

    @Test
    public void wrongAsksForTheSpelling() {
        for (String answer : new String[]{"wrong", "No, that's wrong", "not quite", "that's incorrect"}) {
            RealFake c = new RealFake();
            LearnFlow.learn(c, book(), "Kaushik");
            assertTrue(answer, c.user(answer));
            assertEquals(answer, "Please spell it for me, letter by letter.", c.last());
        }
    }

    @Test
    public void yesWhenAskedToSpellKeepsTheWord() {
        for (String answer : new String[]{"yes", "Actually it's correct", "okay", "it's fine"}) {
            RealFake c = new RealFake();
            LearnFlowTest.Book b = book();
            LearnFlow.learn(c, b, "Kaushik");
            c.user("no");
            assertTrue(answer, c.user(answer));
            assertEquals(answer, "Okay, I'll keep it as Kaushik.", c.last());
            assertEquals(answer, Arrays.asList("Kaushik"), b.words());
            assertFalse(c.waiting());
        }
    }

    @Test
    public void neverMindAnyCase() {
        RealFake c = new RealFake();
        LearnFlowTest.Book b = book();
        LearnFlow.learn(c, b, "Kaushik");
        c.user("no");
        assertTrue(c.user("Never mind"));
        assertEquals(Arrays.asList("Kaushik"), b.words());
    }

    @Test
    public void sayingTheWordAgainReplacesIt() {
        RealFake c = new RealFake();
        LearnFlowTest.Book b = book();
        LearnFlow.learn(c, b, "Kousik");
        c.user("no");
        assertTrue(c.user("Kaushik"));
        assertEquals(Arrays.asList("Kaushik"), b.words());
    }

    @Test
    public void spelledAnswerKeepsDoubleLetters() {
        RealFake c = new RealFake();
        LearnFlowTest.Book b = book();
        LearnFlow.learn(c, b, "Thiruvaluvar");
        c.user("no");
        assertTrue(c.user("T H I R U V A double L U V A R"));
        assertEquals(Arrays.asList("Thiruvalluvar"), b.words());
    }

    @Test
    public void yesToWhichWordDoesNotLearnYes() {
        RealFake c = new RealFake();
        LearnFlowTest.Book b = book();
        LearnFlow.ask(c, b);
        assertTrue(c.user("yes"));
        assertTrue(b.words().isEmpty());
        assertTrue(c.last(), c.waiting());
        assertTrue(c.user("Kaushik"));
        assertEquals(Arrays.asList("Kaushik"), b.words());
    }

    @Test
    public void yesTwiceToWhichWordEnds() {
        RealFake c = new RealFake();
        LearnFlowTest.Book b = book();
        LearnFlow.ask(c, b);
        assertTrue(c.user("okay"));
        assertTrue(c.user("sure"));
        assertFalse(c.waiting());
        assertTrue(b.words().isEmpty());
    }

    @Test
    public void tamilYesToWhichWordDoesNotLearnIt() {
        RealFake c = new RealFake();
        LearnFlowTest.Book b = book();
        LearnFlow.ask(c, b);
        assertTrue(c.user("சரி"));
        assertTrue(b.words().isEmpty());
        assertTrue(c.waiting());
        assertTrue(c.user("கௌஷிக்"));
        assertEquals(Arrays.asList("கௌஷிக்"), b.words());
    }

    @Test
    public void whichWordAnswersWithLeadIns() {
        String[][] cases = {
                {"It's Kaushik", "Kaushik"},
                {"the name is Thiruvalluvar", "Thiruvalluvar"},
                {"yes, Ezhil", "Ezhil"},
                {"okay k a u s h i k", "Kaushik"},
        };
        for (String[] t : cases) {
            RealFake c = new RealFake();
            LearnFlowTest.Book b = book();
            LearnFlow.ask(c, b);
            assertTrue(t[0], c.user(t[0]));
            assertEquals(t[0], Arrays.asList(t[1]), b.words());
        }
    }

    @Test
    public void yesForgetItDeletes() {
        for (String answer : new String[]{"yes forget it", "Yes, forget it.", "forget it", "yes", "remove it", "delete it please"}) {
            RealFake c = new RealFake();
            LearnFlowTest.Book b = book("Kaushik");
            LearnFlow.forget(c, b, "kaushik");
            assertTrue(answer, c.user(answer));
            assertEquals(answer, "Okay, I've forgotten Kaushik.", c.last());
            assertTrue(answer, b.words().isEmpty());
        }
    }

    @Test
    public void dontForgetItKeeps() {
        for (String answer : new String[]{"no", "don't forget it", "no keep it", "leave it"}) {
            RealFake c = new RealFake();
            LearnFlowTest.Book b = book("Kaushik");
            LearnFlow.forget(c, b, "kaushik");
            assertTrue(answer, c.user(answer));
            assertEquals(answer, "Okay, I'll keep it.", c.last());
            assertEquals(answer, 1, b.words().size());
        }
    }

    @Test
    public void unrelatedReplyToForgetRunsAsCommand() {
        RealFake c = new RealFake();
        LearnFlowTest.Book b = book("Kaushik");
        LearnFlow.forget(c, b, "kaushik");
        assertFalse(c.user("what's the weather in Madurai"));
        assertEquals(1, b.words().size());
    }

    @Test
    public void listCountsAutomaticNamesWithoutTheWakeWord() {
        RealFake c = new RealFake();
        LearnFlowTest.Book b = book("Kaushik");
        b.auto = Arrays.asList("Jarvis", "Amma", "Ravi Kumar", "WhatsApp");
        LearnFlow.list(c, b);
        assertEquals("You've taught me 1 word: Kaushik. I also listen out for 3 names from your contacts, apps and lists,"
                + " like Amma, Ravi Kumar and WhatsApp.", c.last());
    }

    @Test
    public void listWithOnlyTheWakeWordSaysNothingAutomatic() {
        RealFake c = new RealFake();
        LearnFlowTest.Book b = book("Kaushik");
        b.auto = Arrays.asList("Jarvis");
        LearnFlow.list(c, b);
        assertEquals("You've taught me 1 word: Kaushik.", c.last());
    }

    @Test
    public void everyQuestionEndsAfterAnAnswer() {
        // learn -> yes ends; learn -> no -> spelled ends; forget -> yes ends; list(empty) -> no ends.
        RealFake c = new RealFake();
        LearnFlowTest.Book b = book();
        LearnFlow.learn(c, b, "Kaushik");
        c.user("yes");
        assertFalse(c.waiting());
        LearnFlow.learn(c, b, "Ezhil");
        c.user("no");
        c.user("e z h i l");
        assertFalse(c.waiting());
        LearnFlow.forget(c, b, "ezhil");
        c.user("yes");
        assertFalse(c.waiting());
        LearnFlowTest.Book empty = book();
        LearnFlow.list(c, empty);
        c.user("no thanks");
        assertFalse(c.waiting());
    }
}
