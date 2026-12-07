package com.example.voiceassistant.features.billdue;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** "Any bills due this week", "due tomorrow" and "when is my X bill due", end to end with a scripted user. */
public class BillAnswersTest {
    private static final LocalDate TODAY = BillAlertTest.TODAY; // Wednesday, 4 November 2026

    private static DueBill bill(String kind, double amount, LocalDate due, boolean paid) {
        return new DueBill(kind, kind, amount, due, 0, "VM-X", paid);
    }

    private static final List<DueBill> BILLS = Arrays.asList(
            bill("electricity", 1240, TODAY.plusDays(1), false),
            bill("credit card", 12400, TODAY.plusDays(5), false),
            bill("mobile", 499, TODAY.plusDays(3), true),
            bill("gas", 900, TODAY.minusDays(1), false),
            bill("water", 300, TODAY.plusDays(20), false));

    @Test
    public void weekListsDueOverdueAndPaidThenOffersReminders() {
        BillAlertTest.Talk c = new BillAlertTest.Talk();
        BillAlertTest.Recorder a = new BillAlertTest.Recorder();
        BillAnswers.answer(c, BillAnswers.Ask.WEEK, "", BILLS, TODAY, a);
        assertEquals("You have 2 bills coming up: your electricity bill of 1,240 rupees is due tomorrow, and your credit card bill"
                + " of 12,400 rupees is due on Monday, 9 November. Also, your gas bill of 900 rupees was due yesterday,"
                + " and I don't see a payment yet. Your mobile bill looks paid already."
                + " Shall I remind you on the morning each one is due?", c.last());
        assertTrue(c.user("yes"));
        assertEquals(Arrays.asList("electricity|2026-11-05@2026-11-05T09:00", "credit card|2026-11-09@2026-11-09T09:00"), a.reminders);
        assertEquals("Okay, I'll remind you at 9 in the morning on the day it's due.", c.last());
    }

    @Test
    public void weekWithNothingDueNamesTheNextOne() {
        BillAlertTest.Talk c = new BillAlertTest.Talk();
        BillAnswers.answer(c, BillAnswers.Ask.WEEK, "", Collections.singletonList(bill("water", 300, TODAY.plusDays(20), false)),
                TODAY, new BillAlertTest.Recorder());
        assertEquals("No bills are due this week in your messages. The next one is your water bill of 300 rupees, on 24 November.", c.last());
        assertFalse(c.waiting());
    }

    @Test
    public void soonOffersTomorrowMorning() {
        BillAlertTest.Talk c = new BillAlertTest.Talk();
        BillAlertTest.Recorder a = new BillAlertTest.Recorder();
        BillAnswers.answer(c, BillAnswers.Ask.SOON, "", BILLS, TODAY, a);
        assertTrue(c.last(), c.last().startsWith("Yes, your electricity bill of 1,240 rupees is due tomorrow."));
        assertTrue(c.last(), c.last().endsWith("Shall I remind you tomorrow morning?"));
        assertTrue(c.user("no"));
        assertTrue(a.reminders.isEmpty());
        assertEquals("Okay, no reminder then.", c.last());
    }

    @Test
    public void oneBillWithReminderOffer() {
        BillAlertTest.Talk c = new BillAlertTest.Talk();
        BillAlertTest.Recorder a = new BillAlertTest.Recorder();
        BillAnswers.answer(c, BillAnswers.Ask.ONE, "credit card", BILLS, TODAY, a);
        assertEquals("Your credit card bill of 12,400 rupees is due on Monday, 9 November. Shall I remind you on the morning it's due?", c.last());
        assertTrue(c.user("I already paid it"));
        assertEquals(Collections.singletonList("credit card|2026-11-09"), a.paid);
    }

    @Test
    public void oneBillPaidOverdueMissing() {
        BillAlertTest.Talk c = new BillAlertTest.Talk();
        BillAlertTest.Recorder a = new BillAlertTest.Recorder();
        BillAnswers.answer(c, BillAnswers.Ask.ONE, "mobile", BILLS, TODAY, a);
        assertEquals("Your mobile bill of 499 rupees is due on Saturday, 7 November. It looks paid: I see a payment message after it.", c.last());
        BillAnswers.answer(c, BillAnswers.Ask.ONE, "gas", BILLS, TODAY, a);
        assertEquals("Your gas bill of 900 rupees was due yesterday, and I don't see a payment for it yet.", c.last());
        BillAnswers.answer(c, BillAnswers.Ask.ONE, "insurance", BILLS, TODAY, a);
        assertEquals("I don't see any insurance bill in your messages from the last month.", c.last());
        assertFalse(c.waiting());
    }

    @Test
    public void oneBillWithoutADate() {
        BillAlertTest.Talk c = new BillAlertTest.Talk();
        BillAnswers.answer(c, BillAnswers.Ask.ONE, "gas", Collections.singletonList(bill("gas", 900, null, false)),
                TODAY, new BillAlertTest.Recorder());
        assertEquals("Your gas bill of 900 rupees is due, but the message doesn't say by when.", c.last());
    }
}
