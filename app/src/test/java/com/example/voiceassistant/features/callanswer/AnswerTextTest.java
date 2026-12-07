package com.example.voiceassistant.features.callanswer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AnswerTextTest {
    @Test
    public void englishGreetingNamesTheOwnerAndSaysItIsAnAutomatedAssistantTakingAMessage() {
        // Batch 15 (S4, R7/R8): changed deliberately from "I'm Arun's personal assistant ... being noted for him".
        assertEquals("Hi, this is Arun's automated assistant. Arun can't take your call right now, so I'm taking a short message. How may I help you?",
                AnswerText.greeting("Arun", false));
    }

    @Test
    public void greetingWithoutANameSaysThePersonYouCalled() {
        String g = AnswerText.greeting("  ", false);
        assertEquals("Hi, this is an automated assistant. The person you called can't take your call right now, so I'm taking a short message. How may I help you?", g);
        assertFalse(g.contains("owner"));
    }

    @Test
    public void unknownCallersNeverGetTheOwnersName() {
        assertEquals("", AnswerText.nameForCaller("Arun", false));
        assertEquals("Arun", AnswerText.nameForCaller(" Arun ", true));
        assertEquals("", AnswerText.nameForCaller(null, true));
        String n = AnswerText.nameForCaller("Arun", false);
        for (boolean ta : new boolean[]{false, true}) {
            for (String s : new String[]{AnswerText.greeting(n, ta), AnswerText.closingHeard(n, ta), AnswerText.closingNothing(n, ta),
                    AnswerText.closingSms(n, ta), AnswerText.textBack(n, ta)}) {
                assertFalse(s, s.contains("Arun"));
                assertNoPlaceholders(s);
            }
        }
        assertTrue(AnswerText.greeting(n, true).contains("தானியங்கி உதவியாளர்"));
        assertTrue(AnswerText.greeting(n, true).contains("நீங்கள் அழைத்தவர்"));
    }

    @Test
    public void possessiveHandlesNamesEndingInS() {
        assertTrue(AnswerText.greeting("Charles", false).startsWith("Hi, this is Charles' automated assistant"));
    }

    @Test
    public void tamilGreetingNamesTheOwnerAndHasNoPlaceholders() {
        String g = AnswerText.greeting("Arun", true);
        assertTrue(g.contains("Arun"));
        assertTrue(g.contains("தானியங்கி உதவியாளர்"));
        assertNoPlaceholders(g);
        assertNoPlaceholders(AnswerText.greeting("", true));
    }

    @Test
    public void closingLines() {
        assertEquals("Okay, I've understood. I'll pass this to Arun when he's available. Thank you, goodbye.", AnswerText.closingHeard("Arun", false));
        assertTrue(AnswerText.closingNothing("Arun", false).contains("tell Arun that you called"));
        for (boolean ta : new boolean[]{false, true}) {
            for (String n : new String[]{"Arun", ""}) {
                assertNoPlaceholders(AnswerText.closingHeard(n, ta));
                assertNoPlaceholders(AnswerText.closingNothing(n, ta));
            }
        }
    }

    @Test
    public void noteTextCoversWhatWasHeard() {
        assertEquals("Jarvis answered. The caller said: \"call me about the delivery\".", AnswerText.noteText("call me about the delivery", true, false, false));
        assertEquals("Jarvis answered. The caller spoke but I couldn't make out the words.", AnswerText.noteText("", true, false, false));
        assertEquals("Jarvis answered. I heard nothing from the caller.", AnswerText.noteText("", false, false, false));
        assertTrue(AnswerText.noteText("hello", true, true, false).endsWith("The caller hung up before I finished."));
        assertTrue(AnswerText.noteText("", false, false, true).contains("Jarvis"));
    }

    @Test
    public void longSpeechIsCapped() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 100; i++) sb.append("word ");
        String c = AnswerText.clean(sb.toString());
        assertTrue(c.length() <= AnswerText.SAID_MAX + 3);
        assertTrue(c.endsWith("..."));
    }

    @Test
    public void notificationShowsNameAndWordsOnlyWhenUnlocked() {
        String[] open = AnswerText.notification("Ravi", "call me back", false, false);
        assertEquals("Jarvis answered Ravi", open[0]);
        assertEquals("\"call me back\"", open[1]);
        String[] lock = AnswerText.notification("Ravi", "call me back", true, false);
        assertEquals("Jarvis answered a call", lock[0]);
        assertFalse((lock[0] + lock[1]).contains("Ravi"));
        assertFalse((lock[0] + lock[1]).contains("call me back"));
        assertTrue(AnswerText.notification("", "", false, false)[1].contains("couldn't make out"));
    }

    @Test
    public void echoOfTheGreetingIsRecognised() {
        String g = AnswerText.greeting("Arun", false);
        assertTrue(AnswerText.looksLikeEcho("hi this is arun's automated assistant arun can't take your call", g));
        assertFalse(AnswerText.looksLikeEcho("I want to talk about my order", g));
        assertFalse(AnswerText.looksLikeEcho("hello", g));
    }

    @Test
    public void missingPermissionsAreNamed() {
        assertEquals("", AnswerText.missingPermissions(true, true, true, false));
        assertTrue(AnswerText.missingPermissions(false, true, false, false).contains("Answer phone calls"));
        assertTrue(AnswerText.missingPermissions(false, true, false, false).contains("Microphone"));
    }

    private static void assertNoPlaceholders(String s) {
        assertFalse(s, s.contains("%") || s.contains("{") || s.contains("}") || s.contains("<") || s.contains("$"));
    }
}
