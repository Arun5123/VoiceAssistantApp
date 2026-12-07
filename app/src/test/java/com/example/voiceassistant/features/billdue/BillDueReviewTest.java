package com.example.voiceassistant.features.billdue;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.sms.SmsInsights;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The bugs found in review: misread dates, wrong bill types, false receipts, paid answers, lost reminders, phrases. */
public class BillDueReviewTest {
    private static final LocalDate SENT = LocalDate.of(2026, 10, 31);
    private static final LocalDate TODAY = BillAlertTest.TODAY; // Wednesday, 4 November 2026

    private static SmsInsights.Message sms(String sender, String body, int month, int day) {
        return BillScanTest.sms(sender, body, month, day);
    }

    private static DueBill only(List<DueBill> bills) {
        assertEquals(bills.toString(), 1, bills.size());
        return bills.get(0);
    }

    // ------------------------------------------------------------------ dates

    @Test
    public void anHourAfterTheDateIsNotATwoDigitYear() {
        assertEquals(LocalDate.of(2026, 11, 5), DueDates.find("Pay by 5 Nov 10 AM to avoid a late fee", SENT));
        assertEquals(LocalDate.of(2026, 11, 12), DueDates.parse("12 Nov 10", SENT)); // what SmsParser captures from "12 Nov 10:30"
        DueBill b = only(BillScan.scan(Collections.singletonList(
                sms("VM-TNEBLT", "Your electricity bill of Rs 500 is due on 12 Nov 10:30 AM", 10, 31)), BillScanTest.ZONE));
        assertEquals(LocalDate.of(2026, 11, 12), b.due);
        // A real two-digit year still counts.
        assertEquals(LocalDate.of(2026, 11, 5), DueDates.parse("5 Nov 26", SENT));
        assertEquals(LocalDate.of(2027, 1, 5), DueDates.parse("05/01/27", LocalDate.of(2026, 12, 20)));
    }

    @Test
    public void anAmountBeforeAMonthIsNotADate() {
        assertNull(DueDates.find("Your bill of Rs 1240 is due. Late fee of Rs 25 may apply.", SENT));
        assertNull(DueDates.find("Bill due. A charge of Rs. 30 may be levied.", SENT));
        assertEquals(LocalDate.of(2026, 11, 7), DueDates.find("Rs 499 due by 7 Nov. Late fee Rs 25 may apply.", SENT));
    }

    // ------------------------------------------------------------------ bill types

    @Test
    public void howToPayIsNotTheBillType() {
        assertEquals("mobile", Billers.ofMessage("Your Airtel postpaid bill of Rs 499 is due on 09-Nov. Pay using credit card or UPI."));
        assertEquals("loan", Billers.ofMessage("Your loan EMI of Rs 5000 is due on 06-Nov. Pay via debit card."));
        assertEquals("mobile", Billers.ofMessage("Your Jio bill for SIM card 98xx1 is due on 9 Nov"));
        assertEquals("electricity", Billers.ofMessage("TANGEDCO: pay by credit card or UPI"));
        assertEquals("credit card", Billers.ofMessage("Your HDFC Credit Card statement: Total due Rs 12,400. Pay via net banking."));
        assertEquals("credit card", Billers.ofMessage("Thank you for your payment of Rs 12,400 towards your HDFC Bank Credit Card XX1234."));
        DueBill jio = only(BillScan.scan(Collections.singletonList(sms("JD-AIRTEL",
                "Your Airtel postpaid bill of Rs 499 is due on 09-Nov-2026. Pay using credit card or UPI.", 10, 30)), BillScanTest.ZONE));
        assertEquals("mobile", jio.kind);
    }

    // ------------------------------------------------------------------ bills and receipts

    @Test
    public void lateFeeWordingIsNotAReceipt() {
        SmsInsights.Message late = sms("VM-TNEBLT", "Reminder: pay your electricity bill of Rs 1,240 by 05-Nov-2026."
                + " Payment received after due date will attract surcharge.", 11, 2);
        List<DueBill> bills = BillScan.scan(Arrays.asList(BillScanTest.EB, late), BillScanTest.ZONE);
        assertFalse(only(bills).paid);
        assertEquals(1, BillScan.toAlert(bills, TODAY, Collections.emptySet()).size());
        SmsInsights.Message notPaid = sms("VM-TNEBLT", "Your EB bill of Rs 800 is due on 08-Nov-2026. If not paid, supply will be disconnected.", 11, 1);
        assertEquals(LocalDate.of(2026, 11, 8), only(BillScan.scan(Collections.singletonList(notPaid), BillScanTest.ZONE)).due);
    }

