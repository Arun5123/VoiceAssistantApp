package com.example.voiceassistant.features.health;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.health.HealthCommands.Cmd;
import com.example.voiceassistant.features.health.HealthCommands.Kind;

import org.junit.Test;

public class HealthCommandsTest {
    private static Kind kind(String s) {
        Cmd c = HealthCommands.parse(s);
        return c == null ? null : c.kind;
    }

    @Test
    public void steps() {
        assertEquals(Kind.STEPS, kind("how many steps today"));
        assertEquals(Kind.STEPS, kind("how many steps did i walk today"));
        assertEquals(Kind.STEPS, kind("how many steps have i taken"));
        assertEquals(Kind.STEPS, kind("step count"));
        assertEquals(Kind.STEPS, kind("what's my step count"));
        assertTrue(HealthCommands.parse("how many steps did i walk yesterday").yesterday);
        assertNull(kind("how many steps are in a mile"));
        assertNull(kind("how many steps should i walk a day"));
        assertNull(kind("what are the steps to make tea"));
    }

    @Test
    public void waterLog() {
        Cmd c = HealthCommands.parse("i drank a glass of water");
        assertEquals(Kind.WATER_LOG, c.kind);
        assertEquals(1, c.glasses);
        assertEquals(2, HealthCommands.parse("log 2 glasses of water").glasses);
        assertEquals(3, HealthCommands.parse("i had three glasses of water today").glasses);
        assertEquals(1, HealthCommands.parse("i drank water").glasses);
        assertEquals(2, HealthCommands.parse("i drank a bottle of water").glasses);
        assertEquals(4, HealthCommands.parse("i drank 1 litre of water").glasses);
        assertEquals(2, HealthCommands.parse("i drank 500 ml of water").glasses);
        assertEquals(2, HealthCommands.parse("i drank half a litre of water").glasses);
        assertEquals(1, HealthCommands.parse("add one more glass of water").glasses);
        assertEquals(Kind.WATER_LOG, kind("i have had 2 glasses of water"));
        assertNull(kind("i drank water and now i feel sick what should i do"));
        assertNull(kind("i had a cup of tea"));
        assertNull(kind("log the water bill"));
    }

    @Test
    public void waterStatus() {
        assertEquals(Kind.WATER_STATUS, kind("how much water did i drink today"));
        assertEquals(Kind.WATER_STATUS, kind("how many glasses of water have i had"));
        assertEquals(Kind.WATER_STATUS, kind("my water intake today"));
        assertEquals(Kind.WATER_STATUS, kind("are my water reminders on"));
        assertNull(kind("how much water should i drink a day"));
        assertNull(kind("what is the recommended water intake"));
    }

    @Test
    public void waterReminders() {
        Cmd c = HealthCommands.parse("remind me to drink water every 2 hours");
        assertEquals(Kind.WATER_REMIND_ON, c.kind);
        assertEquals(120, c.intervalMinutes);
        assertEquals(0, HealthCommands.parse("remind me to drink water").intervalMinutes);
        assertEquals(60, HealthCommands.parse("remind me every hour to drink water").intervalMinutes);
        assertEquals(90, HealthCommands.parse("remind me to drink water every 90 minutes").intervalMinutes);
        assertEquals(Kind.WATER_REMIND_ON, kind("set water reminders"));
        assertEquals(Kind.WATER_REMIND_ON, kind("remind me to stay hydrated"));
        assertEquals(Kind.WATER_REMIND_OFF, kind("stop water reminders"));
        assertEquals(Kind.WATER_REMIND_OFF, kind("stop reminding me to drink water"));
        assertEquals(Kind.WATER_REMIND_OFF, kind("turn off the water reminder"));
        assertNull(kind("remind me to water the plants"));
        assertNull(kind("remind me to pay the water bill"));
        assertNull(kind("remind me to buy a water bottle"));
        assertTrue(HealthCommands.isEarly(Kind.WATER_REMIND_ON));
        assertFalse(HealthCommands.isEarly(Kind.WATER_LOG));
    }

