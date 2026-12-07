package com.example.voiceassistant.features.safety;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.safety.SafetyText.CountdownReply;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.TimeZone;

public class SafetyTextTest {
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");

    @Test public void sosPhrasesMatch() {
        for (String s : new String[]{"emergency", "send sos", "sos", "i need help urgently", "call for help",
                "s.o.s", "s o s", "send sos please", "jarvis emergency", "send an sos", "its an emergency",
                "send emergency message"}) {
            assertTrue(s, SafetyText.isSosCommand(s));
        }
    }

    @Test public void plainHelpAndQuestionsDoNotMatch() {
        for (String s : new String[]{"help", "help me", "what can you do", "what is the emergency number",
                "emergency number in india", "call amma", "what is sos", "sos meaning", "flash sos with the torch",
                "send a message to ravi", "i need help", "call ravi for help with homework", ""}) {
            assertFalse(s, SafetyText.isSosCommand(s));
        }
    }

    @Test public void torchSos() {
        assertTrue(SafetyText.isTorchSosCommand("flash sos with the torch"));
        assertTrue(SafetyText.isTorchSosCommand("flash s.o.s with flashlight"));
        assertTrue(SafetyText.isTorchSosCommand("torch sos"));
        assertTrue(SafetyText.isTorchSosCommand("blink sos"));
        assertFalse(SafetyText.isTorchSosCommand("send sos"));
        assertFalse(SafetyText.isTorchSosCommand("turn on the torch"));
        assertFalse(SafetyText.isTorchSosCommand("what is sos light"));
        assertTrue(SafetyText.isStopTorchSos("stop flashing"));
        assertTrue(SafetyText.isStopTorchSos("stop the sos"));
        assertFalse(SafetyText.isStopTorchSos("stop"));
    }

    @Test public void countdownReplies() {
        assertEquals(CountdownReply.CANCEL, SafetyText.classifyCountdownReply("cancel"));
        assertEquals(CountdownReply.CANCEL, SafetyText.classifyCountdownReply("no stop"));
        assertEquals(CountdownReply.CANCEL, SafetyText.classifyCountdownReply("don't send"));
        assertEquals(CountdownReply.CANCEL, SafetyText.classifyCountdownReply("i'm fine"));
        assertEquals(CountdownReply.CANCEL, SafetyText.classifyCountdownReply("வேண்டாம்"));
        assertEquals(CountdownReply.SEND_NOW, SafetyText.classifyCountdownReply("send now"));
        assertEquals(CountdownReply.SEND_NOW, SafetyText.classifyCountdownReply("yes"));
        assertEquals(CountdownReply.SEND_NOW, SafetyText.classifyCountdownReply("உடனே அனுப்பு"));
        assertEquals(CountdownReply.OTHER, SafetyText.classifyCountdownReply("what"));
        assertEquals(CountdownReply.OTHER, SafetyText.classifyCountdownReply(""));
    }

    @Test public void joinNames() {
        assertEquals("Amma", SafetyText.joinNames(Collections.singletonList("Amma"), false));
        assertEquals("Amma and Ravi", SafetyText.joinNames(Arrays.asList("Amma", "Ravi"), false));
        assertEquals("Amma, Ravi and Kumar", SafetyText.joinNames(Arrays.asList("Amma", "Ravi", "Kumar"), false));
        assertEquals("Amma மற்றும் Ravi", SafetyText.joinNames(Arrays.asList("Amma", "Ravi"), true));
        assertEquals("", SafetyText.joinNames(Collections.emptyList(), false));
    }

    @Test public void sosMessageWithLocation() {
        // 2026-10-30 08:00 UTC = 1:30 PM IST
        LocationFix fix = new LocationFix(13.0827, 80.2707, 18.4f, 1793347200000L);
        String m = SafetyText.buildSosMessage("Help me!", fix, 42, IST);
        assertEquals("Help me!\nLocation: https://maps.google.com/?q=13.082700,80.270700 "
                + "(at 1:30 PM, accurate to about 18 m).\nBattery: 42%.", m);
    }

    @Test public void sosMessageWithoutLocationOrBattery() {
        String m = SafetyText.buildSosMessage("  ", null, -1, IST);
        assertTrue(m.startsWith(SafetyText.DEFAULT_TEMPLATE + "\nLocation: not available"));
        assertFalse(m.contains("Battery"));
    }

    @Test public void staleLocationIsLabelledLastKnown() {
        // Fix at 1:30 PM IST, SOS 3 hours later the same day.
        LocationFix fix = new LocationFix(13.0827, 80.2707, 25f, 1793347200000L);
        String m = SafetyText.buildSosMessage("Help me!", fix, 42, IST, 1793347200000L + 3 * 3_600_000L);
        assertEquals("Help me!\nLast known location: https://maps.google.com/?q=13.082700,80.270700 "
                + "(at 1:30 PM, accurate to about 25 m).\nBattery: 42%.", m);
    }

