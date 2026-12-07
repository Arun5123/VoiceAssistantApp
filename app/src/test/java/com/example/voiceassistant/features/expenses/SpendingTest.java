package com.example.voiceassistant.features.expenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.sms.SmsInsights;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Totals by period and category, refunds, duplicates, and the unusual-spending warnings. */
public class SpendingTest {
    static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    static long at(int month, int day, int hour) {
        return LocalDate.of(2026, month, day).atTime(hour, 0).atZone(IST).toInstant().toEpochMilli();
    }

    static Txn debit(double amount, String merchant, String cat, long at) {
        return new Txn(Txn.Kind.DEBIT, amount, merchant, cat, "HDFC", at);
    }

    @Test
    public void fromMessagesSkipsNoiseAndDuplicates() {
        String swiggy = "Sent Rs.250.00\nFrom HDFC Bank A/C *1234\nTo SWIGGY\nOn 05/11/26\nRef 430912345678";
        List<SmsInsights.Message> inbox = Arrays.asList(
                new SmsInsights.Message("VM-HDFCBK", swiggy, at(11, 5, 13)),
                new SmsInsights.Message("AD-HDFCBK", swiggy, at(11, 5, 13) + 5_000), // stored twice
                new SmsInsights.Message("VM-HDFCBK", "123456 is your OTP. Do not share.", at(11, 5, 14)),
                new SmsInsights.Message("JM-ICICIB", "INR 2,350.00 spent using ICICI Bank Card XX9876 on 06-Nov-26 on "
                        + "IND*BHARAT PETROLEUM. Avl Limit: INR 1,45,000.00.", at(11, 6, 9)),
                new SmsInsights.Message("VM-HDFCBK", "Refund of Rs.100.00 from SWIGGY has been credited to your HDFC Bank A/c XX1234.",
                        at(11, 7, 9)));
        List<Txn> txns = Spending.fromMessages(inbox);
        assertEquals(3, txns.size());
        assertEquals(Txn.Kind.REFUND, txns.get(0).kind); // newest first
        Spending.Summary s = Spending.summarise(txns, at(11, 1, 0), at(12, 1, 0), Spending.Filter.NONE);
        assertEquals(2500, s.total, 0.001);
        assertEquals(100, s.refunds, 0.001);
        assertEquals(2, s.payments);
        assertEquals(Arrays.asList(SpendCategories.FUEL, SpendCategories.FOOD), new ArrayList<>(s.byCategory.keySet()));
        assertEquals(150, s.byCategory.get(SpendCategories.FOOD), 0.001);
        assertEquals(2350, s.biggest.get(0).amount, 0.001);
    }

    @Test
    public void filterByCategoryAndPayee() {
        List<Txn> txns = Arrays.asList(
                debit(250, "Swiggy", SpendCategories.FOOD, at(11, 2, 13)),
                debit(400, "Zomato", SpendCategories.FOOD, at(11, 3, 13)),
                debit(900, "Bigbasket", SpendCategories.GROCERIES, at(11, 3, 18)),
                debit(700, "Swiggy", SpendCategories.FOOD, at(10, 20, 13)));
        long from = at(11, 1, 0), to = at(12, 1, 0);
        assertEquals(650, Spending.summarise(txns, from, to, new Spending.Filter(SpendCategories.FOOD, null)).total, 0.001);
        assertEquals(250, Spending.summarise(txns, from, to, new Spending.Filter(null, "swiggy")).total, 0.001);
        assertEquals(1550, Spending.summarise(txns, from, to, Spending.Filter.NONE).total, 0.001);
        assertEquals("Bigbasket", Spending.topMerchant(txns, from, to));
    }

    @Test
    public void refundsNeverMakeTotalNegative() {
        List<Txn> txns = Collections.singletonList(new Txn(Txn.Kind.REFUND, 500, "Amazon", SpendCategories.SHOPPING, "", at(11, 2, 9)));
        Spending.Summary s = Spending.summarise(txns, at(11, 1, 0), at(12, 1, 0), Spending.Filter.NONE);
        assertEquals(0, s.total, 0.001);
        assertEquals(500, s.refunds, 0.001);
        assertTrue(s.byCategory.isEmpty());
    }

    // ------------------------------------------------------------------ warnings

    /** Three months of ordinary spending: ~300 a payment, food ~3,000 a month. */
    static List<Txn> history() {
        List<Txn> out = new ArrayList<>();
        for (int m = 8; m <= 10; m++) {
            for (int d = 1; d <= 28; d += 3) out.add(debit(300, "Swiggy", SpendCategories.FOOD, at(m, d, 13)));
        }
        return out;
    }

    @Test
    public void bigPaymentWarned() {
        List<Txn> txns = history();
        txns.add(debit(24_000, "Croma", SpendCategories.SHOPPING, at(11, 10, 15)));
        List<SpendWarnings.Warning> ws = SpendWarnings.find(txns, LocalDate.of(2026, 11, 10), IST, Collections.emptySet());
        assertEquals(1, ws.size());
        assertEquals(SpendWarnings.Kind.BIG_PAYMENT, ws.get(0).kind);
        assertEquals(300, ws.get(0).usual, 0.001);
        // Said once only.
        assertTrue(SpendWarnings.find(txns, LocalDate.of(2026, 11, 10), IST, Collections.singleton(ws.get(0).key)).isEmpty());
    }

