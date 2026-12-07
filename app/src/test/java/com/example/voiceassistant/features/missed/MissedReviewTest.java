package com.example.voiceassistant.features.missed;

import static com.example.voiceassistant.features.missed.MissedFlowTest.Fixtures.ZONE;
import static com.example.voiceassistant.features.missed.MissedFlowTest.Fixtures.at;
import static com.example.voiceassistant.features.missed.MissedFlowTest.Fixtures.daysAgo;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.missed.MissedFlowTest.FakeActions;
import com.example.voiceassistant.features.missed.MissedFlowTest.FakeChat;
import com.example.voiceassistant.features.missed.MissedFlowTest.Fixtures;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Reviewer's checks: nothing is called without a plain yes, and the edge cases found in review. */
public class MissedReviewTest {
    private final FakeChat c = new FakeChat();
    private final FakeActions phone = new FakeActions();

    /** Ravi missed, WhatsApp unread: "Shall I call Ravi back?" then the WhatsApp offer. */
    private static Report raviAndWhatsApp() {
        Report r = Fixtures.report();
        r.calls.add(new Report.Call("Ravi", "9876543210", Report.Call.MISSED, at(16, 15)));
        r.notes.add(new Report.Note("com.whatsapp", "WhatsApp", "Amma"));
        return r;
    }

    // ------------------------------------------------------------------ never call without a yes

    @Test
    public void requestsWithYesWordsInsideNeverCall() {
        // SpeechProcessor's isYes counts "please", "right", "fine", "great" as yes.
        String[] others = {"what's the weather right now", "open youtube please", "play some music please",
                "great what time is it", "set an alarm for 6 please", "is the traffic fine", "turn on the torch please"};
        for (String other : others) {
            FakeChat chat = new FakeChat();
            MissedFlow.start(chat, raviAndWhatsApp(), phone);
            assertFalse(other, chat.user(other)); // runs as a new command
        }
        assertTrue(phone.calls.isEmpty());
        assertTrue(phone.commands.isEmpty());
    }

    @Test
    public void plainYesesStillCall() {
        String[] yeses = {"yes", "yeah sure", "okay go ahead", "yes please", "sure go ahead and call him", "of course",
                "alright", "why not", "yes call ravi back", "ok jarvis", "ஆமா", "சரி பண்ணு"};
        for (String yes : yeses) {
            FakeChat chat = new FakeChat();
            FakeActions p = new FakeActions();
            MissedFlow.start(chat, raviAndWhatsApp(), p);
            assertTrue(yes, chat.user(yes));
            assertEquals(yes, List.of("9876543210"), p.calls);
        }
    }

    @Test
    public void longTamilThatWasntTranslatedIsNotAYes() {
        MissedFlow.start(c, raviAndWhatsApp(), phone);
        assertFalse(c.user("சரி இன்னைக்கு வானிலை எப்படி இருக்கும் சொல்லு"));
        assertTrue(phone.calls.isEmpty());
    }

    @Test
    public void callingSomeoneElseDuringTheWhatsAppOfferFallsThrough() {
        MissedFlow.start(c, raviAndWhatsApp(), phone);
        c.user("no");
        assertEquals("Okay. Shall I read the WhatsApp messages?", c.last());
        assertFalse(c.user("call amma please"));
        assertTrue(phone.calls.isEmpty() && phone.commands.isEmpty());
    }

    // ------------------------------------------------------------------ no, and picking the other offer

    @Test
    public void noReadThemPicksReadingAtOnce() {
        MissedFlow.start(c, raviAndWhatsApp(), phone);
        assertTrue(c.user("no just read them"));
        assertEquals(List.of("read my whatsapp notifications"), phone.commands);
        assertTrue(phone.calls.isEmpty());
    }

