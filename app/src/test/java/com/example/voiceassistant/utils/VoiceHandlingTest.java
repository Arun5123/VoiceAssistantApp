package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/** Batch 10: confidence-aware confirmation and the barge-in self-trigger guard. */
public class VoiceHandlingTest {
    @Test
    public void scoresCountOnlyWhenReported() {
        assertEquals(ConfidenceGate.UNKNOWN, ConfidenceGate.topScore(null), 0f);
        assertEquals(ConfidenceGate.UNKNOWN, ConfidenceGate.topScore(new float[0]), 0f);
        assertEquals(ConfidenceGate.UNKNOWN, ConfidenceGate.topScore(new float[]{-1f, -1f}), 0f);
        assertEquals(ConfidenceGate.UNKNOWN, ConfidenceGate.topScore(new float[]{0f, 0f, 0f}), 0f);
        assertEquals(0.42f, ConfidenceGate.topScore(new float[]{0.42f, 0f}), 0f);
        // Reported for the others but not the best one: the best guess is unsure.
        assertEquals(0f, ConfidenceGate.topScore(new float[]{0f, 0.3f}), 0f);
        assertEquals(0.3f, ConfidenceGate.scoreAt(new float[]{0.9f, 0.3f}, 1), 0f);
        assertEquals(ConfidenceGate.UNKNOWN, ConfidenceGate.scoreAt(new float[]{0.9f}, 3), 0f);
    }

    @Test
    public void lowMeansReportedAndBelowTheLine() {
        assertFalse(ConfidenceGate.isLow(ConfidenceGate.UNKNOWN));
        assertTrue(ConfidenceGate.isLow(0f));
        assertTrue(ConfidenceGate.isLow(0.45f));
        assertFalse(ConfidenceGate.isLow(0.6f));
        assertFalse(ConfidenceGate.isLow(0.93f));
    }

    @Test
    public void riskyCommandsAreRecognised() {
        for (String c : new String[]{"call Ravi", "send a message to mom saying I'm late", "text Priya hi",
                "WhatsApp Ravi I'll be there", "pay 500 rupees to Kumar", "delete my notes", "clear my notes",
                "reject the call", "decline", "turn off my 6 am alarm", "disable call screening", "uninstall Instagram",
                "turn off voice lock", "cancel my reminder", "delete the alarm", "stop auto decline", "switch the app lock off",
                "reply to Ravi okay", "forward this to Arun", "அம்மாவுக்கு கால் பண்ணு", "ரவிக்கு மெசேஜ் அனுப்பு",
                "amma ku call pannu", "email Ravi the report", "power off", "block this number"}) {
            assertTrue(c, ConfidenceGate.isRisky(c));
        }
    }

    @Test
    public void safeCommandsAreNotRisky() {
        for (String c : new String[]{"what's the weather", "what time is it", "read my messages",
                "check my email", "any new messages", "how do I delete an app", "who called me",
                "turn on the torch", "volume up", "open YouTube", "turn off the flashlight", "turn off wifi",
                "switch off bluetooth", "volume down", "mute", "turn off do not disturb", "pause the music", "stop the music",
                "lower the brightness", "reset your speed", "turn on the alarm", "tell me a joke", "set an alarm for 6",
                "what is the capital of France", "", "   "}) {
            assertFalse(c, ConfidenceGate.isRisky(c));
        }
        assertFalse(ConfidenceGate.isRisky(null));
    }

    @Test
    public void confirmOnlyLowConfidenceRiskyCommands() {
        assertTrue(ConfidenceGate.shouldConfirm(0.4f, "call Ravi"));
        assertFalse(ConfidenceGate.shouldConfirm(0.9f, "call Ravi"));
        assertFalse(ConfidenceGate.shouldConfirm(ConfidenceGate.UNKNOWN, "call Ravi"));
        assertFalse(ConfidenceGate.shouldConfirm(0.4f, "what's the weather"));
    }

    @Test
    public void wakeThresholdIsHigherWhileSpeaking() {
        assertEquals(0.65f, BargeInGuard.speakingThreshold(0.5f), 1e-6f);
        assertEquals(0.9f, BargeInGuard.speakingThreshold(0.8f), 1e-6f);
        // Already above the cap: never lowered.
        assertEquals(0.95f, BargeInGuard.speakingThreshold(0.95f), 1e-6f);
        assertTrue(BargeInGuard.speakingThreshold(0.3f) > 0.3f);
    }

    @Test
    public void replyMentioningTheWakeWordBlocksBargeIn() {
        assertTrue(BargeInGuard.mentionsWakeWord("I'm Jarvis, created by Arun.", Collections.emptyList()));
        assertTrue(BargeInGuard.mentionsWakeWord("Say HEY JARVIS to wake me", null));
        assertTrue(BargeInGuard.mentionsWakeWord("நான் ஜார்விஸ்.", null));
        assertTrue(BargeInGuard.mentionsWakeWord("Just say computer when you need me", Arrays.asList("hey jarvis", "computer")));
        assertFalse(BargeInGuard.mentionsWakeWord("The weather today is sunny.", Arrays.asList("hey jarvis", "jarvis")));
        assertFalse(BargeInGuard.mentionsWakeWord(null, null));
        assertFalse(BargeInGuard.mentionsWakeWord("anything", Arrays.asList("", " ")));
    }

