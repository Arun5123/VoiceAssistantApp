package com.example.voiceassistant.features.expenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.sms.SmsInsights;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Credit card statements and due reminders from HDFC, ICICI, SBI Card, Axis and Kotak. */
public class CardBillsTest {
    static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    static long at(int month, int day) {
        return LocalDate.of(2026, month, day).atTime(10, 0).atZone(IST).toInstant().toEpochMilli();
    }

    static final String HDFC = "Statement for HDFC Bank Credit Card ending 4321: Total Amt Due Rs.18,240.00, "
            + "Min Amt Due Rs.912.00. Pay by 13-11-2026 to avoid late fee.";
    static final String ICICI = "ICICI Bank Credit Card XX9876 Statement: Total Amount Due INR 7,450.50; "
            + "Minimum Amount Due INR 372.00; Due Date 20-Nov-26.";
    static final String SBI = "Your SBI Card ending 5566 e-statement has been sent. Total Amt Due: Rs 12,300; "
            + "Min Amt Due: Rs 615; Payment Due Date: 18/11/2026.";
    static final String AXIS = "Payment of INR 5,600.00 towards your Axis Bank Credit Card XX7788 is due on 15-Nov-26. "
            + "Minimum amount due INR 280.00. Please ignore if already paid.";
    static final String KOTAK = "Kotak Credit Card xx3344 bill: Total due Rs 9,999, min due Rs 500, due date 22 Nov 2026.";

    private static CardBill parse(String sender, String body) {
        return CardBills.parse(sender, body, at(10, 28), IST);
    }

    private static void bill(CardBill b, String bank, String last4, double total, double min, LocalDate due) {
        assertNotNull(b);
        assertEquals(bank, b.bank);
        assertEquals(last4, b.last4);
        assertEquals(total, b.total, 0.001);
        assertEquals(min, b.minimum, 0.001);
        assertEquals(due, b.due);
    }

    @Test
    public void hdfcStatement() {
        bill(parse("AD-HDFCBK", HDFC), "HDFC", "4321", 18240, 912, LocalDate.of(2026, 11, 13));
    }

    @Test
    public void iciciStatement() {
        bill(parse("JM-ICICIB", ICICI), "ICICI", "9876", 7450.50, 372, LocalDate.of(2026, 11, 20));
    }

    @Test
    public void sbiCardStatement() {
        bill(parse("VM-SBICRD", SBI), "SBI", "5566", 12300, 615, LocalDate.of(2026, 11, 18));
    }

    @Test
    public void axisDueReminder() {
        bill(parse("AX-AXISBK", AXIS), "Axis", "7788", 5600, 280, LocalDate.of(2026, 11, 15));
    }

    @Test
    public void kotakBill() {
        bill(parse("BZ-KOTAKB", KOTAK), "Kotak", "3344", 9999, 500, LocalDate.of(2026, 11, 22));
    }

    @Test
    public void notCardBills() {
        assertNull(parse("AD-HDFCBK", "Rs.1,499.00 spent on HDFC Bank Card x4321 at AMAZON on 2026-11-05. Avl Limit Rs 50,000"));
        assertNull(parse("AD-HDFCBK", "Payment of Rs.18,240.00 received towards your HDFC Bank Credit Card ending 4321. Thank you."));
        assertNull(parse("AD-HDFCBK", "123456 is the OTP for your HDFC Bank Credit Card 4321 payment of Rs 18,240 due on 13-11-2026."));
        assertNull(parse("VM-AIRTEL", "Your Airtel bill of Rs 499 is due on 12-11-2026. Pay using debit card or UPI."));
        assertNull(parse("+919876543210", HDFC));
    }

    @Test
    public void laterReceiptMarksPaid() {
        List<SmsInsights.Message> inbox = Arrays.asList(
                new SmsInsights.Message("AD-HDFCBK", HDFC, at(10, 28)),
                new SmsInsights.Message("JM-ICICIB", ICICI, at(10, 30)),
                new SmsInsights.Message("AD-HDFCBK", "Payment of Rs.18,240.00 received towards your HDFC Bank Credit Card "
                        + "ending 4321 on 09-11-2026. Thank you.", at(11, 9)));
        List<CardBill> bills = CardBills.scan(inbox, IST);
        assertEquals(2, bills.size());
        CardBill hdfc = bills.get(0).bank.equals("HDFC") ? bills.get(0) : bills.get(1);
        CardBill icici = bills.get(0).bank.equals("ICICI") ? bills.get(0) : bills.get(1);
        assertTrue(hdfc.paid);
        assertFalse(icici.paid);
        List<CardBill> open = CardBills.unpaid(bills, LocalDate.of(2026, 11, 10));
        assertEquals(1, open.size());
        assertEquals("ICICI", open.get(0).bank);
    }

