package com.example.voiceassistant.features.health;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.example.voiceassistant.features.health.HealthCommands.Cmd;
import com.example.voiceassistant.features.health.HealthCommands.Kind;

import org.junit.Test;

/** Regressions found in review: one-off reminders, "end of the day", general BMI questions. */
public class ReviewFixesTest {
    private static Kind kind(String s) {
        Cmd c = HealthCommands.parse(s);
        return c == null ? null : c.kind;
    }

    @Test
    public void oneOffRemindersGoToTheBuiltIn() {
        assertNull(kind("remind me to drink water in 30 minutes"));
        assertNull(kind("remind me to drink water at 5 pm"));
        assertNull(kind("remind me to drink water tomorrow morning"));
        assertNull(kind("remind me to rest my eyes in 10 minutes"));
        assertEquals(Kind.WATER_REMIND_ON, kind("remind me to drink water every 2 hours starting at 9 am"));
        assertEquals(Kind.WATER_REMIND_ON, kind("set water reminders"));
        assertEquals(Kind.EYES_ON, kind("remind me to rest my eyes"));
        assertEquals(Kind.EYES_ON, kind("remind me to rest my eyes every 20 minutes for 2 hours"));
    }

    @Test
    public void endOfDayIsNotStop() {
        assertEquals(Kind.WATER_REMIND_ON, kind("remind me to drink water every hour until the end of the day"));
        assertEquals(Kind.WATER_REMIND_OFF, kind("stop water reminders"));
    }

    @Test
    public void generalBmiQuestionsAreLeftAlone() {
        assertNull(kind("tell me about bmi"));
        assertNull(kind("what is bmi"));
        assertEquals(Kind.BMI, kind("calculate my bmi i am 70 kg and 175 cm"));
        assertEquals(Kind.BMI, kind("calculate bmi for me"));
        assertEquals(Kind.BMI, kind("what is my bmi"));
    }
}
