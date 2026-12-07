package com.example.voiceassistant.features.voiceid;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.voiceid.VoiceIdFeature.Action;

import org.junit.Test;

public class VoiceIdFeatureTest {
    private static void expect(Action action, String... commands) {
        for (String c : commands) assertEquals(c, action, VoiceIdFeature.action(c));
    }

    @Test
    public void learning() {
        expect(Action.LEARN, "learn my voice", "train my voice", "recognise my voice", "recognize my voice",
                "learn my voice again", "please learn my own voice", "remember my voice", "enroll my voice",
                "set up voice lock", "teach jarvis my voice", "retrain my voice");
    }

    @Test
    public void onAndOff() {
        expect(Action.ON, "turn on voice lock", "switch on the voice lock", "enable voice lock", "voice lock on",
                "turn voice lock on", "respond only to my voice", "only respond to me", "listen only to me",
                "only listen to my voice", "turn on voice id", "lock yourself to my voice");
        expect(Action.OFF, "turn off voice lock", "disable voice lock", "switch off voice lock", "voice lock off",
                "turn the voice lock off", "stop voice lock", "respond to everyone", "listen to anybody",
                "turn off voice log");
    }

    @Test
    public void statusAndForget() {
        expect(Action.STATUS, "is voice lock on", "is the voice lock enabled", "voice lock", "voice lock status",
                "what is voice lock", "do you know my voice", "do you recognise my voice", "have you learned my voice",
                "is my voice learned");
        expect(Action.FORGET, "forget my voice", "delete my voice", "erase my voice please", "remove my voice");
    }

    @Test
    public void strictness() {
        expect(Action.STRICTER, "make voice lock stricter", "make the voice lock more strict", "voice lock is too easy, make it harder",
                "tighten voice lock");
        expect(Action.LOOSER, "make voice lock less strict", "make the voice lock easier", "relax voice lock",
                "voice lock is too strict, make it looser", "loosen the voice lock");
    }

    @Test
    public void leavesOtherCommandsAlone() {
        for (String c : new String[]{"record my voice", "delete my voice note", "play my voice notes", "delete my voice notes",
                "send a voice message to ravi", "change your voice", "train my wake word", "tune hey jarvis to my voice",
                "reset my wake word", "lock the phone", "turn on the torch", "what's the weather", "stop",
                "list my voice notes", "record a voice note", "read my messages", "is it going to rain"}) {
            assertNull(c, VoiceIdFeature.action(c));
            assertFalse(c, new VoiceIdFeature().matches(c));
        }
    }

    @Test
    public void respondToEveryoneOnlyAsAWholeRequest() {
        expect(Action.OFF, "respond to everyone", "please respond to everyone", "you can listen to anybody again",
                "reply to everyone", "talk to others too");
        for (String c : new String[]{"reply to everyone in the family group", "reply to everyone on whatsapp",
                "reply to everyone who messaged me", "talk to everyone at the party", "answer to everyone's messages"}) {
            assertNull(c, VoiceIdFeature.action(c));
        }
    }

    @Test
    public void howQuestionsAreStatusButHowToActs() {
        expect(Action.STATUS, "how does voice lock work", "how good is the voice lock", "how secure is voice id");
        expect(Action.OFF, "how do i turn off voice lock");
        expect(Action.ON, "how do i turn on voice lock");
    }

    @Test
    public void runsBeforeTheBuiltIns() {
        assertTrue(new VoiceIdFeature().overridesBuiltIns());
        assertEquals("voiceid", new VoiceIdFeature().id());
    }
}
