package com.example.voiceassistant.features.missed;

import static com.example.voiceassistant.features.missed.MissedFlowTest.Fixtures.at;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.focusfilter.AwayWindow;
import com.example.voiceassistant.features.focusfilter.Entry;
import com.example.voiceassistant.features.focusfilter.Importance;

import org.junit.Test;

/** "What happened while I was driving": the ranked catch-up for one away stretch. */
public class CatchUpTest {
    private final MissedFlowTest.FakeChat c = new MissedFlowTest.FakeChat();
    private final MissedFlowTest.FakeActions phone = new MissedFlowTest.FakeActions();

    private static Entry e(String app, String sender, String text, Importance.Kind k, Importance.Level l, long at) {
        return new Entry(app, sender, text, k == Importance.Kind.GROUP, at, k, l);
    }

    private static Report drive() {
        Report r = MissedFlowTest.Fixtures.report();
        r.since = at(16, 10);
        r.sinceKind = AwayWindow.DRIVING;
        r.calls.add(new Report.Call("Ravi", "9876543210", Report.Call.MISSED, at(17, 0)));
        r.calls.add(new Report.Call("", "8000000000", Report.Call.MISSED, at(16, 30)));
        r.calls.add(new Report.Call("Amma", "9123456789", Report.Call.MISSED, at(12, 0))); // before the drive
        r.events.add(e("com.whatsapp", "Amma", "Did you eat?", Importance.Kind.PERSON, Importance.Level.IMPORTANT, at(16, 20)));
        r.events.add(e("com.whatsapp", "Amma", "Call me when you're free", Importance.Kind.PERSON, Importance.Level.IMPORTANT, at(16, 40)));
        r.events.add(e("com.whatsapp", "Amma", "Call me when you're free", Importance.Kind.PERSON, Importance.Level.IMPORTANT, at(16, 40)));
        r.events.add(e("com.whatsapp", "Priya", "Reached?", Importance.Kind.PERSON, Importance.Level.IMPORTANT, at(16, 50)));
        r.events.add(e("com.google.android.gm", "Karthik S", "Invoice question for Monday", Importance.Kind.EMAIL, Importance.Level.IMPORTANT, at(16, 45)));
        r.events.add(e("com.google.android.apps.messaging", "VM-HDFCBK",
                "Rs.2,400.00 debited from A/c XX1234 on 10-11-26 at AMAZON. Not you? Call 18002586161",
                Importance.Kind.BANK, Importance.Level.IMPORTANT, at(16, 55)));
        r.events.add(e("com.google.android.apps.messaging", "VM-AMAZON", "", Importance.Kind.OTP, Importance.Level.IMPORTANT, at(16, 56)));
        r.events.add(e("com.google.android.calendar", "Team sync", "Moved to 5:30 PM", Importance.Kind.CALENDAR, Importance.Level.IMPORTANT, at(16, 15)));
        for (int i = 0; i < 4; i++) r.events.add(e("com.whatsapp", "Family: Uncle", "fwd " + i, Importance.Kind.GROUP, Importance.Level.HOLD, at(16, 20 + i)));
        r.events.add(e("com.google.android.apps.messaging", "AD-MYNTRA", "50% off", Importance.Kind.PROMO, Importance.Level.HOLD, at(16, 25)));
        return r;
    }

    @Test
    public void oneAnswerInTheRightOrder() {
        MissedFlow.start(c, drive(), phone);
        String s = c.last();
        assertTrue(s, s.startsWith("While you were driving, since 4:10 PM: Missed calls from Ravi and an unknown number."));
        int calls = s.indexOf("Missed calls"), people = s.indexOf("Messages from"), email = s.indexOf("An email from"),
                money = s.indexOf("Money and codes"), cal = s.indexOf("Calendar:");
        assertTrue(s, calls < people && people < email && email < money && money < cal);
        assertTrue(s, s.contains("Messages from Priya: \"Reached?\"; Amma sent 2 messages, the last: \"Call me when you're free\"."));
        assertTrue(s, s.contains("An email from Karthik S: \"Invoice question for Monday\"."));
        assertTrue(s, s.contains("Money and codes: a debit of 2,400 rupees"));
        assertTrue(s, s.contains("an OTP from AMAZON."));
        assertTrue(s, s.contains("Calendar: Team sync, Moved to 5:30 PM."));
        assertTrue(s, s.contains("5 others were promotions and group chats."));
        assertFalse(s, s.contains("Amma (")); // Amma's call was before the drive
        assertTrue(s, s.endsWith("Shall I call Ravi back?"));
    }

    @Test
    public void urgentFirst() {
        Report r = drive();
        r.calls.add(new Report.Call("Ravi", "9876543210", Report.Call.MISSED, at(17, 5)));
        r.events.add(e("com.whatsapp", "Appa", "Call me now, urgent", Importance.Kind.PERSON, Importance.Level.URGENT, at(17, 1)));
        String s = CatchUp.text(c, r, CallDigest.missedSince(r.calls, r.since));
        assertTrue(s, s.startsWith("While you were driving, since 4:10 PM: Urgent first: Ravi called twice and Appa wrote \"Call me now, urgent\"."));
        assertTrue(s, s.contains("Missed calls from Ravi and an unknown number."));
        assertFalse(s, s.contains("Messages from Appa"));
    }

    @Test
    public void quietStretch() {
        Report r = MissedFlowTest.Fixtures.report();
        r.since = at(14, 0);
        r.sinceKind = AwayWindow.SCREEN_OFF;
        r.events.add(e("x", "AD-MYNTRA", "sale", Importance.Kind.PROMO, Importance.Level.HOLD, at(14, 30)));
        MissedFlow.start(c, r, phone);
        assertEquals("Since you put the phone down at 2 PM, nothing important came in. One other was a promotion.", c.last());
        assertFalse(c.waiting());
    }

    @Test
    public void repeatCallersNeedTwoMissesInTenMinutes() {
        Report r = MissedFlowTest.Fixtures.report();
        r.calls.add(new Report.Call("Ravi", "9876543210", Report.Call.MISSED, at(16, 0)));
        r.calls.add(new Report.Call("Ravi", "+91 98765 43210", Report.Call.MISSED, at(16, 8)));
        r.calls.add(new Report.Call("Amma", "9123456789", Report.Call.MISSED, at(15, 0)));
        r.calls.add(new Report.Call("Amma", "9123456789", Report.Call.MISSED, at(15, 30)));
        assertEquals(1, CatchUp.repeatCallers(r.calls, at(14, 0)).size());
        assertTrue(CatchUp.repeatCallers(r.calls, at(14, 0)).contains("9876543210"));
    }

    @Test
    public void meetingLead() {
        Report r = MissedFlowTest.Fixtures.report();
        r.since = at(15, 0);
        r.sinceKind = AwayWindow.MEETING;
        assertEquals("while you were in the meeting, since 3 PM", CatchUp.lead(c, r));
    }
}