    @Test
    public void noDontReadIsNotPickingReading() {
        MissedFlow.start(c, raviAndWhatsApp(), phone);
        assertTrue(c.user("no don't read them"));
        assertTrue(phone.commands.isEmpty() && phone.calls.isEmpty());
        assertEquals("Okay. Shall I read the WhatsApp messages?", c.last()); // asks, never acts
    }

    @Test
    public void noCallHimDuringReadOfferCallsOnlyByName() {
        MissedFlow.start(c, raviAndWhatsApp(), phone);
        c.user("no");
        assertTrue(c.user("no call ravi instead"));
        assertEquals(List.of("9876543210"), phone.calls);
    }

    @Test
    public void conversationAlwaysEnds() {
        MissedFlow.start(c, raviAndWhatsApp(), phone);
        for (int i = 0; i < 2; i++) c.user("no");
        assertFalse(c.waiting());
        assertEquals("Okay, I'll leave it for now.", c.last());
    }

    // ------------------------------------------------------------------ summary text

    @Test
    public void manyCallersCountTheRest() {
        Report r = Fixtures.report();
        r.calls.add(new Report.Call("Ravi", "9876543210", Report.Call.MISSED, at(16, 0)));
        r.calls.add(new Report.Call("Amma", "9444012345", Report.Call.MISSED, at(15, 0)));
        r.calls.add(new Report.Call("Priya", "9555012345", Report.Call.MISSED, at(14, 0)));
        r.calls.add(new Report.Call("Kumar", "9666012345", Report.Call.MISSED, at(13, 0)));
        r.calls.add(new Report.Call("Kumar", "9666012345", Report.Call.MISSED, at(12, 0)));
        r.calls.add(new Report.Call("Bala", "9777012345", Report.Call.MISSED, at(11, 0)));
        MissedFlow.start(c, r, phone);
        assertTrue(c.last(), c.last().startsWith(
                "You missed 6 calls: 1 from Ravi, 1 from Amma, 1 from Priya and 3 from others."));
    }

    @Test
    public void busyDayStaysShort() {
        Report r = Fixtures.report();
        r.calls.add(new Report.Call("Ravi", "9876543210", Report.Call.MISSED, at(16, 15)));
        r.notes.add(new Report.Note("com.whatsapp", "WhatsApp", "Amma"));
        r.notes.add(new Report.Note("in.swiggy.android", "Swiggy", "On the way"));
        r.reminders.add(new Report.Reminder("call the bank", at(18, 30)));
        r.reminders.add(new Report.Reminder("pay the rent", at(20, 0)));
        r.sms.add(new Report.Sms("VM-TNEBLT", "Your electricity bill of Rs 900 is due on 01-11-2026.", daysAgo(3)));
        MissedFlow.start(c, r, phone);
        String s = c.last();
        assertTrue(s, s.contains("You have 2 reminders left today; the next is call the bank at 6:30 PM."));
        assertTrue(s, s.split("[.?] ").length <= 5); // four sentences and the question
    }

    @Test
    public void caughtUpNamesTheSmsButtonToo() {
        Report r = Fixtures.report();
        r.canSeeSms = false;
        MissedFlow.start(c, r, phone);
        assertTrue(c.last(), c.last().endsWith("tap Allow feature permissions so I can see bills from SMS."));
        Report both = Fixtures.report();
        both.canSeeSms = false;
        both.canSeeCalls = false;
        FakeChat c2 = new FakeChat();
        MissedFlow.start(c2, both, phone);
        assertTrue(c2.last(), c2.last().endsWith("tap Allow feature permissions so I can see missed calls and bills."));
    }

    @Test
    public void remindersFromYesterdayOrTomorrowAreLeftOut() {
        Report r = Fixtures.report();
        r.reminders.add(new Report.Reminder("yesterday", at(0, 0) - 60_000L));
        r.reminders.add(new Report.Reminder("tomorrow", at(0, 0) + 86_400_000L));
        r.reminders.add(new Report.Reminder("", at(20, 0)));
        assertTrue(Summary.remindersToday(r).isEmpty());
    }

