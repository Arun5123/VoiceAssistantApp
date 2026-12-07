package com.example.voiceassistant.features.digest;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class DigestTimeTest {
    private static void t(String text, int h, int m) {
        assertArrayEquals(text, new int[]{h, m}, DigestTime.parse(text));
    }

    @Test
    public void clockTimes() {
        t("give me a daily digest at 8 am", 8, 0);
        t("8:30 pm", 20, 30);
        t("at 7.15 a.m.", 7, 15);
        t("20:00", 20, 0);
        t("12 am", 0, 0);
        t("12 pm", 12, 0);
        t("at noon", 12, 0);
    }

    @Test
    public void spokenTimes() {
        t("seven in the morning", 7, 0);
        t("seven thirty pm", 19, 30);
        t("half past 7 in the evening", 19, 30);
        t("quarter to 9", 8, 45);
        t("at 9 o'clock at night", 21, 0);
        t("8 o'clock in the morning", 8, 0);
    }

    @Test
    public void bareHourIsReadSensibly() {
        t("at 8", 8, 0);
        t("change my digest time to 6", 18, 0);
        t("at 11", 11, 0);
    }

    @Test
    public void noTime() {
        assertNull(DigestTime.parse("change my digest time"));
        assertNull(DigestTime.parse("stop the digest"));
        assertNull(DigestTime.parse(null));
    }

    @Test
    public void speaking() {
        assertEquals("8 AM", DigestTime.english(8, 0));
        assertEquals("7:30 PM", DigestTime.english(19, 30));
        assertEquals("12 AM", DigestTime.english(0, 0));
        assertEquals("காலை 8 மணி", DigestTime.tamil(8, 0));
    }
}
