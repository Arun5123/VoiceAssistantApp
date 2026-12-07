package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.models.Contact;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.List;

/** Batch 7: the conversation rules in SpeechProcessor, tested without Android. */
public class ConversationLogicTest {
    @Test
    public void questionsOwnVerbIsYesEvenInConfirmations() {
        // confirmThen used to check only the yes-words, so "call him" to "Call Ravi?" ran as a new command.
        assertTrue(SpeechProcessor.isYes("call him", "Call Ravi?"));
        assertTrue(SpeechProcessor.isYes("delete them", "Delete all 5 notes?"));
        assertTrue(SpeechProcessor.isYes("search it", "I couldn't find a clear answer. Shall I search Google for it?"));
        assertFalse(SpeechProcessor.isYes("don't call", "Call Ravi?"));
        assertFalse(SpeechProcessor.isYes("what time is it", "Call Ravi?"));
    }

    @Test
    public void tanglishYesAndNo() {
        assertTrue(SpeechProcessor.isYes("seri", "Shall I send it?"));
        assertTrue(SpeechProcessor.isYes("aama anuppu", "Shall I send it?"));
        assertTrue(SpeechProcessor.saysNo("venam"));
        assertTrue(SpeechProcessor.saysNo("illa"));
        assertFalse(SpeechProcessor.isYes("vendam", "Shall I send it?"));
    }

    @Test
    public void cancelIsAWholeAnswerNotAWordInDictation() {
        for (String c : new String[]{"cancel", "never mind", "nothing", "forget it", "no", "stop", "leave it",
                "no thanks", "cancel it", "வேண்டாம்", "venam", "nobody", "none"}) {
            assertTrue(c, SpeechProcessor.isCancel(c));
        }
        for (String c : new String[]{"don't forget the keys", "no milk today please", "ravi", "stop at the bakery",
                "cancel the gym membership"}) {
            assertFalse(c, SpeechProcessor.isCancel(c));
        }
    }

    @Test
    public void reAsksOnlyTheQuestionNotTheWholeAnswer() {
        assertEquals("Would you like to hear more about Chennai?", SpeechProcessor.questionToRepeat(
                "Chennai is the capital of Tamil Nadu. It is on the Coromandel coast. Would you like to hear more about Chennai?"));
        assertEquals("Shall I send it?", SpeechProcessor.questionToRepeat(
                "Sorry, I didn't get that. Your message to Ravi reads: hi. Shall I send it?"));
        assertEquals("Who should I call?", SpeechProcessor.questionToRepeat("Who should I call?"));
        assertEquals("Which one? Ravi Kumar, Ravi S or Ravi Teja?",
                SpeechProcessor.questionToRepeat("Which one? Ravi Kumar, Ravi S or Ravi Teja?"));
    }

    @Test
    public void pickingFromSeveralContactsByOrdinal() {
        Contact a = new Contact("1", "Ravi Kumar", "1");
        Contact b = new Contact("2", "Ravi Shankar", "2");
        Contact c = new Contact("3", "Ravi Teja", "3");
        List<Contact> options = Arrays.asList(a, b, c);
        // "the second one" used to pick the first ("one" is a first-option word).
        assertSame(b, SpeechProcessor.pickOption("the second one", options));
        assertSame(c, SpeechProcessor.pickOption("third one", options));
        assertSame(a, SpeechProcessor.pickOption("the first one", options));
        assertSame(a, SpeechProcessor.pickOption("one", options));
        assertSame(c, SpeechProcessor.pickOption("the last one", options));
        assertSame(c, SpeechProcessor.pickOption("ravi teja", options));
        assertNull(SpeechProcessor.pickOption("what's the weather", options));
    }

    @Test
    public void daysBetweenAcrossALeapYearEnd() {
        Calendar dec31 = Calendar.getInstance();
        dec31.clear();
        dec31.set(2028, Calendar.DECEMBER, 31, 20, 0);
        Calendar jan1 = Calendar.getInstance();
        jan1.clear();
        jan1.set(2029, Calendar.JANUARY, 1, 7, 0);
        // The old day-of-year arithmetic said 0 ("today") here.
        assertEquals(1, SpeechProcessor.daysBetween(dec31.getTimeInMillis(), jan1.getTimeInMillis()));
        assertEquals(0, SpeechProcessor.daysBetween(jan1.getTimeInMillis(), jan1.getTimeInMillis() + 3_600_000));
    }

    @Test
    public void dictatedMessageWinsOverWordsInsideIt() {
        assertTrue(SpeechProcessor.isDictatedMessage("send a message to mom saying wake me up at 6"));
        assertTrue(SpeechProcessor.isDictatedMessage("message ravi that the alarm didn't ring"));
        assertTrue(SpeechProcessor.isDictatedMessage("send a whatsapp to priya saying remember that the meeting is at 5"));
        assertFalse(SpeechProcessor.isDictatedMessage("remind me to message ravi that i'm late"));
        assertFalse(SpeechProcessor.isDictatedMessage("set an alarm for 6"));
        assertFalse(SpeechProcessor.isDictatedMessage("email ravi saying hello"));
        assertFalse(SpeechProcessor.isDictatedMessage("what did the message say"));
    }

    @Test
    public void timerManagementIsNotANewTimer() {
        assertTrue(SpeechProcessor.managesTimer("cancel the timer"));
        assertTrue(SpeechProcessor.managesTimer("stop my timer"));
        assertTrue(SpeechProcessor.managesTimer("how much time is left on my timer"));
        assertTrue(SpeechProcessor.managesTimer("show timers"));
        assertFalse(SpeechProcessor.managesTimer("set a timer for 10 minutes"));
        assertFalse(SpeechProcessor.managesTimer("timer"));
    }

    @Test
    public void normaliseCurlyQuotesAndQuoteMarks() {
        assertEquals("what's the time", TextMatcher.normalize("What\u2019s the time?"));
        assertEquals("message ravi saying hi there", TextMatcher.normalize("Message Ravi saying 'hi there'"));
        assertEquals("don't call ravi's phone at 7 o'clock", TextMatcher.normalize("Don't call Ravi's phone at 7 o'clock"));
    }

    @Test
    public void batteryAdviceWhenLow() {
        assertEquals("Battery is at 15 percent. You might want to plug in soon.", SpeechProcessor.batteryLine(15, false, false));
        assertEquals("Battery is at 15 percent and charging.", SpeechProcessor.batteryLine(15, true, false));
        assertEquals("Battery is full. You can unplug the charger.", SpeechProcessor.batteryLine(100, true, false));
        assertEquals("Battery is at 80 percent.", SpeechProcessor.batteryLine(80, false, false));
    }
}
