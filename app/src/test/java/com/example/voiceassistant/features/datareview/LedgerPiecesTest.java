package com.example.voiceassistant.features.datareview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;

/** Masking, time ranges, the misses list and the claim ledger. */
public class LedgerPiecesTest {
    @Test
    public void maskerHidesNumbersAndNames() {
        assertEquals("call {name} at {n}", Masker.mask("call Ravi at 9876543210"));
        assertEquals("remind me to pay {name} {n} rupees tomorrow", Masker.mask("remind me to pay priya 500 rupees tomorrow"));
        assertEquals("send {name}'s photo to {name}", Masker.mask("send ravi's photo to Kumar"));
        assertEquals("what is the weather today", Masker.mask("what is the weather today"));
        assertEquals("mail {email}", Masker.mask("mail arun@example.com"));
    }

    @Test
    public void timeRanges() {
        ZoneId z = ZoneId.of("Asia/Kolkata");
        LocalDate wed = LocalDate.of(2026, 11, 18);
        TimeRange r = TimeRange.parse("last week", wed, z);
        assertEquals(LocalDate.of(2026, 11, 9).atStartOfDay(z).toInstant().toEpochMilli(), r.from);
        assertEquals(LocalDate.of(2026, 11, 16).atStartOfDay(z).toInstant().toEpochMilli(), r.to);
        assertEquals("yesterday", TimeRange.parse("yesterday", wed, z).said);
        assertEquals("the last 3 days", TimeRange.parse("the last three days", wed, z).said);
        assertNull(TimeRange.parse("the login bug", wed, z));
    }

    @Test
    public void missesAreScrubbedAndExpire() {
        TestPhone.Ctx ctx = TestPhone.fresh();
        long now = System.currentTimeMillis();
        assertTrue(MissLog.record(ctx, "text 9876543210 hello", Arrays.asList("text {name}=0.5", "call {name}=0.4", "a=0.1", "b=0.1"), now - 20L * 86_400_000L));
        assertTrue(MissLog.list(ctx, now).isEmpty());
        assertTrue(MissLog.record(ctx, "text 9876543210 hello", Arrays.asList("text {name}=0.5", "call {name}=0.4", "a=0.1", "b=0.1"), now));
        MissLog.Miss m = MissLog.list(ctx, now).get(0);
        assertFalse(m.text, m.text.contains("9876"));
        assertEquals(3, m.nearest.size());
        assertEquals(1, MissLog.wipe(ctx));
    }

    @Test
    public void afterMissWording() {
        assertTrue(MissText.afterMiss(Arrays.asList("call ravi=0.70"), false).contains("Say: \"call ravi\""));
        assertTrue(MissText.afterMiss(Arrays.asList("call ravi=0.20"), false).startsWith("I didn't get that"));
        assertTrue(MissText.afterMiss(null, true).matches("(?s).*[\\u0B80-\\u0BFF].*"));
    }

    @Test
    public void capabilityAnswersAreHonestAndBilingual() {
        Capabilities.Cap tamilPrint = Capabilities.asked("can you read tamil");
        assertNotNull(tamilPrint);
        assertEquals(Capabilities.Status.NOT_YET, tamilPrint.status);
        assertTrue(tamilPrint.en.startsWith("Not yet"));
        assertEquals("tamil_speech", Capabilities.asked("can you understand tamil").id);
        assertEquals("tamil_reply", Capabilities.asked("can you speak tamil").id);
        for (String id : new String[]{"tamil_speech", "barge_in", "bluetooth", "headset_button", "market_alerts"}) {
            assertEquals(id, Capabilities.Status.HUMAN_PENDING, Capabilities.byId(id).status);
        }
        for (Capabilities.Cap c : Capabilities.ALL) {
            assertTrue(c.id, c.ta.matches("(?s).*[\\u0B80-\\u0BFF].*"));
            assertFalse(c.id, (c.en + c.ta).toLowerCase().matches("(?s).*\\bsir\\b.*"));
        }
        String tour = Capabilities.tourLine(false);
        assertTrue(tour, tour.contains("spoken Tamil") && tour.contains("Bluetooth") && tour.contains("printed Tamil"));
        assertTrue(Capabilities.tourLine(true).matches("(?s).*[\\u0B80-\\u0BFF].*"));
        assertNull(Capabilities.asked("can you call ravi"));
        assertNull(Capabilities.asked("can you read my messages"));
    }

    @Test
    public void tourSaysWhatIsStillHumanTestPending() {
        String en = com.example.voiceassistant.features.persona.PersonaText.tourEnd(false);
        assertTrue(en, en.contains("Still waiting for your own test") && en.contains("spoken Tamil") && en.contains("printed Tamil"));
        assertTrue(com.example.voiceassistant.features.persona.PersonaText.tourEnd(true).contains("பேசும் தமிழ்"));
    }
}