    @Test public void freshLocationKeepsPlainLabel() {
        LocationFix fix = new LocationFix(13.0827, 80.2707, 0f, 1793347200000L);
        String m = SafetyText.buildSosMessage(null, fix, -1, IST, 1793347200000L + 30_000);
        assertEquals(SafetyText.DEFAULT_TEMPLATE + "\nLocation: https://maps.google.com/?q=13.082700,80.270700 (at 1:30 PM).", m);
    }

    @Test public void whenSaysYesterdayOrDate() {
        long fix = 1793347200000L; // 30 Oct 2026, 1:30 PM IST
        assertEquals("1:30 PM", SafetyText.when(fix, IST, fix + 60_000));
        assertEquals("1:30 PM yesterday", SafetyText.when(fix, IST, fix + 20 * 3_600_000L));
        assertEquals("1:30 PM on 30 Oct", SafetyText.when(fix, IST, fix + 3 * 86_400_000L));
    }

    @Test public void updateAndSafeMessages() {
        long t = 1793347200000L;
        assertEquals("Updated location: https://maps.google.com/?q=13.082700,80.270700 (at 1:30 PM, accurate to about 12 m).",
                SafetyText.buildUpdateMessage(new LocationFix(13.0827, 80.2707, 12f, t), IST, t + 1000));
        assertTrue(SafetyText.buildSafeMessage(true).contains("false alarm"));
        assertTrue(SafetyText.buildSafeMessage(false).startsWith("I'm safe"));
    }

    @Test public void smsTextsStayInGsmAlphabet() {
        // A non-GSM character (curly quote, dash, emoji) would switch the SMS to UCS-2 and triple the parts.
        long t = 1793347200000L;
        LocationFix fix = new LocationFix(13.0827, 80.2707, 12f, t);
        for (String m : new String[]{SafetyText.buildSosMessage(null, fix, 50, IST, t + 9_000_000L),
                SafetyText.buildUpdateMessage(fix, IST, t), SafetyText.buildSafeMessage(true), SafetyText.buildSafeMessage(false),
                SafetyText.buildLocateReply(null, 10, IST, t)}) {
            assertTrue(m, m.matches("[A-Za-z0-9 .,:;!?'()%/=_\\-\\n]+"));
        }
    }

    @Test public void allClearPhrases() {
        for (String s : new String[]{"I'm safe", "i am safe now", "false alarm", "it was a false alarm", "cancel the sos",
                "cancel sos", "cancel the s.o.s", "tell them i'm safe", "jarvis i'm safe"}) {
            assertTrue(s, SafetyText.isAllClearCommand(s));
        }
        for (String s : new String[]{"safe", "is it safe", "cancel", "i'm safe at home tell amma", "cancel my alarm"}) {
            assertFalse(s, SafetyText.isAllClearCommand(s));
        }
        assertTrue(SafetyText.isFalseAlarm("it was a false alarm"));
        assertTrue(SafetyText.isFalseAlarm("cancel the sos"));
        assertFalse(SafetyText.isFalseAlarm("i'm safe now"));
    }

    @Test public void locateReplyNeverContainsCode() {
        LocationFix fix = new LocationFix(11.0168, 76.9558, 0f, 1793347200000L);
        String r = SafetyText.buildLocateReply(fix, 77, IST);
        assertEquals("Find my phone: Location: https://maps.google.com/?q=11.016800,76.955800 (at 1:30 PM). Battery: 77%.", r);
    }

    @Test public void numbers() {
        assertEquals("+919876543210", SafetyText.cleanNumber("+91 98765-43210"));
        assertTrue(SafetyText.sameNumber("+91 98765 43210", "098765-43210"));
        assertFalse(SafetyText.sameNumber("9876543210", "9876543211"));
        assertTrue(SafetyText.looksLikeNumber("+91 98765 43210"));
        assertTrue(SafetyText.looksLikeNumber("112233"));
        assertFalse(SafetyText.looksLikeNumber("Amma"));
        assertFalse(SafetyText.looksLikeNumber("123"));
        assertEquals(",", SafetyText.smsRecipientSeparator("samsung"));
        assertEquals(";", SafetyText.smsRecipientSeparator("Google"));
    }

    @Test public void dontCancelMeansSend() {
        assertEquals(CountdownReply.SEND_NOW, SafetyText.classifyCountdownReply("don't cancel send it"));
        assertEquals(CountdownReply.CANCEL, SafetyText.classifyCountdownReply("don't send"));
    }

    @Test public void countdownControlIsShort() {
        assertTrue(SafetyText.isCountdownControl("cancel"));
        assertTrue(SafetyText.isCountdownControl("send now"));
        assertTrue(SafetyText.isCountdownControl("i'm fine"));
        assertFalse(SafetyText.isCountdownControl("what is the weather like in chennai today please"));
        assertFalse(SafetyText.isCountdownControl("tell me a story"));
    }

    @Test public void sendSosSignalIsNotTorch() {
        assertFalse(SafetyText.isTorchSosCommand("send sos signal"));
        assertTrue(SafetyText.isTorchSosCommand("sos signal with flashlight"));
    }
}
