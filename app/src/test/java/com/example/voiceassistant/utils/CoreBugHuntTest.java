package com.example.voiceassistant.utils;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.answers.Calculator;
import com.example.voiceassistant.answers.UnitConverter;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.HashSet;

/** Batch 7 (resumed run): bugs found probing the parsers with everyday phrasing. */
public class CoreBugHuntTest {
    private static long at(int year, int month, int day, int hour, int minute) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(year, month, day, hour, minute, 0);
        return c.getTimeInMillis();
    }

    private static int[] dayHourMinute(long millis) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(millis);
        return new int[]{c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)};
    }

    @Test
    public void bareSmallHourInTheDaytimeIsNotTheMiddleOfTheNight() {
        long afternoon = at(2026, Calendar.NOVEMBER, 9, 14, 30);
        // "remind me at 2" said at 2:30 PM meant 2 PM tomorrow, not 2 AM.
        assertArrayEquals(new int[]{10, 14, 0}, dayHourMinute(TimeParser.resolveTriggerMillis("remind me at 2", afternoon)));
        assertArrayEquals(new int[]{10, 14, 15}, dayHourMinute(TimeParser.resolveTriggerMillis("at 2:15", afternoon)));
        assertArrayEquals(new int[]{10, 13, 0}, dayHourMinute(TimeParser.resolveTriggerMillis("at 1", afternoon)));
        // Still today when it hasn't passed.
        assertArrayEquals(new int[]{9, 15, 0}, dayHourMinute(TimeParser.resolveTriggerMillis("at 3", afternoon)));
        // Late at night an early hour is the morning: "wake me at 5" at 11 PM.
        long late = at(2026, Calendar.NOVEMBER, 9, 23, 0);
        assertArrayEquals(new int[]{10, 5, 0}, dayHourMinute(TimeParser.resolveTriggerMillis("at 5", late)));
        // Said explicitly: never second-guessed.
        assertArrayEquals(new int[]{10, 2, 0}, dayHourMinute(TimeParser.resolveTriggerMillis("at 2 am", afternoon)));
        // Unchanged: "at 12" at 2 PM is still midnight, "at 7" is this evening.
        assertArrayEquals(new int[]{10, 0, 0}, dayHourMinute(TimeParser.resolveTriggerMillis("at 12", afternoon)));
        assertArrayEquals(new int[]{9, 19, 0}, dayHourMinute(TimeParser.resolveTriggerMillis("at 7", afternoon)));
    }

    @Test
    public void reminderTitleLosesTheWholeDuration() {
        assertEquals("call mom", TimeParser.stripTimePhrases("call mom in 1 hour and 30 minutes"));
        assertEquals("check the oven", TimeParser.stripTimePhrases("check the oven 10 minutes later"));
        assertEquals("take the pills", TimeParser.stripTimePhrases("take the pills in 2 hours 15 minutes"));
        // "and" that belongs to the task stays.
        assertEquals("buy bread and milk", TimeParser.stripTimePhrases("buy bread and milk at 6 pm"));
    }

    @Test
    public void howManyUnitsInOne() {
        assertEquals("1 kilogram is 1000 grams.", UnitConverter.convert("how many grams in a kilogram"));
        assertEquals("1 mile is 1.61 kilometres.", UnitConverter.convert("a mile in km"));
        assertEquals("1 metre is 100 centimetres.", UnitConverter.convert("how many cm in a meter"));
        assertEquals("1 foot is 12 inches.", UnitConverter.convert("how many inches are there in one foot"));
        assertEquals(null, UnitConverter.convert("how many people in a team"));
    }

    @Test
    public void sqrtWordIsASquareRoot() {
        assertEquals("1.4142", Calculator.evaluate("sqrt 2"));
        assertEquals("12", Calculator.evaluate("what's the sqrt of 144"));
    }

    @Test
    public void remindersSetInTheSameMillisecondGetTheirOwnIds() {
        HashSet<String> taken = new HashSet<>(Arrays.asList("1000", "1001"));
        int id = ReminderScheduler.freeId(1000L, taken);
        assertEquals(1002, id);
        assertFalse(taken.contains(String.valueOf(id)));
        int fresh = ReminderScheduler.freeId(5000L, taken);
        assertEquals(5000, fresh);
        // Stays a positive int when the clock wraps.
        assertTrue(ReminderScheduler.freeId(0x7FFFFFFFL, new HashSet<>(Arrays.asList(String.valueOf(0x7FFFFFFF)))) >= 0);
        assertNotEquals(0x7FFFFFFF, ReminderScheduler.freeId(0x7FFFFFFFL, new HashSet<>(Arrays.asList(String.valueOf(0x7FFFFFFF)))));
    }

    @Test
    public void repeatOrWaitWhileAQuestionIsOpenKeepsIt() {
        // "say that again" to "Shall I send it?" used to drop the question: the answer that
        // followed ran as a new command.
        assertTrue(SpeechProcessor.asksToRepeat("say that again"));
        assertTrue(SpeechProcessor.asksToRepeat("sorry what did you say"));
        assertTrue(SpeechProcessor.asksToRepeat("pardon"));
        assertFalse(SpeechProcessor.asksToRepeat("send it"));
        assertFalse(SpeechProcessor.asksToRepeat("tell ravi to repeat that song tomorrow please"));
        // "wait", "hold on": the user needs a moment; the question stays open.
        for (String w : new String[]{"wait", "hold on", "one second", "just a minute", "give me a sec", "wait a moment",
                "ஒரு நிமிஷம்", "இரு", "konjam iru"}) {
            assertTrue(w, SpeechProcessor.asksToWait(w));
        }
        for (String w : new String[]{"wait for me at the gate", "remind me in one minute", "hold the door"}) {
            assertFalse(w, SpeechProcessor.asksToWait(w));
        }
    }
}