    @Test
    public void bankDebitTowardsCardMarksPaid() {
        List<SmsInsights.Message> inbox = Arrays.asList(
                new SmsInsights.Message("AD-HDFCBK", HDFC, at(10, 28)),
                new SmsInsights.Message("VM-SBIINB", "Rs.18,240.00 debited from A/c XX5678 towards HDFC Credit Card XX4321 on 08-11-26.",
                        at(11, 8)));
        assertTrue(CardBills.scan(inbox, IST).get(0).paid);
    }

    @Test
    public void receiptForOtherCardDoesNotMarkPaid() {
        List<SmsInsights.Message> inbox = Arrays.asList(
                new SmsInsights.Message("AD-HDFCBK", HDFC, at(10, 28)),
                new SmsInsights.Message("AD-HDFCBK", "Payment of Rs.5,000.00 received towards your HDFC Bank Credit Card "
                        + "ending 9999. Thank you.", at(11, 8)));
        assertFalse(CardBills.scan(inbox, IST).get(0).paid);
    }

    @Test
    public void reminderNotPaymentBeforeIt() {
        // A "please ignore if already paid" reminder is not a receipt.
        List<SmsInsights.Message> inbox = Arrays.asList(
                new SmsInsights.Message("AX-AXISBK", AXIS, at(11, 1)),
                new SmsInsights.Message("AX-AXISBK", AXIS, at(11, 12)));
        List<CardBill> bills = CardBills.scan(inbox, IST);
        assertEquals(1, bills.size());
        assertFalse(bills.get(0).paid);
    }

    @Test
    public void userMarkedPaid() {
        CardBill b = parse("AD-HDFCBK", HDFC);
        List<CardBill> out = CardBills.withUserPaid(Collections.singletonList(b), Collections.singleton(b.key()));
        assertTrue(out.get(0).paid);
        assertEquals("hdfc|4321|2026-11-13", b.key());
    }

    @Test
    public void remindersThreeDaysAndOneDayBefore() {
        List<CardBill> bills = Collections.singletonList(parse("AD-HDFCBK", HDFC)); // due 13 Nov
        List<String> done = new ArrayList<>();
        assertTrue(CardBills.reminders(bills, LocalDate.of(2026, 11, 9), done).isEmpty());
        List<CardBills.Reminder> r = CardBills.reminders(bills, LocalDate.of(2026, 11, 10), done);
        assertEquals(1, r.size());
        assertEquals(3, r.get(0).stage);
        done.add(r.get(0).key());
        assertTrue(CardBills.reminders(bills, LocalDate.of(2026, 11, 11), done).isEmpty());
        r = CardBills.reminders(bills, LocalDate.of(2026, 11, 12), done);
        assertEquals(1, r.get(0).stage);
        done.add(r.get(0).key());
        assertTrue(CardBills.reminders(bills, LocalDate.of(2026, 11, 13), done).isEmpty());
        assertTrue(CardBills.reminders(CardBills.withUserPaid(bills, Collections.singleton(bills.get(0).key())),
                LocalDate.of(2026, 11, 12), new ArrayList<>()).isEmpty());
    }

    @Test
    public void pickByBankOrDigits() {
        List<CardBill> bills = Arrays.asList(parse("AD-HDFCBK", HDFC), parse("JM-ICICIB", ICICI));
        LocalDate today = LocalDate.of(2026, 11, 10);
        assertEquals("ICICI", CardBills.pick(bills, "icici", today).bank);
        assertEquals("HDFC", CardBills.pick(bills, "4321", today).bank);
        assertEquals("HDFC", CardBills.pick(bills, "", today).bank); // soonest due
        assertNull(CardBills.pick(bills, "axis", today));
    }

    @Test
    public void pruneOldKeys() {
        List<String> kept = CardBills.prune(Arrays.asList("hdfc|4321|2026-11-13#3", "hdfc|4321|2026-06-13", "x|?"),
                LocalDate.of(2026, 11, 10));
        assertEquals(Collections.singletonList("hdfc|4321|2026-11-13#3"), kept);
    }
}
