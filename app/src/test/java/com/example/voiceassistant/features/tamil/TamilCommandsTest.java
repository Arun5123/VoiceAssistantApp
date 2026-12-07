package com.example.voiceassistant.features.tamil;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;

public class TamilCommandsTest {
    private static TamilCommands.Command p(String s) {
        return TamilCommands.parse(s);
    }

    @Test
    public void rahuKalamPhrasings() {
        for (String s : new String[]{"when is rahu kalam today", "rahu kalam tomorrow", "what is the rahu period today",
                "rahukalam", "tell me rahu kaalam", "what time is rahu kalam", "raghu kalam today", "ராகு காலம் எப்போது"}) {
            TamilCommands.Command c = p(s);
            assertNotNull(s, c);
            assertEquals(s, TamilCommands.Type.PERIOD, c.type);
            assertEquals(s, TamilCommands.Period.RAHU, c.period);
        }
        assertEquals(1, p("rahu kalam tomorrow").dayOffset);
        assertEquals(0, p("when is rahu kalam today").dayOffset);
    }

    @Test
    public void otherPeriods() {
        assertEquals(TamilCommands.Period.YAMA, p("yamagandam today").period);
        assertEquals(TamilCommands.Period.YAMA, p("when is ema kandam").period);
        assertEquals(TamilCommands.Period.KULIGAI, p("kuligai time tomorrow").period);
        assertEquals(TamilCommands.Period.KULIGAI, p("gulika kalam today").period);
        assertEquals(TamilCommands.Period.ABHIJIT, p("good time today").period);
        assertEquals(TamilCommands.Period.ABHIJIT, p("what is the auspicious time today").period);
        assertEquals(TamilCommands.Period.ALL_BAD, p("inauspicious time today").period);
    }

    @Test
    public void isItRahuKalamNow() {
        TamilCommands.Command c = p("is it rahu kalam now");
        assertEquals(TamilCommands.Period.RAHU, c.period);
        assertTrue(c.now);
        assertFalse(p("rahu kalam tomorrow").now);
        assertEquals(TamilCommands.Period.ABHIJIT, p("is it a good time now").period);
        assertTrue(p("is it a good time now").now);
        assertTrue(p("good time now").now);
    }

    @Test
    public void sunrise() {
        TamilCommands.Command c = p("what time is sunset");
        assertEquals(TamilCommands.Type.SUN, c.type);
        assertEquals(TamilCommands.Sun.SUNSET, c.sun);
        assertNull(c.place);
        assertEquals(TamilCommands.Sun.SUNRISE, p("what time is sunrise tomorrow").sun);
        assertEquals(1, p("what time is sunrise tomorrow").dayOffset);
        assertEquals(TamilCommands.Sun.BOTH, p("sunrise and sunset today").sun);
        assertEquals("madurai", p("sunset in madurai").place);
        assertEquals("madurai", p("when is sunset in madurai tomorrow").place);
        assertEquals("ooty", p("rahu kalam in ooty").place);
        assertNull(p("rahu kalam in tamil").place);
    }

    @Test
    public void tamilDate() {
        assertEquals(TamilCommands.Type.TAMIL_DATE, p("what is the tamil date today").type);
        TamilCommands.Command m = p("which tamil month is this");
        assertEquals(TamilCommands.Type.TAMIL_DATE, m.type);
        assertTrue(m.monthOnly);
        assertEquals(1, p("tamil date tomorrow").dayOffset);
        assertEquals(TamilCommands.Type.TAMIL_DATE, p("இன்று தமிழ் தேதி என்ன").type);
    }

    @Test
    public void kural() {
        TamilCommands.Command c = p("thirukkural 100");
        assertEquals(TamilCommands.Type.KURAL, c.type);
        assertEquals(TamilCommands.KuralMode.NUMBER, c.kuralMode);
        assertEquals(100, c.kuralNumber);
        assertEquals(391, p("kural number 391").kuralNumber);
        assertEquals(391, p("thirukkural three hundred and ninety one").kuralNumber);
        assertEquals(1330, p("thirukkural one thousand three hundred thirty").kuralNumber);
        assertEquals(TamilCommands.KuralMode.DAILY, p("kural of the day").kuralMode);
        assertEquals(TamilCommands.KuralMode.DAILY, p("today's thirukkural").kuralMode);
        TamilCommands.Command t = p("a kural about friendship");
        assertEquals(TamilCommands.KuralMode.TOPIC, t.kuralMode);
        assertEquals("friendship", t.topic);
        assertEquals("patience", p("tell me a thirukkural on patience").topic);
        assertEquals(TamilCommands.KuralMode.RANDOM, p("tell me a thirukkural").kuralMode);
        assertEquals(TamilCommands.KuralMode.RANDOM, p("tell me one kural").kuralMode);
        assertEquals(TamilCommands.KuralMode.NEXT, p("next kural").kuralMode);
        assertEquals(TamilCommands.KuralMode.DAILY, p("tell me a kural for today").kuralMode);
        assertNull(p("who wrote thirukkural"));
        assertNull(p("what is a kural"));
    }