    @Test
    public void moreIgnoreIfPaidWordings() {
        String[] endings = {"Ignore this msg if you have paid.", "Already paid? Please ignore.", "Kindly ignore if payment already made.",
                "If you have already paid, please ignore.", "Pls ignore if paid already."};
        for (String end : endings) {
            SmsInsights.Message m = sms("VM-TNEBLT", "Your electricity bill of Rs 1,240 is due on 05-Nov-2026. " + end, 10, 25);
            DueBill b = only(BillScan.scan(Collections.singletonList(m), BillScanTest.ZONE));
            assertEquals(end, LocalDate.of(2026, 11, 5), b.due);
            assertFalse(end, b.paid);
        }
    }

    @Test
    public void upiPaymentFromTheCardBankDoesNotPayTheCard() {
        SmsInsights.Message upi = sms("AX-HDFCBK", "Your payment of Rs.200.00 to SWIGGY via UPI is successful. Ref 1234", 11, 1);
        SmsInsights.Message merchant = sms("AX-HDFCBK", "Payment of Rs 500 to Amazon successful.", 11, 1);
        assertFalse(only(BillScan.scan(Arrays.asList(BillScanTest.CARD, upi, merchant), BillScanTest.ZONE)).paid);
        SmsInsights.Message thanks = sms("AX-HDFCBK", "Thank you for your payment of Rs 12,400. Ref 99.", 11, 2);
        assertTrue("a plain thank-you from the card's bank pays it",
                only(BillScan.scan(Arrays.asList(BillScanTest.CARD, thanks), BillScanTest.ZONE)).paid);
    }

    @Test
    public void autoDebitNoticeIsNotAPayment() {
        SmsInsights.Message loan = sms("AX-HDFCBK", "Your loan EMI of Rs 5,000 is due on 06-Nov-2026.", 10, 30);
        SmsInsights.Message notice = sms("AX-HDFCBK",
                "EMI of Rs 5,000 for loan a/c XX99 will be auto debited on 06-Nov. Please maintain sufficient balance.", 11, 2);
        assertFalse(only(BillScan.scan(Arrays.asList(loan, notice), BillScanTest.ZONE)).paid);
        SmsInsights.Message debited = sms("AX-HDFCBK", "Rs 5,000 debited from a/c XX12 towards loan EMI. Ref 77.", 11, 6);
        assertTrue(only(BillScan.scan(Arrays.asList(loan, debited), BillScanTest.ZONE)).paid);
    }

    @Test
    public void bankDebitNamingTheCardBillPaysIt() {
        SmsInsights.Message debit = sms("AX-SBIINB", "Rs 12,400 debited from a/c XX12 towards your HDFC credit card bill. Ref 5.", 11, 1);
        assertTrue(only(BillScan.scan(Arrays.asList(BillScanTest.CARD, debit), BillScanTest.ZONE)).paid);
        assertFalse("spending is still not a payment",
                only(BillScan.scan(Arrays.asList(BillScanTest.CARD, BillScanTest.CARD_SPEND), BillScanTest.ZONE)).paid);
    }

    @Test
    public void receiptBeforeAnIgnoreIfPaidReminderStillCounts() {
        SmsInsights.Message paid = sms("VM-TNEBLT", "Payment of Rs 1,240 received for SC No 0123. Thank you.", 11, 1);
        SmsInsights.Message reminder = sms("VM-TNEBLT",
                "Reminder: your electricity bill of Rs 1,240 is due on 05-Nov-2026. Please ignore if already paid.", 11, 3);
        List<DueBill> bills = BillScan.scan(Arrays.asList(BillScanTest.EB, paid, reminder), BillScanTest.ZONE);
        assertTrue(only(bills).paid);
        assertTrue(BillScan.toAlert(bills, TODAY, Collections.emptySet()).isEmpty());
        // ...but not a receipt from before the first message about this bill (last month's).
        SmsInsights.Message old = sms("VM-TNEBLT", "Payment of Rs 1,100 received for SC No 0123. Thank you.", 10, 1);
        assertFalse(only(BillScan.scan(Arrays.asList(old, BillScanTest.EB, reminder), BillScanTest.ZONE)).paid);
    }

