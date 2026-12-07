package com.example.voiceassistant.features.survival;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class SurvivalStoreTest {
    private static SurvivalStore fresh() throws Exception {
        return new SurvivalStore(new File(Files.createTempDirectory("surv").toFile(), "survival"));
    }

    @Test
    public void heartbeatIsTheFileTime() throws Exception {
        SurvivalStore s = fresh();
        assertEquals(0L, s.lastHeartbeat());
        s.touchHeartbeat(1_700_000_000_000L);
        assertEquals(1_700_000_000_000L, s.lastHeartbeat());
        s.touchHeartbeat(1_700_000_060_000L);
        assertEquals(1_700_000_060_000L, s.lastHeartbeat());
    }

    @Test
    public void ringKeepsNewestThirtyWithoutDuplicates() throws Exception {
        SurvivalStore s = fresh();
        List<ExitRecord> in = new ArrayList<>();
        for (int i = 0; i < 40; i++) in.add(new ExitRecord(1000L + i, 10, 125, "d|" + i));
        assertTrue(s.addExits(in));
        assertFalse("same again changes nothing", s.addExits(in));
        List<ExitRecord> out = s.readRing();
        assertEquals(ExitRing.CAPACITY, out.size());
        assertEquals(1010L, out.get(0).timestamp);
        assertEquals(1039L, out.get(out.size() - 1).timestamp);
        assertEquals("d/39", out.get(out.size() - 1).description);
    }

    @Test
    public void damagedLinesAreSkipped() {
        List<ExitRecord> l = ExitRing.decode("garbage\n5|10|125|ok\n|||\n6|x|1|bad\n7|3|400|\n");
        assertEquals(2, l.size());
        assertNull(ExitRecord.decode("nope"));
    }

    @Test
    public void valuesPersist() throws Exception {
        File dir = new File(Files.createTempDirectory("surv2").toFile(), "s");
        SurvivalStore s = new SurvivalStore(dir);
        assertEquals(7L, s.getLong("k", 7L));
        s.putLong("k", 99L);
        assertEquals(99L, new SurvivalStore(dir).getLong("k", 7L));
    }

    @Test
    public void mergeOrdersOldestFirst() {
        List<ExitRecord> m = ExitRing.merge(Arrays.asList(new ExitRecord(5, 3, 125, "")),
                Arrays.asList(new ExitRecord(2, 3, 125, ""), new ExitRecord(5, 3, 125, "")), 30);
        assertEquals(2, m.size());
        assertEquals(2L, m.get(0).timestamp);
    }
}
