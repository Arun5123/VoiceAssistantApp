package com.example.voiceassistant.features.meds;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.meds.MedsFakesTest.Clock;
import com.example.voiceassistant.features.meds.MedsFakesTest.MemoryRepo;
import com.example.voiceassistant.features.meds.MedsFakesTest.TestConversation;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class MedsBookTest {
    /** BP tablet 8 AM and vitamin D 9 PM, both added a week before Wednesday 28 Oct. */
    private static MedsBook book() {
        MedsBook b = new MedsBook();
        long added = Clock.at(2026, 10, 20, 7, 0);
        b.add("bp tablet", 8, 0, added);
        b.add("vitamin d", 21, 0, added);
        return b;
    }

    @Test
    public void todayAtTen() {
        MedsBook b = book();
        MedsBook.Today t = b.today(null, Clock.wed(10, 0));
        assertEquals(1, t.pending.size());
        assertEquals("bp tablet", t.pending.get(0).name);
        assertEquals(1, t.upcoming.size());
        assertTrue(t.taken.isEmpty());
    }

    @Test
    public void markTakenNowOnlyMarksDueOrSoon() {
        MedsBook b = book();
        List<Dose> marked = b.markTakenNow(null, Clock.wed(10, 0));
        assertEquals(1, marked.size());
        assertEquals("bp tablet", marked.get(0).name);
        assertEquals(MedsBook.Mark.TAKEN, b.mark(marked.get(0), 20261028));
        assertTrue(b.markTakenNow("bp", Clock.wed(10, 5)).isEmpty());          // already marked
        assertTrue(b.markTakenNow("vitamin d", Clock.wed(12, 0)).isEmpty());   // due at 9 PM
        assertEquals(1, b.markTakenNow("vitamin d", Clock.wed(19, 30)).size()); // a little early is fine
    }

    @Test
    public void addedTodayAfterItsTimeIsNotExpectedToday() {
        MedsBook b = new MedsBook();
        b.add("bp tablet", 8, 0, Clock.wed(10, 0));
        MedsBook.Today t = b.today(null, Clock.wed(10, 30));
        assertTrue(t.pending.isEmpty());
        assertEquals(0, b.adherence(null, Clock.wed(23, 0), 7).expected);
    }

    @Test
    public void adherenceCountsPassedDosesOnly() {
        MedsBook b = book();
        Dose bp = b.find("bp").get(0);
        Dose vd = b.find("vitamin d").get(0);
        // Thu 22 .. Wed 28: BP taken every day but Mon 26; vitamin D taken every day but Tue 27
        for (int day : new int[]{20261022, 20261023, 20261024, 20261025, 20261027, 20261028}) b.mark(bp, day, MedsBook.Mark.TAKEN);
        for (int day : new int[]{20261022, 20261023, 20261024, 20261025, 20261026}) b.mark(vd, day, MedsBook.Mark.TAKEN);
        MedsBook.Adherence a = b.adherence(null, Clock.wed(10, 0), 7);
        // 7 BP doses + 6 vitamin D doses (today's 9 PM isn't due yet)
        assertEquals(13, a.expected);
        assertEquals(11, a.taken);
        assertEquals(85, a.percent());
        assertEquals(Arrays.asList(20261026), a.missed.get("bp tablet"));
        assertEquals(Arrays.asList(20261027), a.missed.get("vitamin d"));
        assertEquals(Arrays.asList(20261026, 20261027), a.missedDays);

        MedsBook.Adherence onlyBp = b.adherence("bp tablet", Clock.wed(10, 0), 7);
        assertEquals(7, onlyBp.expected);
        assertEquals(6, onlyBp.taken);
    }

    @Test
    public void graceBeforeCountingAsMissed() {
        MedsBook b = book();
        // at 9 AM today's 8 AM dose is still within the grace period
        MedsBook.Adherence a = b.adherence("bp", Clock.wed(9, 0), 1);
        assertEquals(0, a.expected);
        a = b.adherence("bp", Clock.wed(10, 30), 1);
        assertEquals(1, a.expected);
        assertEquals(0, a.taken);
    }

    @Test
    public void skippedCountsAsNotTaken() {
        MedsBook b = book();
        Dose bp = b.find("bp").get(0);
        b.mark(bp, 20261028, MedsBook.Mark.SKIPPED);
        MedsBook.Today t = b.today("bp", Clock.wed(10, 0));
        assertEquals(1, t.skipped.size());
        assertTrue(t.pending.isEmpty());
        assertEquals(0, b.adherence("bp", Clock.wed(10, 0), 1).taken);
    }

    @Test
    public void removeAndPrune() {
        MedsBook b = book();
        Dose bp = b.find("bp").get(0);
        b.mark(bp, 20261028, MedsBook.Mark.TAKEN);
        b.mark(bp, 20260801, MedsBook.Mark.TAKEN);
        b.prune(Clock.wed(10, 0));
        assertNull(b.mark(bp, 20260801));
        assertEquals(MedsBook.Mark.TAKEN, b.mark(bp, 20261028));
        assertEquals(1, b.remove("bp tablet").size());
        b.prune(Clock.wed(10, 0));
        assertTrue(b.marks.isEmpty());
        assertEquals(Arrays.asList("vitamin d"), b.names());
    }

    @Test
    public void idsAreUniqueAndDosesSortedByTime() {
        MedsBook b = new MedsBook();
        Dose late = b.add("vitamin d", 21, 0, 0);
        Dose early = b.add("bp tablet", 8, 0, 0);
        assertTrue(late.id != early.id);
        assertEquals(early, b.doses.get(0));
        assertEquals(late, b.byId(late.id));
    }
}
