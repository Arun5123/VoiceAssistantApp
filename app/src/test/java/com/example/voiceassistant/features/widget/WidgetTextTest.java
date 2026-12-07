package com.example.voiceassistant.features.widget;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

/** The widget's words in English and Tamil. */
public class WidgetTextTest {
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");

    private static long at(int month, int day, int h, int m) {
        Calendar c = Calendar.getInstance(IST);
        c.clear();
        c.set(2026, month, day, h, m, 0);
        return c.getTimeInMillis();
    }

    private final long now = at(Calendar.OCTOBER, 31, 15, 0); // Saturday

    @Test
    public void dates() {
        assertEquals("Saturday, 31 October", WidgetText.date(now, IST, false));
        assertEquals("Sunday, 1 November", WidgetText.date(at(Calendar.NOVEMBER, 1, 0, 5), IST, false));
        assertEquals("வியாழன், 1 ஜனவரி", WidgetText.date(at(Calendar.JANUARY, 1, 9, 0), IST, true));
    }

    @Test
    public void whenInEnglish() {
        assertEquals("Today 5:30 PM", WidgetText.when(at(Calendar.OCTOBER, 31, 17, 30), now, IST, false));
        assertEquals("Tomorrow 8 AM", WidgetText.when(at(Calendar.NOVEMBER, 1, 8, 0), now, IST, false));
        assertEquals("Tue 9:05 AM", WidgetText.when(at(Calendar.NOVEMBER, 3, 9, 5), now, IST, false));
        assertEquals("Fri 12 PM", WidgetText.when(at(Calendar.NOVEMBER, 6, 12, 0), now, IST, false));
        assertEquals("7 Nov 12 AM", WidgetText.when(at(Calendar.NOVEMBER, 7, 0, 0), now, IST, false));
        assertEquals("1 Jan 10 AM", WidgetText.when(at(Calendar.JANUARY, 1, 10, 0) + 365L * 86_400_000L, now, IST, false));
    }

    @Test
    public void whenInTamil() {
        assertEquals("இன்று மாலை 5:30", WidgetText.when(at(Calendar.OCTOBER, 31, 17, 30), now, IST, true));
        assertEquals("நாளை காலை 8", WidgetText.when(at(Calendar.NOVEMBER, 1, 8, 0), now, IST, true));
        assertEquals("செவ்வாய் மதியம் 1", WidgetText.when(at(Calendar.NOVEMBER, 3, 13, 0), now, IST, true));
        assertEquals("இன்று இரவு 9:15", WidgetText.when(at(Calendar.OCTOBER, 31, 21, 15), now, IST, true));
        assertEquals("10 நவம்பர் இரவு 2", WidgetText.when(at(Calendar.NOVEMBER, 10, 2, 0), now, IST, true));
    }

    @Test
    public void water() {
        assertEquals("💧 0 of 8 glasses", WidgetText.water(0, 8, false));
        assertEquals("💧 8 glasses · goal reached!", WidgetText.water(8, 8, false));
        assertEquals("💧 3 / 8 குவளை தண்ணீர்", WidgetText.water(3, 8, true));
    }

    @Test
    public void moreAndTalk() {
        assertEquals("", WidgetText.more(0, false));
        assertEquals(" · 2 more", WidgetText.more(2, false));
        assertEquals(" · இன்னும் 2", WidgetText.more(2, true));
        assertEquals("Talk", WidgetText.talk(false));
        assertEquals("பேசு", WidgetText.talk(true));
        assertEquals("Buy milk", WidgetText.capitalise("buy milk"));
        assertEquals("", WidgetText.capitalise(""));
    }
}
