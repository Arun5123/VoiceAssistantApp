package com.example.voiceassistant.assist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.services.VoiceAssistantService;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class InteractionTextTest {
    @Test
    public void fixesSpokenGrammarSlips() {
        assertEquals("He doesn't know the address.", TextPolisher.correct("he don't know the address"));
        assertEquals("Did you eat lunch?", TextPolisher.correct("did you ate lunch"));
        assertEquals("I didn't go to the office this morning.", TextPolisher.correct("i didn't went to office today morning"));
        assertEquals("She has a meeting at 4.", TextPolisher.correct("she have a meeting at 4"));
        assertEquals("Did he have the keys?", TextPolisher.correct("did he have the keys"));
        assertEquals("Does she have the file?", TextPolisher.correct("does she has the file"));
        assertEquals("They were waiting for you.", TextPolisher.correct("they was waiting for you"));
        assertEquals("I will reach home by 7.", TextPolisher.correct("i will reached home by 7"));
        assertEquals("Tell him I am coming home.", TextPolisher.correct("tell to him i am coming to home"));
        assertEquals("One of my friends told me that.", TextPolisher.correct("one of my friend said me that"));
        assertEquals("Please get back to me as soon as possible.", TextPolisher.correct("please revert back asap"));
    }

    @Test
    public void rephrasesUpdatesAboutYourself() {
        assertEquals("Just to let you know, I will reach home by 7 this evening.",
                TextPolisher.polite("I will reach home by 7 this evening."));
        assertEquals("I'll reach home by 7 this evening.", TextPolisher.casual("I will reach home by 7 this evening."));
    }

    @Test
    public void sameWordsIgnoresCapitalsAndPunctuation() {
        assertTrue(MessageFlow.sameWords("I will come tomorrow.", "i will come tomorrow"));
        assertFalse(MessageFlow.sameWords("Could you please send it?", "send it"));
    }

    @Test
    public void matchesSpokenAppNames() {
        List<String> apps = Arrays.asList("WhatsApp", "Instagram", "Gmail", "Messages");
        assertEquals("WhatsApp", NotificationFlow.matchApp("read whats app", null, apps));
        assertEquals("Instagram", NotificationFlow.matchApp("insta", null, apps));
        assertEquals("Gmail", NotificationFlow.matchApp("the mail ones", null, apps));
        assertEquals("Messages", NotificationFlow.matchApp("my sms", null, apps));
        assertEquals("Instagram", NotificationFlow.matchApp("the second one", null, apps));
        assertNull(NotificationFlow.matchApp("what's the weather", null, apps));
    }

    @Test
    public void matchesSpokenMailAccounts() {
        List<String> accounts = Arrays.asList("arun.kumar@gmail.com", "arunkumar.k@certusone.in");
        assertEquals("arunkumar.k@certusone.in", EmailFlow.matchAccount("the certus one account", accounts));
        assertEquals("arun.kumar@gmail.com", EmailFlow.matchAccount("gmail one", accounts));
        assertEquals("arunkumar.k@certusone.in", EmailFlow.matchAccount("second", accounts));
        assertNull(EmailFlow.matchAccount("all of them", accounts));
    }

    @Test
    public void waitsWhenTheUserStopsMidSentence() {
        assertTrue(VoiceAssistantService.endsMidSentence("send a message to", false));
        assertTrue(VoiceAssistantService.endsMidSentence("remind me to buy milk and", false));
        assertFalse(VoiceAssistantService.endsMidSentence("call ravi", false));
        assertFalse(VoiceAssistantService.endsMidSentence("yes send it", true));
        assertFalse(VoiceAssistantService.endsMidSentence("to", false));
    }

    @Test
    public void recognisesSmallTalk() {
        assertTrue(SmallTalk.isSmallTalk("who are you"));
        assertTrue(SmallTalk.isSmallTalk("who created you"));
        assertTrue(SmallTalk.isSmallTalk("who am i"));
        // R1: a sad sentence belongs to the friend (real support, helplines when it is heavy), not to small talk.
        assertFalse(SmallTalk.isSmallTalk("i am feeling sad"));
        assertTrue(SmallTalk.isSmallTalk("i am feeling great"));
        assertFalse(SmallTalk.isSmallTalk("i am driving"));
        assertFalse(SmallTalk.isSmallTalk("who is the prime minister of india"));
    }

    @Test
    public void jokeGuessesAndVoiceNoteLength() {
        assertTrue(JokeFlow.ENGLISH[0].guessed("it lost its contacts", null));
        assertFalse(JokeFlow.ENGLISH[0].guessed("because it was old", null));
        assertEquals(12, WhatsAppVoice.seconds("🎤 Voice message (0:12)"));
        assertEquals(75, WhatsAppVoice.seconds("🎤 Voice message (1:15)"));
        assertEquals(0, WhatsAppVoice.seconds("Voice message"));
    }
}
