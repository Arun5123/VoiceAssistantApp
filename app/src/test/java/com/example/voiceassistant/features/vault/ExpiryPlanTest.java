package com.example.voiceassistant.features.vault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ExpiryPlanTest {
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final VaultSpeech.Lang EN = (ta, en) -> en;

    private static long at(int y, int m, int d, int h, int min) {
        return LocalDateTime.of(y, m, d, h, min).atZone(IST).toInstant().toEpochMilli();
    }

    private static VaultDoc insurance(LocalDate expiry) {
        VaultDoc d = new VaultDoc(DocType.INSURANCE);
        d.label = "car insurance";
        d.number = "3001/123456789/00/000";
        d.expiry = expiry;
        return d;
    }

    @Test
    public void nextIsThirtyDaysBeforeAt1020() {
        VaultDoc d = insurance(LocalDate.of(2027, 3, 14));
        long next = ExpiryPlan.next(Collections.singletonList(d), at(2026, 11, 10, 9, 0), new HashSet<>(), IST);
        assertEquals(at(2027, 2, 12, 10, 20), next);
    }

    @Test
    public void sequenceOfReminders() {
        VaultDoc d = insurance(LocalDate.of(2026, 12, 20));
        List<VaultDoc> docs = Collections.singletonList(d);
        Set<String> fired = new HashSet<>();
        long t30 = at(2026, 11, 20, 10, 20);
        assertEquals(t30, ExpiryPlan.next(docs, at(2026, 11, 10, 8, 0), fired, IST));
        List<ExpiryPlan.Due> due = ExpiryPlan.due(docs, t30 + 60_000, fired, IST);
        assertEquals(1, due.size());
        assertEquals(30, due.get(0).mark);
        assertEquals(30, due.get(0).daysLeft);
        fired.add(due.get(0).key());
        assertTrue(ExpiryPlan.due(docs, t30 + 120_000, fired, IST).isEmpty()); // given once only
        long t7 = at(2026, 12, 13, 10, 20);
        assertEquals(t7, ExpiryPlan.next(docs, t30 + 120_000, fired, IST));
        fired.add(ExpiryPlan.key(d, 7));
        assertEquals(at(2026, 12, 19, 10, 20), ExpiryPlan.next(docs, t7 + 1000, fired, IST));
        fired.add(ExpiryPlan.key(d, 1));
        assertEquals(-1, ExpiryPlan.next(docs, at(2026, 12, 19, 11, 0), fired, IST));
    }

    @Test
    public void missedReminderStillComesWithinGrace() {
        VaultDoc d = insurance(LocalDate.of(2026, 12, 20));
        // Phone was off at 10:20; the alarm runs the next morning.
        List<ExpiryPlan.Due> due = ExpiryPlan.due(Collections.singletonList(d), at(2026, 11, 21, 8, 0), new HashSet<>(), IST);
        assertEquals(1, due.size());
        // Two days late: skipped.
        assertTrue(ExpiryPlan.due(Collections.singletonList(d), at(2026, 11, 23, 8, 0), new HashSet<>(), IST).isEmpty());
    }

    @Test
    public void savedWithFiveDaysLeftOnlyGetsTheOneDayReminder() {
        VaultDoc d = insurance(LocalDate.of(2026, 11, 15));
        long now = at(2026, 11, 10, 12, 0);
        assertTrue(ExpiryPlan.due(Collections.singletonList(d), now, new HashSet<>(), IST).isEmpty());
        assertEquals(at(2026, 11, 14, 10, 20), ExpiryPlan.next(Collections.singletonList(d), now, new HashSet<>(), IST));
    }

    @Test
    public void changingTheExpiryResetsTheReminders() {
        VaultDoc d = insurance(LocalDate.of(2026, 12, 20));
        Set<String> fired = new HashSet<>(Arrays.asList(ExpiryPlan.key(d, 30), ExpiryPlan.key(d, 7), ExpiryPlan.key(d, 1)));
        d.expiry = LocalDate.of(2027, 12, 20); // renewed
        assertEquals(at(2027, 11, 20, 10, 20), ExpiryPlan.next(Collections.singletonList(d), at(2026, 12, 21, 9, 0), fired, IST));
    }

    @Test
    public void documentsWithoutExpiryAreIgnored() {
        VaultDoc pan = new VaultDoc(DocType.PAN);
        pan.number = "ABCPK1234F";
        assertEquals(-1, ExpiryPlan.next(Collections.singletonList(pan), at(2026, 11, 10, 9, 0), new HashSet<>(), IST));
    }

    @Test
    public void reminderTextHasNoNumbers() {
        VaultDoc d = insurance(LocalDate.of(2026, 12, 20));
        long t7 = at(2026, 12, 13, 10, 20);
        ExpiryPlan.Due due = ExpiryPlan.due(Collections.singletonList(d), t7, new HashSet<>(), IST).get(0);
        String text = ExpiryPlan.text(EN, due);
        assertEquals("Your car insurance expires in 7 days, on 20 December 2026. Don't forget to renew it.", text);
        assertFalse(text.contains("3001"));
    }
}
