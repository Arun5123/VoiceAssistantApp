package com.example.voiceassistant.features.vocabulary;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Application;

import com.example.voiceassistant.assist.FakeConversation;
import com.example.voiceassistant.utils.ConfigManager;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.List;

/**
 * Teaching Jarvis a name on Robolectric with the real store: learn and confirm the spelling, fix
 * it, decline, forget (asks first), an unrelated reply, and building the recogniser hints with no
 * contacts or call-log permission.
 */
@RunWith(RobolectricTestRunner.class)
public class VocabularyConversationTest {
    private Application app;
    private FakeConversation c;
    private final VocabularyFeature feature = new VocabularyFeature();

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        c = new FakeConversation(app);
    }

    /** The user says a command (SpeechProcessor keeps what was said as the original). */
    private void say(String command) {
        assertFalse(c.user(command)); // nothing pending: sets the spoken original
        assertTrue(command, feature.matches(command));
        feature.handle(c, command);
    }

    private List<String> taught() {
        return new VocabularyStore(app).words();
    }

    @Test
    public void learnsANameAfterTheSpellingIsConfirmed() {
        say("learn the name kaushik");
        assertEquals("Got it: Kaushik, spelled K, A, U, S, H, I, K. Is that right?", c.last());
        assertTrue(c.user("yes"));
        assertEquals("Great, I'll listen out for Kaushik from now on.", c.last());
        assertEquals(List.of("Kaushik"), taught());
        assertTrue(Vocabulary.refresh(app).contains("Kaushik"));
    }

    @Test
    public void noAsksForTheSpellingAndFixesIt() {
        say("learn the name kaushik");
        assertTrue(c.user("no"));
        assertEquals("Please spell it for me, letter by letter.", c.last());
        assertTrue(c.user("k o u s h i k"));
        assertTrue(c.last(), c.last().startsWith("Thanks. I've saved it as Koushik"));
        assertEquals(List.of("Koushik"), taught());
    }

    @Test
    public void whichNameNoIsMaybeLaterAndUnrelatedRunsAsACommand() {
        say("teach you a new name");
        assertTrue(c.last(), c.last().startsWith("Sure. Which name or word should I learn?"));
        assertTrue(c.user("no"));
        assertEquals("Okay, maybe later.", c.last());

        say("teach you a new name");
        assertFalse(c.user("what is the weather like in chennai today"));
        assertTrue(taught().isEmpty());
    }

    @Test
    public void forgetAsksFirst() {
        say("learn the name kaushik");
        c.user("yes");
        say("forget the word kaushik");
        assertEquals("Shall I forget Kaushik?", c.last());
        assertTrue(c.user("no"));
        assertEquals("Okay, I'll keep it.", c.last());
        assertEquals(List.of("Kaushik"), taught());
        say("forget the word kaushik");
        assertTrue(c.user("yes, forget it"));
        assertTrue(taught().isEmpty());
    }

    @Test
    public void spellingQuestionUnrelatedReplyRunsAsACommand() {
        say("learn the name kaushik");
        assertFalse(c.user("call amma on her mobile number now"));
    }

    @Test
    public void hintsWithoutContactsPermissionStillWork() {
        ConfigManager.setOwnerName(app, "Arun");
        List<String> hints = Vocabulary.refresh(app); // no READ_CONTACTS / READ_CALL_LOG granted
        assertTrue(hints.toString(), hints.contains("Jarvis"));
        assertTrue(hints.toString(), hints.contains("Arun"));
        say("what words have you learned");
        assertTrue(c.last(), c.last().endsWith("Want to teach me one now?"));
        assertTrue(c.user("no"));
        assertFalse(c.waiting());
    }
}
