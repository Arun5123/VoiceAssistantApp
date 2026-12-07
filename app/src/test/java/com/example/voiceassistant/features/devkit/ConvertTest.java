package com.example.voiceassistant.features.devkit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;

public class ConvertTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 14);

    @Test
    public void numberBases() {
        assertEquals("255 in decimal is F F in hexadecimal. Written out: 0xFF.", Convert.base("convert 255 to hex").en);
        assertEquals("255 in decimal is 1111, 1111 in binary. Written out: 0b11111111.", Convert.base("255 in binary").en);
        assertEquals("0xFF", Convert.baseLiteral("convert 255 to hexadecimal"));
        assertEquals("255", Convert.baseLiteral("0xff to decimal"));
        assertEquals("F F in hexadecimal is 255 in decimal.", Convert.base("0xff to decimal").en);
        assertEquals("10", Convert.baseLiteral("what is 1010 binary in decimal"));
        assertEquals("0o17", Convert.baseLiteral("15 to octal"));
        assertEquals("0xFF", Convert.baseLiteral("hex of 255"));
        assertEquals("255", Convert.baseLiteral("ff hex to decimal"));
        assertEquals("0b101", Convert.baseLiteral("5 in binary"));
        assertNull(Convert.base("what is the decimal point"));
        assertNull(Convert.base("hello to hex"));
        assertTrue(Convert.base("255 to hex").ta.contains("ஹெக்சாடெசிமல்"));
    }

    @Test
    public void epoch() {
        // 1700000000 is Tuesday 14 November 2023, 22:13:20 UTC = Wednesday 15 November 2023, 3:43 AM IST
        Say s = Convert.epochToDate("epoch 1700000000 to date");
        assertEquals("That epoch in seconds is Wednesday 15 November 2023, 3:43 AM India time, which is 10:13 PM UTC.", s.en);
        assertEquals(s.en.replace("seconds", "milliseconds"), Convert.epochToDate("convert timestamp 1700000000000").en);
        assertNull(Convert.epochToDate("epoch of today"));
        assertTrue(Convert.nowEpoch(1700000000123L).en.contains("1700000000 seconds"));
        Say d = Convert.dateToEpoch("epoch for 25 december 2026 at 9 am", TODAY);
        assertNotNull(d);
        // 25 Dec 2026 09:00 IST = 03:30 UTC = 1798169400
        assertTrue(d.en, d.en.contains("1798169400 seconds"));
        assertEquals("1798169400", Convert.epochOfLiteral(d));
        Say t = Convert.dateToEpoch("epoch for tomorrow 9 am", TODAY);
        assertNotNull(t);
        assertTrue(t.en, t.en.contains("Sunday 15 November 2026, 9:00 AM"));
    }

    @Test
    public void bytes() {
        assertEquals("2 GB is 2,048 MB, counting 1024 per step.", Convert.bytes("convert 2 gb to mb").en);
        assertEquals("5 GB is 5,120 MB, counting 1024 per step.", Convert.bytes("how many mb in 5 gb").en);
        assertEquals("1,500,000 B is 1.431 MB, counting 1024 per step.", Convert.bytes("1500000 bytes in mb").en);
        assertEquals("512 MB is 0.5 GB, counting 1024 per step.", Convert.bytes("512 mb to gb").en);
        assertEquals("1 TB is 1,024 GB, counting 1024 per step.", Convert.bytes("1 tb in gb").en);
        assertNull(Convert.bytes("2 gb"));
        assertNull(Convert.bytes("5 apples to oranges"));
    }

    @Test
    public void encodings() {
        assertEquals("aGVsbG8gd29ybGQ=", Convert.base64Encode("hello world"));
        assertEquals("hello world", Convert.base64Decode("aGVsbG8gd29ybGQ="));
        assertEquals("hello world", Convert.base64Decode("aGVsbG8gd29ybGQ"));
        assertEquals("hello", Convert.base64Decode("aGVsbG8"));
        assertNull(Convert.base64Decode("not base64!"));
        assertNull(Convert.base64Decode(""));
        assertEquals("hello%20world%20%26%20more", Convert.urlEncode("hello world & more"));
        assertEquals("hello world & more", Convert.urlDecode("hello%20world%20%26%20more"));
        assertEquals("say \\\"hi\\\"\\nnext\\tline \\\\ done", Convert.jsonEscape("say \"hi\"\nnext\tline \\ done"));
        assertEquals("say \"hi\"\nnext", Convert.jsonUnescape("say \\\"hi\\\"\\nnext"));
        assertEquals("é", Convert.jsonUnescape("\\u00e9"));
        assertEquals("வணக்கம்", Convert.base64Decode(Convert.base64Encode("வணக்கம்")));
    }

    @Test
    public void timeZones() {
        java.util.function.Function<String, String> places = PlaceLookup.fn();
        // 15 Nov 2026: India UTC+5:30, New York EST (UTC-5), London GMT
        assertEquals("3:00 PM in IST is 4:30 AM in New York.", Convert.zoneConvert("meeting at 3 pm ist what time in new york", TODAY, places).en);
        assertEquals("10:00 AM in PST is 11:30 PM in IST.", Convert.zoneConvert("convert 10 am pst to ist", TODAY, places).en);
        assertEquals("9:00 AM in London is 2:30 PM in Chennai.", Convert.zoneConvert("when it is 9 am in london what time is it in chennai", TODAY, places).en);
        Say next = Convert.zoneConvert("convert 11 pm pst to ist", TODAY, places);
        assertTrue(next.en, next.en.contains("12:30 PM the next day"));
        assertNull(Convert.zoneConvert("what is 3 plus 4", TODAY, places));
        assertNull(Convert.zoneConvert("meeting at 3 pm", TODAY, places));
    }

    @Test
    public void sprint() {
        assertEquals("Your sprint is 60 percent done: 12 of 20.", Convert.sprint("sprint progress 12 of 20 points").en);
        assertTrue(Convert.sprint("sprint 8 out of 13 story points").en.startsWith("Your sprint is 61.5 percent done: 8 of 13."));
        assertTrue(Convert.sprint("day 6 of a 10 day sprint with 12 of 20 points done").en.contains("on track"));
        assertTrue(Convert.sprint("day 8 of 10 sprint 8 of 20 points").en.contains("behind"));
        assertTrue(Convert.sprint("day 2 of 10 sprint 10 of 20 points").en.contains("ahead"));
        assertNull(Convert.sprint("sprint planning"));
        assertNull(Convert.sprint("sprint 5 of 0 points"));
    }
}
