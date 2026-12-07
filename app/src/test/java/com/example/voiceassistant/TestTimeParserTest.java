package com.example.voiceassistant;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * The "set test time" text forms of the debug fake clock. TestTimeParser is debug-only (src/debug) and this source set is
 * shared with the release unit tests, so it is called through DialogueHarness.Clock and skipped in release.
 */
public class TestTimeParserTest {
    @Before
    public void debugVariantOnly() {
        Assume.assumeTrue("release variant: no TestTimeParser", com.example.voiceassistant.features.DialogueHarness.Clock.parserAvailable());
    }

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    /** Saturday 14 Nov 2026, 10:00. */
    private static final long NOW = LocalDateTime.of(2026, 11, 14, 10, 0).atZone(IST).toInstant().toEpochMilli();

    private static LocalDateTime parse(String s) {
        long ms = com.example.voiceassistant.features.DialogueHarness.Clock.parse(s, NOW, IST);
        return ms < 0 ? null : LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(ms), IST);
    }

    @Test
    public void weekdayNamesMeanTheNextSuchDay() {
        assertEquals(LocalDateTime.of(2026, 11, 16, 9, 20), parse("Monday 09:20"));
        assertEquals(LocalDateTime.of(2026, 11, 16, 9, 20), parse("mon 9:20"));
        assertEquals(LocalDateTime.of(2026, 11, 16, 15, 35), parse("monday 3:35 pm"));
        assertEquals(LocalDateTime.of(2026, 11, 14, 15, 35), parse("saturday 15:35"));
        assertEquals(LocalDateTime.of(2026, 11, 21, 9, 0), parse("saturday 09:00"));
    }

    @Test
    public void relativeAndNamedDays() {
        assertEquals(LocalDateTime.of(2026, 11, 15, 8, 40), parse("tomorrow 08:40"));
        assertEquals(LocalDateTime.of(2026, 11, 14, 19, 10), parse("today 19:10"));
        assertEquals(LocalDateTime.of(2026, 11, 14, 11, 30), parse("+90m"));
        assertEquals(LocalDateTime.of(2026, 11, 14, 12, 0), parse("+2h"));
        assertEquals(LocalDateTime.of(2026, 11, 15, 10, 0), parse("+1d"));
        assertEquals(LocalDateTime.of(2026, 11, 16, 9, 20), parse("2026-11-16T09:20"));
        assertEquals(LocalDateTime.of(2026, 11, 16, 9, 20), parse("2026-11-16 09:20"));
    }

    @Test
    public void pastAndNonsenseAreRefused() {
        assertTrue(parse("today 09:00") == null);
        assertTrue(parse("2026-11-14T09:00") == null);
        assertTrue(parse("monday") == null);
        assertTrue(parse("blursday 09:20") == null);
        assertTrue(parse("") == null);
        assertTrue(parse("25:99") == null);
        assertTrue(com.example.voiceassistant.features.DialogueHarness.Clock.parse(null, NOW, IST) < 0);
    }
}