    // ------------------------------------------------------------------ reminders

    @Test
    public void remindersForTheSameMorningJoin() {
        DueBill eb = BillAlertTest.bill("electricity", 1240, TODAY.plusDays(1));
        DueBill card = BillAlertTest.bill("credit card", 12400, TODAY.plusDays(1));
        String keys = BillScan.mergeKeys("", Collections.singletonList(eb));
        assertEquals("electricity|2026-11-05;", keys);
        keys = BillScan.mergeKeys(keys, Arrays.asList(card, eb));
        assertEquals("electricity|2026-11-05;credit card|2026-11-05;", keys);
        assertEquals("credit card|2026-11-05;", BillScan.mergeKeys(null, Collections.singletonList(card)));
    }

    @Test
    public void reminderSlotsNeverCollideWithinMonths() {
        Set<Integer> slots = new HashSet<>();
        for (int i = 0; i < 256; i++) {
            int slot = BillScan.reminderSlot(TODAY.plusDays(i));
            assertTrue(slot >= 0 && slot < 256);
            slots.add(slot);
        }
        assertEquals(256, slots.size());
        assertEquals(BillScan.reminderSlot(TODAY), BillScan.reminderSlot(TODAY.plusDays(256)));
    }

    // ------------------------------------------------------------------ answers

    @Test
    public void paidAnswerWithNoOrDontStillMeansPaid() {
        BillAlertTest.Talk c = new BillAlertTest.Talk();
        assertTrue(BillAlert.saysPaid(c, "no need i already paid it"));
        assertTrue(BillAlert.saysPaid(c, "i paid it don't remind me"));
        assertTrue(BillAlert.saysPaid(c, "no i have paid it"));
        assertFalse(BillAlert.saysPaid(c, "i never paid it"));
        assertFalse(BillAlert.saysPaid(c, "no i haven't paid it"));

        BillAlertTest.Recorder a = new BillAlertTest.Recorder();
        BillAlert.reminder(c, Collections.singletonList(BillAlertTest.bill("electricity", 1240, TODAY)), TODAY.atTime(9, 0), "", a);
        assertTrue(c.user("i paid it don't remind me"));
        assertEquals(Collections.singletonList("electricity|2026-11-04"), a.paid);
        assertTrue(a.reminders.isEmpty());
        assertFalse(c.waiting());
    }

    @Test
    public void okayToHaveYouPaidItIsNotPaid() {
        BillAlertTest.Talk c = new BillAlertTest.Talk();
        BillAlertTest.Recorder a = new BillAlertTest.Recorder();
        BillAlert.reminder(c, Collections.singletonList(BillAlertTest.bill("electricity", 1240, TODAY)), TODAY.atTime(9, 0), "", a);
        assertTrue(c.user("okay"));
        assertTrue(a.paid.isEmpty());
        assertEquals("Okay. Shall I remind you again in two hours?", c.last());
        assertTrue(c.user("yes"));
        assertEquals(Collections.singletonList("electricity|2026-11-04@2026-11-04T11:00"), a.reminders);

        BillAlertTest.Talk e = new BillAlertTest.Talk();
        BillAlertTest.Recorder b = new BillAlertTest.Recorder();
        BillAlert.evening(e, Collections.singletonList(BillAlertTest.bill("gas", 900, TODAY)), TODAY, b);
        assertTrue(e.user("okay"));
        assertTrue(b.paid.isEmpty());
        assertEquals("Okay, please pay it tonight to avoid a late fee.", e.last());
        // A real yes still means paid.
        BillAlertTest.Talk y = new BillAlertTest.Talk();
        BillAlert.evening(y, Collections.singletonList(BillAlertTest.bill("gas", 900, TODAY)), TODAY, b);
        assertTrue(y.user("yes"));
        assertEquals(Collections.singletonList("gas|2026-11-04"), b.paid);
    }

    @Test
    public void okayToShallIRemindYouStillMeansYes() {
        BillAlertTest.Talk c = new BillAlertTest.Talk();
        BillAlertTest.Recorder a = new BillAlertTest.Recorder();
        BillAlert.evening(c, Collections.singletonList(BillAlertTest.bill("electricity", 1240, TODAY.plusDays(1))), TODAY, a);
        assertTrue(c.user("okay"));
        assertEquals(Collections.singletonList("electricity|2026-11-05@2026-11-05T09:00"), a.reminders);
    }

