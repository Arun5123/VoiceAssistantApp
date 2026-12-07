package com.example.voiceassistant.features.focusfilter;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The non-Android parts of the stores: the log's de-duplication and pruning, the contacts book, comms state. */
public class FocusStoreLogicTest {
    @Test
    public void logSkipsRepostedNotifications() {
        List<Entry> all = new ArrayList<>();
        all.add(new Entry("com.whatsapp", "Amma", "hi", false, 1_000, Importance.Kind.PERSON, Importance.Level.IMPORTANT));
        assertTrue(MessageLog.repeat(all, new Entry("com.whatsapp", "Amma", "hi", false, 30_000, Importance.Kind.PERSON, Importance.Level.IMPORTANT)));
        assertFalse(MessageLog.repeat(all, new Entry("com.whatsapp", "Amma", "hi", false, 500_000, Importance.Kind.PERSON, Importance.Level.IMPORTANT)));
        assertFalse(MessageLog.repeat(all, new Entry("com.whatsapp", "Amma", "where?", false, 30_000, Importance.Kind.PERSON, Importance.Level.IMPORTANT)));
        assertFalse(MessageLog.repeat(all, new Entry(Entry.CALL, "Amma", "", false, 1_000, Importance.Kind.MISSED_CALL, Importance.Level.IMPORTANT)));
    }

    @Test
    public void logKeepsADayAndAHalf() {
        long now = 100 * 3_600_000L;
        List<Entry> all = new ArrayList<>();
        all.add(new Entry("a", "x", "old", false, now - 40 * 3_600_000L, null, null));
        all.add(new Entry("a", "x", "new", false, now - 3_600_000L, null, null));
        MessageLog.prune(all, now);
        assertEquals(1, all.size());
        assertEquals("new", all.get(0).text);
        for (int i = 0; i < MessageLog.MAX + 10; i++) all.add(new Entry("a", "x", "m" + i, false, now, null, null));
        MessageLog.prune(all, now);
        assertEquals(MessageLog.MAX, all.size());
    }

    @Test
    public void contactBookMatchesNamesAndNumbers() {
        ContactBook b = ContactBook.of(Arrays.asList("Amma ❤️", "Ravi Kumar"), Arrays.asList("+91 98765-43210"));
        assertTrue(b.isContact("Amma"));
        assertTrue(b.isContact("ravi kumar"));
        assertTrue(b.isContact("09876543210"));
        assertFalse(b.isContact("Ravi"));
        assertFalse(b.isContact("9123456789"));
        assertFalse(b.isContact(""));
    }

    @Test
    public void readsCommsModeState() {
        assertArrayEquals(new String[]{"driving", "100", "200"},
                AwayClock.commsState("mode\tdriving\nreason\t\nstarted\t100\nuntil\t200\nspoken\tfalse\n"));
        assertNull(AwayClock.commsState("mode\t\nstarted\t0\n"));
        assertNull(AwayClock.commsState(""));
    }

    @Test
    public void entryHelpers() {
        Entry e = new Entry("com.whatsapp", "Family: Amma", "one two three four five six seven eight nine ten.", true, 1, null, null);
        assertEquals("Amma", e.person());
        assertEquals("one two three...", e.shortText(3));
        assertEquals(Importance.Level.HOLD, e.level);
    }
}