    @Test
    public void proverb() {
        assertEquals(TamilCommands.Type.PROVERB, p("tell me a tamil proverb").type);
        assertEquals(TamilCommands.Type.PROVERB, p("பழமொழி சொல்லு").type);
        assertEquals(TamilCommands.Type.PROVERB, p("say a proverb").type);
        assertEquals(TamilCommands.Type.PROVERB, p("another proverb").type);
        assertNull(p("what does the proverb a stitch in time mean"));
    }

    @Test
    public void holidays() {
        TamilCommands.Command c = p("is today a holiday");
        assertEquals(TamilCommands.Type.HOLIDAY, c.type);
        assertEquals(TamilCommands.HolidayMode.ON_DAY, c.holidayMode);
        assertEquals(0, c.dayOffset);
        assertEquals(1, p("is tomorrow a holiday").dayOffset);
        assertEquals(TamilCommands.HolidayMode.NEXT, p("next holiday").holidayMode);
        assertEquals(TamilCommands.HolidayMode.NEXT, p("when is the next public holiday").holidayMode);
        assertEquals(TamilCommands.HolidayMode.NAMED, p("when is pongal holiday").holidayMode);
        assertEquals(TamilCommands.HolidayMode.NAMED, p("is deepavali a holiday").holidayMode);
        TamilCommands.Command m = p("holidays in december");
        assertEquals(TamilCommands.HolidayMode.MONTH, m.holidayMode);
        assertEquals(12, m.month);
        assertEquals(TamilCommands.HolidayMode.MONTH, p("holidays this month").holidayMode);
        assertEquals(TamilCommands.HolidayMode.COUNT, p("how many holidays in 2027").holidayMode);
        assertEquals(2027, p("how many holidays in 2027").year);
        assertNull(p("plan a holiday trip to goa"));
        assertNull(p("book a holiday package"));
    }

    @Test
    public void leavesOtherCommandsAlone() {
        assertNull(p("what time is it"));
        assertNull(p("remind me at sunset to water the plants"));
        assertNull(p("set an alarm for sunrise"));
        assertNull(p("send a message to ravi saying happy holiday"));
        assertNull(p("what's the date today"));
        assertNull(p("what is the weather today"));
        assertNull(p("translate this to tamil"));
        assertNull(p("call amma"));
        assertNull(p("have a good time"));
        assertNull(p("who is raghu dixit"));
        assertNull(p("who is dawn french"));
        assertNull(p("open thirukkural app"));
        assertNull(p("play thirukkural songs on youtube"));
        assertNull(p("add a holiday to my calendar"));
        assertNull(p("what is a proverb"));
        assertNull(p("is it a good time for a walk"));
        assertNull(p("marriage muhurtham dates in 2027"));
        assertNull(p("holiday inn chennai"));
    }

    @Test
    public void reviewKeeps() {
        assertEquals(TamilCommands.Period.RAHU, p("when is rahu today").period);
        assertEquals(TamilCommands.Sun.SUNRISE, p("what time is dawn").sun);
        assertEquals(TamilCommands.Type.TAMIL_DATE, p("what is the tamil calendar date today").type);
        assertNull(p("what time is sunrise for the week").place);
    }

    @Test
    public void weekdayOffset() {
        LocalDate fri = LocalDate.of(2026, 10, 30);
        assertEquals(3, TamilCommands.dayOffset("rahu kalam on monday", fri));
        assertEquals(0, TamilCommands.dayOffset("rahu kalam on friday", fri));
        assertEquals(7, TamilCommands.dayOffset("rahu kalam next friday", fri));
        assertEquals(2, TamilCommands.dayOffset("rahu kalam day after tomorrow", fri));
    }
}