    // ------------------------------------------------------------------ bills

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 31);

    @Test
    public void shortBillerIsNotPaidByAnUnrelatedDebit() {
        List<Report.Sms> inbox = new ArrayList<>(); // newest first
        inbox.add(new Report.Sms("AX-HDFCBK", "Rs 250 debited from a/c XX12, paid to Swiggy via UPI.", daysAgo(1)));
        inbox.add(new Report.Sms("JD-VIINDA", "Amount received via UPI. Thank you.", daysAgo(1)));
        inbox.add(new Report.Sms("VM-TNEBLT", "Your EB bill of Rs 640 is due on 01-11-2026.", daysAgo(3)));
        inbox.add(new Report.Sms("VK-VICARE", "Your Vi postpaid bill Rs 499 is due on 02-11-2026.", daysAgo(4)));
        List<BillDigest.Due> due = BillDigest.dueSoon(inbox, TODAY, 3, ZONE);
        assertEquals(2, due.size());
        assertEquals("Eb", due.get(0).biller);
        assertEquals("Vi", due.get(1).biller);
    }

    @Test
    public void paymentFromTheSameSenderSettlesTheBill() {
        List<Report.Sms> inbox = new ArrayList<>();
        inbox.add(new Report.Sms("AD-TNEBLT-S", "Payment of Rs 640 received. Thank you.", daysAgo(1)));
        inbox.add(new Report.Sms("VM-TNEBLT", "Your EB bill of Rs 640 is due on 01-11-2026.", daysAgo(3)));
        assertTrue(BillDigest.dueSoon(inbox, TODAY, 3, ZONE).isEmpty());
    }

    @Test
    public void aBankCreditFromTheSameSenderDoesNotSettleTheCardBill() {
        List<Report.Sms> inbox = new ArrayList<>();
        inbox.add(new Report.Sms("AX-HDFCBK", "Rs 5,000 received in your a/c XX12 from Ravi.", daysAgo(1)));
        inbox.add(new Report.Sms("AX-HDFCBK", "Your credit card bill of Rs 8,450 is due on 02-11-2026.", daysAgo(3)));
        assertEquals(1, BillDigest.dueSoon(inbox, TODAY, 3, ZONE).size());
    }

    @Test
    public void senderKeys() {
        assertEquals("tneblt", BillDigest.senderKey("VM-TNEBLT"));
        assertEquals("tneblt", BillDigest.senderKey("AD-TNEBLT-S"));
        assertEquals("", BillDigest.senderKey("+91 98765 43210"));
        assertEquals("", BillDigest.senderKey(null));
    }

    @Test
    public void billDueTodayAndOnAWeekday() {
        assertEquals("today", Summary.whenEn(TODAY, TODAY));
        assertEquals("tomorrow", Summary.whenEn(TODAY, TODAY.plusDays(1)));
        assertEquals("on Monday", Summary.whenEn(TODAY, TODAY.plusDays(2)));
    }

    // ------------------------------------------------------------------ phrases as the router hands them over

    @Test
    public void phrasesAfterTheRoutersCleanUp() {
        MissedFeature f = new MissedFeature(new FakeActions());
        // QueryRewriter.clean drops "hey jarvis", "could you", "please", "tell me".
        String[] yes = {"what all did i miss today", "is there anything i missed", "have i missed anything",
                "what i missed", "what have i missed so far", "did i miss anything while i was away",
                "anything i missed today", "did i miss anything today"};
        for (String s : yes) assertTrue(s, f.matches(s));
        String[] no = {"did i miss my medicine", "did i miss any doses today", "who messaged me while i was driving",
                "what happened on this day", "anything i should know about python", "read my whatsapp notifications",
                "catch the bus", "what did i miss this week"};
        for (String s : no) assertFalse(s, f.matches(s));
    }
}