    @Test
    public void stopRequestsAfterAnInterruption() {
        for (String s : new String[]{"stop", "Stop.", "please stop", "be quiet", "shut up", "enough", "that's enough",
                "stop talking", "okay stop", "jarvis stop", "cancel", "never mind", "நிறுத்து", "போதும்", "stop please"}) {
            assertTrue(s, BargeInGuard.isStopRequest(s));
        }
        for (String s : new String[]{"stop the timer", "what's the weather", "call Ravi", "stop watch", "", "enough rice for two"}) {
            assertFalse(s, BargeInGuard.isStopRequest(s));
        }
        assertFalse(BargeInGuard.isStopRequest(null));
    }

    // ---- QA baseline bugs (batch 10)

    @Test
    public void speakNormallyResetsTheSpeed() {
        for (String c : new String[]{"speak normally", "normal speed", "reset your speed", "talk normally please",
                "go back to normal speed", "reset the pitch"}) {
            assertTrue(c, SpeechProcessor.isResetSpeed(c));
        }
        assertFalse(SpeechProcessor.isResetSpeed("speak slower"));
        assertFalse(SpeechProcessor.isResetSpeed("what is the normal body temperature"));
        assertFalse(SpeechProcessor.isResetSpeed(null));
    }

    @Test
    public void cancellingAnAlarmNeverSetsOne() {
        for (String c : new String[]{"cancel my 6 am alarm", "delete the 6 am alarm", "remove the alarm at 7",
                "turn off my alarm", "switch off the 5:30 alarm", "dismiss the alarm", "stop the alarm"}) {
            assertTrue(c, SpeechProcessor.cancelsAlarm(c));
        }
        for (String c : new String[]{"set an alarm for 6 am", "wake me at 7", "alarm in 30 minutes", "show my alarms"}) {
            assertFalse(c, SpeechProcessor.cancelsAlarm(c));
        }
    }

    @Test
    public void cancellingATimerIsNotAskingHowLongIsLeft() {
        assertTrue(SpeechProcessor.cancelsTimer("cancel the timer"));
        assertTrue(SpeechProcessor.cancelsTimer("stop my timer"));
        assertFalse(SpeechProcessor.cancelsTimer("how much time is left on my timer"));
        assertFalse(SpeechProcessor.cancelsTimer("set a timer for 5 minutes"));
        assertTrue(SpeechProcessor.managesTimer("how much time is left on my timer"));
    }

    @Test
    public void slowerOrFasterAnswersTheSpeedQuestion() {
        assertEquals(-1, SpeechProcessor.speedAnswer("slower"));
        assertEquals(-1, SpeechProcessor.speedAnswer("a bit slower please"));
        assertEquals(-1, SpeechProcessor.speedAnswer("no, too fast"));
        assertEquals(1, SpeechProcessor.speedAnswer("faster"));
        assertEquals(1, SpeechProcessor.speedAnswer("still too slow"));
        assertEquals(1, SpeechProcessor.speedAnswer("வேகமாக"));
        assertEquals(0, SpeechProcessor.speedAnswer("yes"));
        assertEquals(0, SpeechProcessor.speedAnswer("no"));
        assertEquals(0, SpeechProcessor.speedAnswer("what is the fastest animal in the world"));
        assertEquals(0, SpeechProcessor.speedAnswer(null));
        assertEquals(-1, SpeechProcessor.pitchAnswer("lower"));
        assertEquals(-1, SpeechProcessor.pitchAnswer("too high"));
        assertEquals(1, SpeechProcessor.pitchAnswer("a little higher"));
        assertEquals(1, SpeechProcessor.pitchAnswer("too low"));
        assertEquals(0, SpeechProcessor.pitchAnswer("okay"));
    }

    @Test
    public void unreadMessagesMeansEveryChatApp() {
        assertEquals(null, SpeechProcessor.appNamedIn("any unread messages"));
        assertEquals(null, SpeechProcessor.appNamedIn("do i have unread messages"));
        assertEquals(null, SpeechProcessor.appNamedIn("read my messages"));
        assertEquals("messages", SpeechProcessor.appNamedIn("any new text messages"));
        assertEquals("messages", SpeechProcessor.appNamedIn("check my sms"));
        assertEquals("messages", SpeechProcessor.appNamedIn("anything new in the messages app"));
        assertEquals("messages", SpeechProcessor.appNamedIn("notifications from messages"));
        assertEquals("whatsapp", SpeechProcessor.appNamedIn("any whatsapp messages"));
    }

    @Test
    public void textChecksAndBareTimeLeft() {
        for (String c : new String[] {"any new text messages", "any new texts", "any unread texts", "do i have any text messages",
                "check my text messages", "any new sms", "read my texts"}) {
            assertTrue(c, SpeechProcessor.checksTexts(c));
            assertEquals(c, "messages", SpeechProcessor.appNamedIn(c));
        }
        for (String c : new String[] {"text ravi", "what is an sms", "how do text messages work"}) {
            assertFalse(c, SpeechProcessor.checksTexts(c));
        }
        for (String c : new String[] {"how much time is left", "how much time is left?", "how long is left", "how much more time remaining"}) {
            assertTrue(c, SpeechProcessor.asksTimeLeft(c));
        }
        for (String c : new String[] {"how much time is left for diwali", "how much is left in my budget", "what time is it"}) {
            assertFalse(c, SpeechProcessor.asksTimeLeft(c));
        }
    }
}
