package com.example.voiceassistant.features.tamil;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;

public class TamilTextTest {
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private static long at(int h, int m) {
        return LocalDate.of(2026, 10, 30).atTime(h, m).atZone(IST).toInstant().toEpochMilli();
    }

    @Test
    public void times() {
        assertEquals("10:36 AM", TamilText.time(at(10, 36), IST, false));
        assertEquals("12:03 PM", TamilText.time(at(12, 3), IST, false));
        assertEquals("காலை 6:02", TamilText.time(at(6, 2), IST, true));
        assertEquals("மாலை 5:43", TamilText.time(at(17, 43), IST, true));
        assertEquals("மதியம் 12:00", TamilText.time(at(12, 0), IST, true));
        // Seconds round to the nearest minute.
        assertEquals("10:37 AM", TamilText.time(at(10, 36) + 40_000, IST, false));
    }

    @Test
    public void periodReplies() {
        Panchang.Window w = Panchang.window(Panchang.Kind.RAHU, DayOfWeek.FRIDAY, at(6, 0), at(18, 0));
        LocalDate d = LocalDate.of(2026, 10, 30);
        assertEquals("Today's Rahu kalam is from 10:30 AM to 12:00 PM.",
                TamilText.periodReply(w, Panchang.Kind.RAHU, 0, d, null, IST, false));
        assertEquals("இன்று ராகு காலம் காலை 10:30 முதல் மதியம் 12:00 வரை.",
                TamilText.periodReply(w, Panchang.Kind.RAHU, 0, d, null, IST, true));
        assertTrue(TamilText.periodReply(w, Panchang.Kind.RAHU, 1, d, "Madurai", IST, false)
                .startsWith("Tomorrow's Rahu kalam in Madurai is from"));
        assertTrue(TamilText.periodReply(null, Panchang.Kind.ABHIJIT, 0, d, null, IST, false).contains("Wednesdays"));
    }

    @Test
    public void nowReplies() {
        Panchang.Window w = Panchang.window(Panchang.Kind.RAHU, DayOfWeek.FRIDAY, at(6, 0), at(18, 0));
        assertTrue(TamilText.nowReply(Panchang.Kind.RAHU, w, null, at(11, 0), IST, false)
                .startsWith("Yes, it's Rahu kalam right now, until 12:00 PM. That's 60 more minutes."));
        assertTrue(TamilText.nowReply(Panchang.Kind.RAHU, w, null, at(9, 0), IST, false).contains("starting in 1 hour 30 minutes"));
        assertTrue(TamilText.nowReply(Panchang.Kind.RAHU, w, w, at(13, 0), IST, false).contains("is over"));
    }

    @Test
    public void tamilDateReply() {
        TamilCalendar.TamilDate t = TamilCalendar.of(LocalDate.of(2026, 10, 30),
                day -> SolarCalc.sunTimes(day, 13.0827, 80.2707).sunset);
        String en = TamilText.tamilDateReply(t, 0, LocalDate.of(2026, 10, 30), false, false);
        assertEquals("Today is Aippasi 13 in the Tamil calendar, in the year Parabhava, Thiruvalluvar year 2057.", en);
        String ta = TamilText.tamilDateReply(t, 0, LocalDate.of(2026, 10, 30), false, true);
        assertEquals("இன்று பராபவ ஆண்டு, ஐப்பசி 13. திருவள்ளுவர் ஆண்டு 2057.", ta);
        assertTrue(TamilText.tamilDateReply(t, 0, LocalDate.of(2026, 10, 30), true, false).startsWith("It's the Tamil month of Aippasi"));
    }

    @Test
    public void holidayReplies() {
        assertEquals("Yes, today is Deepavali, a Tamil Nadu public holiday.",
                TamilText.holidayOnDayReply(LocalDate.of(2026, 11, 8), 0, false));
        assertTrue(TamilText.holidayOnDayReply(LocalDate.of(2026, 10, 30), 0, false)
                .startsWith("No, today isn't a public holiday. The next public holiday is Deepavali on Sunday, November 8."));
        assertTrue(TamilText.holidayOnDayReply(LocalDate.of(2026, 10, 31), 1, false).contains("Saturday"));
        assertTrue(TamilText.holidayOnDayReply(LocalDate.of(2026, 4, 1), 0, false).contains("banks only"));
        assertEquals("The next Tamil Nadu public holiday is Deepavali on Sunday, November 8, in 9 days.",
                TamilText.nextHolidayReply(LocalDate.of(2026, 10, 30), false));
        assertTrue(TamilText.namedHolidayReply("when is pongal holiday", LocalDate.of(2026, 10, 30), false)
                .startsWith("Pongal is a Tamil Nadu public holiday on Friday, January 15 2027"));
        assertTrue(TamilText.holidayOnDayReply(LocalDate.of(2028, 1, 1), 0, false).contains("2026 and 2027"));
        assertEquals("Tamil Nadu public holidays in December 2026: Christmas on Friday, December 25.",
                TamilText.monthHolidaysReply(2026, 12, false));
    }

    @Test
    public void sunReply() {
        SolarCalc.SunTimes s = SolarCalc.sunTimes(LocalDate.of(2026, 10, 30), 13.0827, 80.2707);
        assertTrue(TamilText.sunReply(TamilCommands.Sun.SUNSET, s, 0, LocalDate.of(2026, 10, 30), null, IST, false)
                .matches("Sunset is at 5:4\\d PM today\\."));
        assertTrue(TamilText.sunReply(TamilCommands.Sun.SUNRISE, s, 0, LocalDate.of(2026, 10, 30), null, IST, true)
                .startsWith("இன்று சூரிய உதயம் காலை 6:0"));
    }
}
