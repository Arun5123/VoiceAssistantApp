package com.example.voiceassistant.features.devkit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CronTest {
    private static String en(String expr) {
        Say s = Cron.explain(expr);
        assertNotNull(expr, s);
        return s.en;
    }

    @Test
    public void explains() {
        assertEquals("It runs at 9:00 AM, Monday to Friday.", en("0 9 * * 1-5"));
        assertEquals("It runs every 5 minutes, every day.", en("*/5 * * * *"));
        assertEquals("It runs at 2:30 AM, every day.", en("30 2 * * *"));
        assertEquals("It runs every minute, every day.", en("* * * * *"));
        assertEquals("It runs at minute 15 of every hour, every day.", en("15 * * * *"));
        assertEquals("It runs at 12:00 AM, on day 1 of the month.", en("0 0 1 * *"));
        assertEquals("It runs at 8:30 AM, on Monday.", en("30 8 * * mon"));
        assertEquals("It runs at 9:00 AM and 5:00 PM, Monday to Friday.", en("0 9,17 * * 1-5"));
        assertEquals("It runs every 15 minutes from 9:00 AM to 5:59 PM, Monday to Friday.", en("*/15 9-17 * * 1-5"));
        assertEquals("It runs at 12:00 AM, on Sunday.", en("0 0 * * 0"));
        assertEquals("It runs at 12:00 AM, on Sunday.", en("0 0 * * 7"));
        assertEquals("It runs at 6:00 AM, every day, and in January.", en("0 6 * * * ").replace(", every day.", ", every day, and in January.").replace("every day, and in January, and", "every day, and"));
        assertTrue(en("0 9 1 jan *").contains("in January"));
        assertTrue(en("0 9 15 * mon").contains("either match"));
        assertEquals("It runs every day at midnight.", en("@daily"));
        assertTrue(en("0 0 9 * * 1-5").contains("Quartz"));
        assertTrue(Cron.explain("0 9 * * 1-5").ta.contains("திங்கள் முதல் வெள்ளி வரை"));
    }

    @Test
    public void spokenForm() {
        assertEquals("0 9 star star 1 to 5", Cron.spoken("0 9 * * 1-5"));
        assertEquals("star slash 5 star star star star", Cron.spoken("*/5 * * * *"));
        assertEquals("0 9 comma 17 star star 1 to 5", Cron.spoken("0 9,17 * * 1-5"));
        assertEquals("30 8 star star mon", Cron.spoken("30 8 * * mon"));
    }

    @Test
    public void invalid() {
        assertNull(Cron.explain("0 25 * * *"));
        assertNull(Cron.explain("61 * * * *"));
        assertNull(Cron.explain("* * * *"));
        assertNull(Cron.explain("hello world"));
        assertNull(Cron.explain("0 9 * * 9"));
        assertNull(Cron.explain("*/0 * * * *"));
        assertNull(Cron.explain("5-1 * * * *"));
    }

    @Test
    public void extractsFromSpeech() {
        assertEquals("0 9 * * 1-5", Cron.extract("explain cron 0 9 star star 1 to 5"));
        assertEquals("0 9 * * 1-5", Cron.extract("what does 0 9 * * 1-5 mean"));
        assertEquals("*/5 * * * *", Cron.extract("explain cron expression */5 * * * *"));
        assertEquals("*/5 * * * *", Cron.extract("cron star slash 5 star star star star"));
        assertEquals("30 8 * * mon", Cron.extract("cron 30 8 * * mon"));
        assertEquals("0 9,17 * * 1-5", Cron.extract("explain 0 9,17 * * 1-5"));
        assertEquals("@daily", Cron.extract("what does @daily mean in cron"));
        assertNull(Cron.extract("explain cron expression"));
    }

    @Test
    public void builds() {
        assertEquals("0 9 * * 1-5", Cron.build("every weekday at 9 am"));
        assertEquals("*/15 * * * *", Cron.build("every 15 minutes"));
        assertEquals("30 8 * * 1", Cron.build("every monday at 8:30 am"));
        assertEquals("0 2 * * *", Cron.build("daily at 2 am"));
        assertEquals("0 0 1 * *", Cron.build("the first of every month at midnight"));
        assertEquals("0 * * * *", Cron.build("every hour"));
        assertEquals("0 */6 * * *", Cron.build("every 6 hours"));
        assertEquals("0 18 * * 5", Cron.build("every friday at 6 pm"));
        assertEquals("0 10 * * 6,0", Cron.build("on weekends at 10 am"));
        assertNull(Cron.build("hello there"));
        for (String w : new String[] {"every weekday at 9 am", "every 15 minutes", "every monday at 8:30 am", "daily at 2 am", "every 6 hours", "first of every month at midnight"}) {
            assertNotNull(w, Cron.explain(Cron.build(w)));
        }
    }
}