    @Test
    public void eyes() {
        Cmd c = HealthCommands.parse("remind me to rest my eyes");
        assertEquals(Kind.EYES_ON, c.kind);
        assertEquals(0, c.intervalMinutes);
        Cmd d = HealthCommands.parse("remind me to rest my eyes every 30 minutes for 3 hours");
        assertEquals(30, d.intervalMinutes);
        assertEquals(180, d.spanMinutes);
        assertEquals(Kind.EYES_ON, kind("start eye break reminders"));
        assertEquals(Kind.EYES_OFF, kind("stop eye break reminders"));
        assertNull(kind("what is the 20 20 20 rule"));
    }

    @Test
    public void bedtime() {
        Cmd c = HealthCommands.parse("remind me to sleep at 11 pm");
        assertEquals(Kind.BEDTIME_ON, c.kind);
        assertArrayEquals(new int[]{23, 0}, c.clock);
        assertArrayEquals(new int[]{22, 30}, HealthCommands.parse("remind me to go to bed at 10:30 pm").clock);
        assertArrayEquals(new int[]{22, 0}, HealthCommands.parse("remind me to sleep at 10").clock);
        assertArrayEquals(new int[]{0, 0}, HealthCommands.parse("set my bedtime to 12").clock);
        assertArrayEquals(new int[]{23, 0}, HealthCommands.parse("set a bedtime reminder for eleven pm").clock);
        assertNull(HealthCommands.parse("set a bedtime reminder").clock);
        assertEquals(Kind.BEDTIME_OFF, kind("stop the bedtime reminder"));
        assertEquals(Kind.BEDTIME_OFF, kind("stop reminding me to sleep"));
        assertEquals(Kind.BEDTIME_STATUS, kind("what's my bedtime"));
        assertNull(kind("remind me to sleep early tomorrow"));
        assertNull(kind("remind me to sleep in 30 minutes"));
        assertNull(kind("tell me a bedtime story"));
        assertNull(kind("set a bedtime story"));
    }

    @Test
    public void bmi() {
        assertEquals(Kind.BMI, kind("calculate my bmi i am 70 kg and 175 cm"));
        assertEquals(Kind.BMI, kind("what is my bmi"));
        assertEquals(Kind.BMI, kind("check my body mass index"));
        assertNull(kind("what is bmi"));
        assertNull(kind("what is a healthy bmi for indians"));
    }

    @Test
    public void breathing() {
        assertEquals(Kind.BREATHING, kind("guide me through breathing"));
        assertEquals(Kind.BREATHING, kind("i'm stressed"));
        assertEquals(Kind.BREATHING, kind("i am feeling very anxious"));
        assertEquals(Kind.BREATHING, kind("i'm stressed about my exam"));
        assertEquals(Kind.BREATHING, kind("help me relax"));
        assertEquals(Kind.BREATHING, kind("breathing exercise"));
        assertNull(kind("i'm stressed and have chest pain"));
        assertNull(kind("i can't breathe help me relax"));
        assertNull(kind("emergency"));
        assertNull(kind("i need help urgently"));
        assertNull(kind("help"));
        assertNull(kind("i'm stressed call for help"));
    }

    @Test
    public void screenTime() {
        Cmd c = HealthCommands.parse("how long did i use my phone today");
        assertEquals(Kind.SCREEN_TIME, c.kind);
        assertNull(c.app);
        assertEquals("instagram", HealthCommands.parse("how much time on instagram today").app);
        assertEquals("youtube", HealthCommands.parse("how much time did i spend on youtube today").app);
        assertEquals("whatsapp", HealthCommands.parse("how long have i been on whatsapp today").app);
        assertEquals("gmail", HealthCommands.parse("screen time for gmail").app);
        assertNull(HealthCommands.parse("what's my screen time").app);
        assertTrue(HealthCommands.parse("how long did i use my phone yesterday").yesterday);
        assertEquals(Kind.SCREEN_TIME, kind("phone usage today"));
        assertNull(kind("how much did i spend on amazon today"));
        assertNull(kind("how long did i sleep"));
        assertNull(kind("how long have i been in chennai"));
        assertNull(kind("how long did i spend in the gym today"));
        assertNull(kind("change screen timeout"));
    }
}