    @Test
    public void recurringBigPaymentNotWarned() {
        List<Txn> txns = history();
        txns.add(debit(15_000, "Landlord Rent", SpendCategories.BILLS, at(10, 5, 9)));
        txns.add(debit(15_000, "Landlord Rent", SpendCategories.BILLS, at(11, 5, 9)));
        assertTrue(SpendWarnings.bigPayments(txns, at(11, 5, 0), at(11, 6, 0)).isEmpty());
    }

    @Test
    public void noWarningWithoutEnoughHistory() {
        List<Txn> txns = new ArrayList<>();
        txns.add(debit(300, "Swiggy", SpendCategories.FOOD, at(11, 1, 13)));
        txns.add(debit(24_000, "Croma", SpendCategories.SHOPPING, at(11, 10, 15)));
        assertTrue(SpendWarnings.find(txns, LocalDate.of(2026, 11, 10), IST, Collections.emptySet()).isEmpty());
    }

    @Test
    public void categoryOverItsAverage() {
        List<Txn> txns = history(); // food 3,000 a month
        for (int d = 1; d <= 9; d++) txns.add(debit(600, "Zomato", SpendCategories.FOOD, at(11, d, 20)));
        List<SpendWarnings.Warning> ws = SpendWarnings.categoriesHigh(txns, LocalDate.of(2026, 11, 10), IST);
        assertEquals(1, ws.size());
        assertEquals(SpendCategories.FOOD, ws.get(0).category);
        assertEquals(5400, ws.get(0).amount, 0.001);
        assertEquals(3000, ws.get(0).usual, 0.001);
    }

    @Test
    public void manySmallPaymentsInADay() {
        List<Txn> txns = history();
        for (int h = 8; h < 15; h++) txns.add(debit(40, "Tea Stall", SpendCategories.FOOD, at(11, 10, h)));
        SpendWarnings.Warning w = SpendWarnings.manySmall(txns, LocalDate.of(2026, 11, 10), at(11, 10, 0), at(11, 11, 0));
        assertEquals(7, w.count);
        assertEquals(280, w.amount, 0.001);
        String text = ExpenseText.warning(w, LocalDate.of(2026, 11, 10), IST, false);
        assertEquals("You've made 7 small payments today, adding up to 280 rupees.", text);
    }

    @Test
    public void pruneKeepsRecentKeys() {
        long now = at(11, 10, 12);
        List<String> kept = SpendWarnings.prune(Arrays.asList("small|2026-11-09", "small|2026-06-01", "cat|food|2026-11",
                "cat|food|2026-5", "big|" + at(11, 1, 9) + "|24000", "junk"), now);
        assertEquals(Arrays.asList("small|2026-11-09", "cat|food|2026-11", "big|" + at(11, 1, 9) + "|24000"), kept);
    }

    @Test
    public void ownAccountTransfersAndCrossChannelDupsAreExcludedWhileAtmStaysTwo() {
        List<SmsInsights.Message> inbox = Arrays.asList(
                new SmsInsights.Message("VM-HDFCBK", "Sent Rs.10,000.00 from HDFC Bank A/c *1234 to Kotak Mahindra Bank Ref 111222333444", at(11, 5, 8)),
                new SmsInsights.Message("VM-KOTAKB", "Received Rs.10,000.00 in your Kotak Bank AC X5678 from HDFC A/c XX1234 Ref 111222333444", at(11, 5, 8) + 60_000),
                new SmsInsights.Message("VM-TMBANK", "Rs.10,000.00 withdrawn at ATM from A/c X9012 on 05-11-26 Ref 555666777888", at(11, 5, 12)),
                new SmsInsights.Message("VM-TMBANK", "Rs.10,000.00 withdrawn at ATM from A/c X9012 on 05-11-26 Ref 555666777999", at(11, 5, 12) + 60_000),
                new SmsInsights.Message("VM-HDFCBK", "Rs.400.00 debited from HDFC Bank A/c XX1234 for SWIGGY on 05-11-26", at(11, 5, 14)),
                new SmsInsights.Message("VM-PHONPE", "Paid Rs.400.00 to Swiggy from HDFC Bank A/c XX1234", at(11, 5, 14) + 12 * 60_000L));
        List<Txn> txns = Spending.fromMessages(inbox);
        assertEquals(3, txns.size());
        Spending.Summary s = Spending.summarise(txns, at(11, 1, 0), at(12, 1, 0), Spending.Filter.NONE);
        assertEquals(20_400, s.total, 0.001);
    }

    @Test
    public void manualVoiceEntryMatchingBankSmsIsLinkedOutUnlessCash() {
        List<Txn> bank = Collections.singletonList(debit(250, "Swiggy", SpendCategories.FOOD, at(11, 5, 13)));
        List<com.example.voiceassistant.features.money.Entry> manual = Arrays.asList(
                new com.example.voiceassistant.features.money.Entry(1, 250, false, "food", "lunch at swiggy", at(11, 5, 14)),
                new com.example.voiceassistant.features.money.Entry(2, 250, false, "food", "cash lunch", at(11, 5, 15)));
        List<Txn> kept = Spending.fromTracker(manual, bank);
        assertEquals(1, kept.size());
        assertEquals("cash lunch", kept.get(0).merchant);
    }
}