    @Test
    public void nextWeekLooksTwoWeeksAhead() {
        List<DueBill> bills = Collections.singletonList(new DueBill("water", "water", 300, TODAY.plusDays(10), 0, "VM-X", false));
        BillAlertTest.Talk c = new BillAlertTest.Talk();
        BillAnswers.answer(c, BillAnswers.Ask.TWO_WEEKS, "", bills, TODAY, new BillAlertTest.Recorder());
        assertEquals("Yes, your water bill of 300 rupees is due on 14 November. Shall I remind you on the morning it's due?", c.last());
        BillAlertTest.Talk w = new BillAlertTest.Talk();
        BillAnswers.answer(w, BillAnswers.Ask.WEEK, "", bills, TODAY, new BillAlertTest.Recorder());
        assertTrue(w.last(), w.last().startsWith("No bills are due this week in your messages. The next one is your water bill"));
        BillAlertTest.Talk n = new BillAlertTest.Talk();
        BillAnswers.answer(n, BillAnswers.Ask.TWO_WEEKS, "", Collections.emptyList(), TODAY, new BillAlertTest.Recorder());
        assertEquals("No bills are due in the next two weeks in your messages.", n.last());
    }

    @Test
    public void didIPayMyBill() {
        List<DueBill> bills = Arrays.asList(
                new DueBill("electricity", "electricity", 1240, TODAY.plusDays(1), 0, "VM-X", false),
                new DueBill("mobile", "mobile", 499, TODAY.plusDays(3), 0, "VM-X", true),
                new DueBill("gas", "gas", 900, TODAY.minusDays(1), 0, "VM-X", false));
        BillAlertTest.Talk c = new BillAlertTest.Talk();
        BillAlertTest.Recorder a = new BillAlertTest.Recorder();
        BillAnswers.answer(c, BillAnswers.Ask.PAID, "electricity", bills, TODAY, a);
        assertEquals("I don't see a payment message for it yet. Your electricity bill of 1,240 rupees is due tomorrow."
                + " Shall I remind you tomorrow morning?", c.last());
        assertTrue(c.user("no"));
        BillAnswers.answer(c, BillAnswers.Ask.PAID, "mobile", bills, TODAY, a);
        assertEquals("Yes, it looks paid: I see a payment message after the bill. Your mobile bill of 499 rupees is due on Saturday, 7 November.",
                c.last());
        BillAnswers.answer(c, BillAnswers.Ask.PAID, "gas", bills, TODAY, a);
        assertEquals("Your gas bill of 900 rupees was due yesterday, and I don't see a payment for it yet.", c.last());
        assertTrue(a.reminders.isEmpty());
    }

    // ------------------------------------------------------------------ phrases

    @Test
    public void morePhrasesPeopleSay() {
        assertEquals(BillAnswers.Ask.ONE, BillDueFeature.kind("when is my loan emi due"));
        assertEquals(BillAnswers.Ask.ONE, BillDueFeature.kind("when is my emi due"));
        assertEquals(BillAnswers.Ask.ONE, BillDueFeature.kind("when is my insurance premium due"));
        assertEquals(BillAnswers.Ask.ONE, BillDueFeature.kind("how many days until my credit card bill is due"));
        assertEquals(BillAnswers.Ask.ONE, BillDueFeature.kind("any emi due this week"));
        assertEquals(BillAnswers.Ask.PAID, BillDueFeature.kind("did i pay my electricity bill"));
        assertEquals(BillAnswers.Ask.PAID, BillDueFeature.kind("is my credit card bill paid"));
        assertEquals(BillAnswers.Ask.PAID, BillDueFeature.kind("have i paid the phone bill"));
        assertEquals(BillAnswers.Ask.TWO_WEEKS, BillDueFeature.kind("any bills due next week"));
        assertEquals(BillAnswers.Ask.WEEK, BillDueFeature.kind("any bills due this week"));
    }

    @Test
    public void stillLeavesOthersAlone() {
        BillDueFeature f = new BillDueFeature();
        for (String s : new String[]{"how much did i pay for my electricity bill", "how much did i spend on bills this week",
                "when is my phone due for update", "when is my project due", "how much is my emi", "what is youtube premium",
                "premium tea brands", "pay 1240 to tneb", "show my reminders", "is my library book due today", "did i pay ravi"}) {
            assertNull(s, BillDueFeature.kind(s));
            assertFalse(s, f.matches(s));
        }
    }
}
