package com.example.voiceassistant.features.briefing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

public class RainForecastTest {
    /** Trimmed real Open-Meteo response (Chennai). */
    private static final String JSON = "{\"latitude\":13.11,\"hourly_units\":{\"time\":\"iso8601\",\"precipitation_probability\":\"%\"},"
            + "\"hourly\":{\"time\":[\"2026-10-30T06:00\",\"2026-10-30T07:00\",\"2026-10-30T12:00\",\"2026-10-30T16:00\",\"2026-10-30T23:00\"],"
            + "\"precipitation_probability\":[70,10,55,65,90]}}";

    @Test
    public void parsesHourly() {
        List<RainForecast.Hour> hours = RainForecast.parseHourly(JSON);
        assertEquals(5, hours.size());
        assertEquals(16, hours.get(3).hour);
        assertEquals(65, hours.get(3).probability);
        assertTrue(RainForecast.parseHourly("{}").isEmpty());
        assertTrue(RainForecast.parseHourly(null).isEmpty());
        assertEquals(0, RainForecast.parseHourly("{\"hourly\":{\"time\":[\"2026-10-30T00:00\"],\"precipitation_probability\":[null]}}")
                .get(0).probability);
    }

    @Test
    public void picksFirstRainyHourAfterNow() {
        List<RainForecast.Hour> hours = RainForecast.parseHourly(JSON);
        assertEquals(16, RainForecast.firstRainyHour(hours, 7, 60)); // 6 AM is past, 11 PM too late
        assertEquals(6, RainForecast.firstRainyHour(hours, 0, 60));
        assertEquals(-1, RainForecast.firstRainyHour(hours, 17, 60));
    }

    @Test
    public void messages() {
        assertEquals("Rain is likely around 4 PM today. Take an umbrella.", RainForecast.message(16, false));
        assertTrue(RainForecast.message(16, true).contains("மாலை 4 மணி"));
    }

    @Test
    public void nextTrigger() {
        ZoneId ist = ZoneId.of("Asia/Kolkata");
        ZonedDateTime early = ZonedDateTime.of(2026, 10, 30, 6, 0, 0, 0, ist);
        assertEquals(ZonedDateTime.of(2026, 10, 30, 7, 0, 0, 0, ist).toInstant().toEpochMilli(), RainForecast.nextTrigger(early));
        ZonedDateTime at7 = ZonedDateTime.of(2026, 10, 30, 7, 0, 0, 0, ist);
        assertEquals(ZonedDateTime.of(2026, 10, 31, 7, 0, 0, 0, ist).toInstant().toEpochMilli(), RainForecast.nextTrigger(at7));
    }
}
