package com.example.voiceassistant.features.focusfilter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class FocusReportTest {
    static Entry e(String app, String sender, String text, Importance.Kind k, Importance.Level l, long at) {
        return new Entry(app, sender, text, k == Importance.Kind.GROUP, at, k, l);
    }

    static List<Entry> busyHour() {
        List<Entry> l = new ArrayList<>();
        l.add(e("com.whatsapp", "Amma", "Did you eat?", Importance.Kind.PERSON, Importance.Level.IMPORTANT, 1));
        l.add(e("com.whatsapp", "Amma", "Call me when free", Importance.Kind.PERSON, Importance.Level.IMPORTANT, 2));
        l.add(e("com.google.android.apps.messaging", "VM-HDFCBK",
                "Rs.2,400.00 debited from A/c XX1234 on 10-11-26 at AMAZON. Not you? Call 18002586161",
                Importance.Kind.BANK, Importance.Level.IMPORTANT, 3));
        l.add(e(Entry.CALL, "Ravi", "", Importance.Kind.MISSED_CALL, Importance.Level.IMPORTANT, 4));
        for (int i = 0; i < 9; i++) l.add(e("com.whatsapp", "Family: Uncle", "fwd " + i, Importance.Kind.GROUP, Importance.Level.HOLD, 5 + i));
        for (int i = 0; i < 3; i++) l.add(e("com.google.android.apps.messaging", "AD-MYNTRA", "sale " + i, Importance.Kind.PROMO, Importance.Level.HOLD, 20 + i));
        return l;
    }

    @Test
    public void endSummaryListsImportantThingsAndCountsTheRest() {
        String s = FocusReport.end(false, busyHour());
        assertTrue(s, s.startsWith("Focus is over. You missed 3 important things: Amma messaged twice, a missed call from Ravi and a debit of 2,400 rupees"));
        assertTrue(s, s.endsWith("12 others were promotions and group chats."));
    }

    @Test
    public void urgentComesFirst() {
        List<Entry> l = busyHour();
        l.add(e(Entry.CALL, "Priya", "", Importance.Kind.REPEAT_CALL, Importance.Level.URGENT, 30));
        String s = FocusReport.end(false, l);
        assertTrue(s, s.contains("important things: Priya called again and again, Amma"));
    }

    @Test
    public void quietHour() {
        assertEquals("Focus is over. Nothing important came in.", FocusReport.end(false, new ArrayList<>()));
        List<Entry> l = new ArrayList<>();
        l.add(e("x", "AD-AMAZON", "deal", Importance.Kind.PROMO, Importance.Level.HOLD, 1));
        assertEquals("Focus is over. Nothing important came in. One other was a promotion.", FocusReport.end(false, l));
    }

    @Test
    public void soFarAndOtp() {
        List<Entry> l = new ArrayList<>();
        l.add(e("com.google.android.apps.messaging", "VM-AMAZON", "", Importance.Kind.OTP, Importance.Level.IMPORTANT, 1));
        assertEquals("One important thing so far: an OTP from VM-AMAZON.", FocusReport.soFar(false, l));
    }

    @Test
    public void moreThanThreeAreCounted() {
        List<Entry> l = new ArrayList<>();
        for (String n : new String[]{"A", "B", "C", "D", "E"}) l.add(e("com.whatsapp", n, "hi", Importance.Kind.PERSON, Importance.Level.IMPORTANT, 1));
        String s = FocusReport.end(false, l);
        assertTrue(s, s.contains("5 important things: A messaged, B messaged, C messaged and 2 more."));
    }

    @Test
    public void tamil() {
        String s = FocusReport.end(true, busyHour());
        assertTrue(s, s.startsWith("ஃபோகஸ் முடிந்தது."));
    }
}
