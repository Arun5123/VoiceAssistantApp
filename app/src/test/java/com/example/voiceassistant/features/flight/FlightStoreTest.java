package com.example.voiceassistant.features.flight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.file.Files;
import java.util.Collections;
import java.util.List;

/** The ring buffer on disk and the line format. */
public class FlightStoreTest {
    @Test
    public void recordRoundTripsWithEscapes() {
        FlightRecord n = FlightRecord.note(5, "a\ttab\nnewline \\ slash", "x:ok,y:error");
        FlightRecord back = FlightRecord.decode(n.encode());
        assertEquals("a\ttab\nnewline \\ slash", back.text);
        assertEquals("x:ok,y:error", back.context);
        assertFalse(n.encode().contains("\n"));
        FlightRecord c = FlightRecord.command(7, true, 3, "abcd1234", null);
        c.handler = "weather";
        c.pass = FlightRecord.EARLY;
        c.latencyMs = 420;
        c.add(FlightRecord.WEB_NONE);
        c.add(FlightRecord.REPEAT);
        FlightRecord d = FlightRecord.decode(c.encode());
        assertEquals("weather", d.handler);
        assertEquals(420, d.latencyMs);
        assertTrue(d.locked);
        assertEquals(FlightRecord.WEB_NONE, d.outcome());
        assertTrue(d.outcomes.contains(FlightRecord.REPEAT));
        assertNull(FlightRecord.decode("garbage line"));
        assertNull(FlightRecord.decode("cmd\th=x")); // torn: no time
    }

    @Test
    public void staysUnderTwoHalves() throws Exception {
        File dir = Files.createTempDirectory("ring").toFile();
        FlightStore s = new FlightStore(dir, 4_000);
        for (int i = 0; i < 2_000; i++) {
            FlightRecord r = FlightRecord.command(i + 1, false, 4, "deadbeef", null);
            r.handler = "feature" + (i % 7);
            assertTrue(s.append(Collections.singletonList(r)));
        }
        assertTrue("size " + s.size(), s.size() <= 8_200);
        List<FlightRecord> all = s.readAll();
        assertFalse(all.isEmpty());
        assertEquals(2_000, all.get(all.size() - 1).at); // newest kept
        assertTrue(all.get(0).at > 1_000); // oldest dropped
        for (int i = 1; i < all.size(); i++) assertTrue(all.get(i).at > all.get(i - 1).at);
    }

    @Test
    public void defaultSizeIsAboutHalfAMegabyte() {
        assertEquals(500 * 1024, 2 * FlightRules.HALF_BYTES);
    }

    @Test
    public void rewriteAndWipe() throws Exception {
        File dir = Files.createTempDirectory("ring").toFile();
        FlightStore s = new FlightStore(dir);
        FlightRecord r = FlightRecord.command(1, false, 2, "h", "hello there");
        s.append(Collections.singletonList(r));
        assertEquals(1, s.rewrite(x -> { x.text = null; return x; }));
        assertNull(s.readAll().get(0).text);
        assertEquals(0, s.rewrite(x -> x));
        File out = new File(dir, "export/out.txt");
        assertTrue(s.export(out, "# header"));
        assertTrue(new String(Files.readAllBytes(out.toPath()), "UTF-8").startsWith("# header\ncmd\t"));
        s.wipe();
        assertTrue(s.readAll().isEmpty());
        assertEquals(0, s.size());
    }
}
