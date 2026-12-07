package com.example.voiceassistant.features.billdue;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.sms.SmsInsights;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Which inbox bills are due, which are paid, and which the evening alert brings up. */
public class BillScanTest {
    static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    static final LocalDate TODAY = LocalDate.of(2026, 11, 4);

    static SmsInsights.Message sms(String sender, String body, int month, int day) {
        long at = LocalDateTime.of(2026, month, day, 10, 0).atZone(ZONE).toInstant().toEpochMilli();
        return new SmsInsights.Message(sender, body, at);
    }

    static final SmsInsights.Message EB = sms("VM-TNEBLT",
            "Dear consumer, your electricity bill of Rs 1,240 for service 0123 is due on 05-Nov-2026. Pay online to avoid disconnection.", 10, 25);
    static final SmsInsights.Message EB_PAID = sms("VM-TNEBLT-S",
            "Payment of Rs 1,240 received for SC No 0123. Thank you.", 11, 2);
    static final SmsInsights.Message CARD = sms("AX-HDFCBK",
            "Your HDFC Credit Card statement: Total due Rs 12,400.00, minimum due Rs 620. Due date 04/11/26.", 10, 20);
    static final SmsInsights.Message CARD_SPEND = sms("AX-HDFCBK",
            "Rs 500.00 spent on HDFC Bank Credit Card XX1234 at SWIGGY on 2026-10-28. Avl limit Rs 50,000.", 10, 28);
    static final SmsInsights.Message JIO = sms("JD-JIOPAY",
            "Your Jio postpaid bill of Rs 499 is due on Nov 9. Please ignore if already paid.", 10, 30);
    static final SmsInsights.Message GAS_NO_DATE = sms("VK-INDANE",
            "Your gas bill of Rs 900 is due. Pay now.", 10, 30);

    @Test
    public void findsBillsWithDueDates() {
        List<DueBill> bills = BillScan.scan(Arrays.asList(EB, CARD, JIO), ZONE);
        assertEquals(3, bills.size());
        DueBill eb = BillScan.find(bills, "electricity");
        assertEquals(LocalDate.of(2026, 11, 5), eb.due);
        assertEquals(1240, eb.amount, 0.01);
        assertFalse(eb.paid);
        assertEquals(LocalDate.of(2026, 11, 4), BillScan.find(bills, "credit card").due);
        DueBill jio = BillScan.find(bills, "mobile");
        assertEquals("a reminder that says 'ignore if paid' is still a bill", LocalDate.of(2026, 11, 9), jio.due);
    }

    @Test
    public void laterReceiptMarksItPaid() {
        List<DueBill> bills = BillScan.scan(Arrays.asList(EB_PAID, EB), ZONE);
        assertTrue(BillScan.find(bills, "electricity").paid);
        assertTrue(BillScan.toAlert(bills, TODAY, Collections.emptySet()).isEmpty());
    }

    @Test
    public void receiptBeforeTheBillDoesNotCount() {
        SmsInsights.Message oldReceipt = sms("VM-TNEBLT", "Payment of Rs 1,100 received for SC No 0123. Thank you.", 10, 1);
        assertFalse(BillScan.find(BillScan.scan(Arrays.asList(EB, oldReceipt), ZONE), "electricity").paid);
    }

    @Test
    public void cardSpendingIsNotACardPayment() {
        assertFalse(BillScan.find(BillScan.scan(Arrays.asList(CARD, CARD_SPEND), ZONE), "credit card").paid);
        SmsInsights.Message cardPaid = sms("AX-HDFCBK",
                "Thank you for your payment of Rs 12,400 towards your HDFC Bank Credit Card XX1234.", 11, 1);
        assertTrue(BillScan.find(BillScan.scan(Arrays.asList(CARD, cardPaid), ZONE), "credit card").paid);
    }

    @Test
    public void debitForTheSameBillerPaysIt() {
        SmsInsights.Message debit = sms("AX-SBIINB",
                "Rs 1240 debited from a/c XX12 towards TANGEDCO electricity bill. Ref 4455.", 11, 3);
        assertTrue(BillScan.find(BillScan.scan(Arrays.asList(EB, debit), ZONE), "electricity").paid);
    }

    @Test
    public void otherBillsReceiptFromSameBankDoesNotCount() {
        SmsInsights.Message loan = sms("AX-HDFCBK", "Your loan EMI of Rs 5,000 is due on 06-Nov-2026.", 10, 30);
        SmsInsights.Message cardPaid = sms("AX-HDFCBK", "Payment of Rs 12,400 received towards your credit card.", 11, 1);
        List<DueBill> bills = BillScan.scan(Arrays.asList(loan, cardPaid), ZONE);
        assertFalse(BillScan.find(bills, "loan").paid);
    }

    @Test
    public void newestBillPerBillerWins() {
        SmsInsights.Message lastMonth = sms("VM-TNEBLT", "Your electricity bill of Rs 1,050 is due on 05-Oct-2026.", 9, 28);
        List<DueBill> bills = BillScan.scan(Arrays.asList(lastMonth, EB), ZONE);
        assertEquals(1, bills.size());
        assertEquals(LocalDate.of(2026, 11, 5), bills.get(0).due);
    }

    @Test
    public void billWithoutDateIsKeptButNeverAlerted() {
        List<DueBill> bills = BillScan.scan(Collections.singletonList(GAS_NO_DATE), ZONE);
        assertEquals(1, bills.size());
        assertNull(bills.get(0).due);
        assertTrue(BillScan.toAlert(bills, TODAY, Collections.emptySet()).isEmpty());
    }

    @Test
    public void alertsTodayAndTomorrowOnlyOnce() {
        List<DueBill> bills = BillScan.scan(Arrays.asList(EB, CARD, JIO), ZONE);
        List<DueBill> alert = BillScan.toAlert(bills, TODAY, Collections.emptySet());
        assertEquals(2, alert.size());
        assertEquals("credit card", alert.get(0).kind); // due today, soonest first
        assertEquals("electricity", alert.get(1).kind);
        List<String> done = new ArrayList<>();
        for (DueBill b : alert) done.add(b.key());
        assertTrue(BillScan.toAlert(bills, TODAY, done).isEmpty());
    }

    @Test
    public void userSaidPaid() {
        List<DueBill> bills = BillScan.scan(Collections.singletonList(EB), ZONE);
        List<DueBill> marked = BillScan.withUserPaid(bills, Collections.singleton("electricity|2026-11-05"));
        assertTrue(marked.get(0).paid);
    }

    @Test
    public void pruneDropsOldKeys() {
        List<String> kept = BillScan.prune(Arrays.asList("electricity|2026-11-05", "gas|2026-08-01", "x|?", "junk"), TODAY);
        assertEquals(Collections.singletonList("electricity|2026-11-05"), kept);
    }

    @Test
    public void nothingInAnEmptyInbox() {
        assertTrue(BillScan.scan(Collections.emptyList(), ZONE).isEmpty());
        assertNull(BillScan.find(Collections.emptyList(), "electricity"));
    }
}
