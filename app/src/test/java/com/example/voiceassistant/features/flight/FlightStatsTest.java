package com.example.voiceassistant.features.flight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

public class FlightStatsTest {
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final long DAY = 1_800_000_000_000L;

    private static FlightRecord cmd(long at, String handler, String pass, String... outcomes) {
        FlightRecord r = FlightRecord.command(at, false, 3, "h" + at, null);
        r.handler = handler;
        r.pass = pass;
        for (String o : outcomes) r.add(o);
        return r;
    }

    private static List<FlightRecord> sample() {
        List<FlightRecord> all = new ArrayList<>();
        all.add(cmd(DAY + 1_000, "weather", FlightRecord.EARLY));
        all.add(cmd(DAY + 2_000, "trader", FlightRecord.EARLY, FlightRecord.ERROR));
        all.add(cmd(DAY + 3_000, FlightRecord.WEB, FlightRecord.WEB, FlightRecord.WEB_NONE));
        all.add(cmd(DAY + 4_000, "trader", FlightRecord.EARLY));
        all.add(FlightRecord.mark(DAY + 5_000, DAY + 4_000, FlightRecord.WRONG));
        all.add(FlightRecord.note(DAY + 6_000, "it didn't hear me at market open", "trader:ok"));
        return all;
    }

    @Test
    public void todayCountsProblemsAndReadsTheNote() {
        String en = FlightStats.today(sample(), DAY, DAY + 10_000, IST, false);
        assertTrue(en, en.startsWith("4 commands today."));
        assertTrue(en, en.contains("1 error"));
        assertTrue(en, en.contains("1 question I couldn't answer"));
        assertTrue(en, en.contains("1 reply you flagged"));
        assertTrue(en, en.contains("you said it was wrong"));
        assertTrue(en, en.contains("Your note: it didn't hear me at market open"));
        String ta = FlightStats.today(sample(), DAY, DAY + 10_000, IST, true);
        assertTrue(ta, ta.startsWith("இன்று 4 கட்டளைகள்"));
        for (String s : new String[]{en, ta}) assertFalse(s, s.toLowerCase().contains("sir"));
    }

    @Test
    public void quietDay() {
        assertEquals("Nothing recorded today yet.", FlightStats.today(new ArrayList<>(), DAY, DAY + 1, IST, false));
        List<FlightRecord> ok = new ArrayList<>();
        ok.add(cmd(DAY + 1, "weather", FlightRecord.EARLY));
        assertEquals("1 command today, and nothing went wrong.", FlightStats.today(ok, DAY, DAY + 10, IST, false));
    }

    @Test
    public void weekNeverListsTheSafetySetAsUnused() {
        List<String> ids = Arrays.asList("weather", "trader", "games", "safety_sos", "meds", "friend_crisis", "safety_guard");
        String en = FlightStats.week(sample(), DAY, DAY + 10_000, ids,
                new HashSet<>(Arrays.asList("safety_sos", "meds", "friend_crisis", "safety_guard")), false);
        assertTrue(en, en.contains("Most used: trader (2), weather (1)"));
        assertTrue(en, en.contains("Failing most: trader (2)"));
        assertTrue(en, en.contains("1 feature went unused, for example games"));
        assertFalse(en, en.contains("sos"));
        assertFalse(en, en.contains("meds"));
        assertTrue(en, en.contains("safety features always stay on"));
        String ta = FlightStats.week(sample(), DAY, DAY + 10_000, ids, new HashSet<>(), true);
        assertTrue(ta, ta.startsWith("இந்த வாரம் 4 கட்டளைகள்."));
    }

    @Test
    public void usageCountsOnlyFeatures() {
        Map<String, Integer> u = FlightStats.usage(sample(), DAY, DAY + 10_000);
        assertEquals(Integer.valueOf(2), u.get("trader"));
        assertFalse(u.containsKey(FlightRecord.WEB));
    }
}
