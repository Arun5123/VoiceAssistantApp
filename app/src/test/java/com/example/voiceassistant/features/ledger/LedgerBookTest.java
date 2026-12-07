package com.example.voiceassistant.features.ledger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/** The account-wise money book: balances stated vs estimated, duplicates, cards, totals. */
public class LedgerBookTest {
    private static final TimeZone TZ = TimeZone.getTimeZone("Asia/Kolkata");
    /** 14 Nov 2026, 10:00 IST. */
    private static final long NOW = java.time.ZonedDateTime.of(2026, 11, 14, 10, 0, 0, 0, java.time.ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli();
    private static final long DAY = 86_400_000L;

    private static long day(int d) {
        return java.time.ZonedDateTime.of(2026, 11, d, 12, 0, 0, 0, java.time.ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli();
    }

    private static LedgerBook.Added feed(LedgerBook book, String sender, String body, long at) {
        return book.add(SmsClassifier.classify(sender, body, at));
    }

    private static LedgerBook.AccountView view(LedgerBook book, String bank, String last4) {
        for (LedgerBook.AccountView v : book.accounts(NOW, TZ)) {
            if (v.account.bank.equals(bank) && v.account.last4.equals(last4)) return v;
        }
        return null;
    }

    // ------------------------------------------------------------------ balances

    @Test
    public void estimateIsTheStatedBalanceMovedByWhatCameAfter() {
        LedgerBook b = new LedgerBook();
        feed(b, "VM-HDFCBK", "Rs.85,000.00 credited to A/c XX1234 on 01-11-26 by NEFT Cr-SALARY. Avl bal Rs 1,02,000.00", day(1));
        feed(b, "VM-HDFCBK", "Sent Rs.250.00 From HDFC Bank A/C *1234 To SWIGGY On 05/11/26 Ref 430912345678", day(5));
        feed(b, "VM-HDFCBK", "Rs.1,000.00 debited from A/c XX1234 on 07-11-26 to VPA ravi@ybl (UPI Ref 430912345999)", day(7));
        LedgerBook.AccountView v = view(b, "HDFC", "1234");
        assertNotNull(v);
        assertTrue(v.hasStatedBalance);
        assertEquals(102000, v.statedBalance, 0.001);
        assertEquals(day(1), v.statedAt);
        assertEquals(1250, v.debitsSince, 0.001);
        assertEquals(2, v.movesSince);
        assertTrue(v.hasEstimate());
        assertEquals(100750, v.estimatedBalance, 0.001);
        assertEquals(100750, v.best(), 0.001);
    }

    @Test
    public void aNewerStatedBalanceReplacesTheEstimate() {
        LedgerBook b = new LedgerBook();
        feed(b, "VM-HDFCBK", "Update! INR 5,000.00 deposited in HDFC Bank A/c XX1234 on 01-NOV-26. Avl bal INR 20,000.00", day(1));
        feed(b, "VM-HDFCBK", "Rs.1,000.00 debited from A/c XX1234 on 03-11-26 to VPA ravi@ybl (UPI Ref 430912345999)", day(3));
        feed(b, "VM-HDFCBK", "Your A/c XX1234 balance is Rs 18,500.00 as on 06-NOV-26. -HDFC Bank", day(6));
        LedgerBook.AccountView v = view(b, "HDFC", "1234");
        assertEquals(18500, v.statedBalance, 0.001);
        assertEquals(day(6), v.statedAt);
        assertEquals(0, v.movesSince);
        assertFalse(v.hasEstimate());
        assertEquals(18500, v.best(), 0.001);
    }

    @Test
    public void anAccountThatNeverStatedABalanceHasNone() {
        LedgerBook b = new LedgerBook();
        feed(b, "VM-SBIINB", "Dear UPI user A/C X5678 debited by 120.0 on date 12Nov26 trf to RAVI KUMAR Refno 431234567890.", day(12));
        feed(b, "VM-SBIINB", "A/c X5678-credited by Rs. 5000 on 12Nov26 transfer from SURESH Ref No 431234500000", day(13));
        LedgerBook.AccountView v = view(b, "SBI", "5678");
        assertFalse(v.hasStatedBalance);
        assertTrue(Double.isNaN(v.best()));
        assertEquals(5000, v.monthCredits, 0.001);
        assertEquals(120, v.monthDebits, 0.001);
    }

    @Test
    public void creditCardsHaveNoBalanceAndNeverTouchABankAccount() {
        LedgerBook b = new LedgerBook();
        feed(b, "VM-HDFCBK", "Update! INR 5,000.00 deposited in HDFC Bank A/c XX1234 on 01-NOV-26. Avl bal INR 20,000.00", day(1));
        feed(b, "AX-HDFCBK", "Rs.1,200.00 spent on your HDFC Bank Credit Card ending 4321 at AMAZON on 12-11-26. Avl Limit Rs 88,800", day(12));
        LedgerBook.AccountView bank = view(b, "HDFC", "1234");
        LedgerBook.AccountView card = view(b, "HDFC", "4321");
        assertEquals(20000, bank.best(), 0.001);
        assertEquals(0, bank.movesSince);
        assertFalse(card.hasStatedBalance);
        assertEquals(88800, card.availableLimit, 0.001);
        assertEquals(1200, card.monthDebits, 0.001);
        LedgerBook.Totals t = b.totals(day(1), NOW, null);
        assertEquals(5000, t.credited, 0.001);
        assertEquals(0, t.debited, 0.001);
        assertEquals(1200, t.cardSpent, 0.001);
    }

    @Test
    public void unlinkedCardSpendsAreFlaggedNotSilentlySubtracted() {
        LedgerBook b = new LedgerBook();
        feed(b, "VM-HDFCBK", "Update! INR 5,000.00 deposited in HDFC Bank A/c XX1234 on 01-NOV-26. Avl bal INR 20,000.00", day(1));
        feed(b, "AD-HDFCBK", "Rs.300.00 spent on HDFC Bank Card x4321 at DMART on 2026-11-05:14:22:10", day(5));
        LedgerBook.AccountView bank = view(b, "HDFC", "1234");
        assertEquals(20000, bank.best(), 0.001);
        assertEquals(1, bank.unlinkedCardSpends);
        assertEquals(300, bank.unlinkedCardTotal, 0.001);
    }

    @Test
    public void aForeignCurrencySpendMakesTheEstimateUnavailableNotWrong() {
        LedgerBook b = new LedgerBook();
        feed(b, "VM-HDFCBK", "Your A/c XX1234 balance is Rs 18,500.00 as on 06-NOV-26. -HDFC Bank", day(6));
        feed(b, "VM-HDFCBK", "Spent USD 40.00 on HDFC Bank Debit Card ending 1234 at NETFLIX. A/c XX1234", day(8));
        LedgerBook.AccountView v = view(b, "HDFC", "1234");
        assertEquals(18500, v.statedBalance, 0.001);
        assertFalse(v.estimateReliable);
        assertTrue(Double.isNaN(v.best()));
    }

    @Test
    public void messagesThatArriveOutOfOrderAreReplayedByTime() {
        LedgerBook b = new LedgerBook();
        feed(b, "VM-HDFCBK", "Rs.1,000.00 debited from A/c XX1234 on 07-11-26 to VPA ravi@ybl (UPI Ref 430912345999)", day(7));
        feed(b, "VM-HDFCBK", "Your A/c XX1234 balance is Rs 18,500.00 as on 06-NOV-26. -HDFC Bank", day(6));
        LedgerBook.AccountView v = view(b, "HDFC", "1234");
        assertEquals(day(6), v.statedAt);
        assertEquals(17500, v.estimatedBalance, 0.001);
    }

    @Test
    public void failedFutureRequestedAndPromotionalMessagesChangeNothing() {
        LedgerBook b = new LedgerBook();
        feed(b, "VM-HDFCBK", "Your A/c XX1234 balance is Rs 18,500.00 as on 06-NOV-26. -HDFC Bank", day(6));
        feed(b, "VM-HDFCBK", "UPI txn of Rs.500.00 failed on HDFC Bank a/c XX1234. If debited, amount will be reversed in 3-5 working days.", day(7));
        feed(b, "VM-HDFCBK", "Rs.2,000.00 will be debited from your a/c XX1234 on 05-12-26 towards EMI (auto-debit)", day(8));
        feed(b, "VM-PAYTMB", "Ravi Kumar has requested Rs 500 from you on UPI. Open your UPI app to approve.", day(9));
        feed(b, "VM-HDFCBK-P", "Dear Customer, you have a pre-approved personal loan of Rs.5,00,000. Apply now T&C apply", day(10));
        feed(b, "VM-HDFCBK", "123456 is the OTP for txn of INR 1,200.00 at AMAZON. Do not share OTP with anyone.", day(11));
        LedgerBook.AccountView v = view(b, "HDFC", "1234");
        assertEquals(0, v.movesSince);
        assertEquals(18500, v.best(), 0.001);
        assertEquals(0, b.totals(day(1), NOW, null).debited, 0.001);
        assertEquals(0, b.totals(day(1), NOW, null).credited, 0.001);
    }

    @Test
    public void aReversalCreditOffsetsTheEarlierDebit() {
        LedgerBook b = new LedgerBook();
        feed(b, "VM-HDFCBK", "Your A/c XX1234 balance is Rs 18,500.00 as on 06-NOV-26. -HDFC Bank", day(6));
        feed(b, "VM-HDFCBK", "Rs.500.00 debited from A/c XX1234 on 07-11-26 to VPA zomato@ybl (UPI Ref 430912345001)", day(7));
        feed(b, "VM-HDFCBK", "UPI txn failed. Rs 500 debited has been reversed to your a/c XX1234.", day(7) + 60_000);
        assertEquals(18500, view(b, "HDFC", "1234").best(), 0.001);
    }

    // ------------------------------------------------------------------ duplicates

    @Test
    public void theSameSmsTwiceIsOneMessage() {
        LedgerBook b = new LedgerBook();
        String body = "Rs.250.00 debited from HDFC Bank A/c XX1234 on 05-11-26 to VPA swiggy@ybl UPI Ref 430912345678";
        assertEquals(LedgerBook.Added.NEW, feed(b, "VM-HDFCBK", body, day(5)));
        assertEquals(LedgerBook.Added.DUPLICATE_MESSAGE, feed(b, "VM-HDFCBK", body, day(5) + 3_000));
        assertEquals(1, b.all().size());
    }

    @Test
    public void theSamePaymentReportedByTheBankAndTheAppIsOnePayment() {
        LedgerBook b = new LedgerBook();
        assertEquals(LedgerBook.Added.NEW, feed(b, "VM-HDFCBK", "Rs.250.00 debited from HDFC Bank A/c XX1234 on 05-11-26 to VPA swiggy@ybl UPI Ref 430912345678", day(5)));
        assertEquals(LedgerBook.Added.SAME_TRANSACTION, feed(b, "VM-PHONPE", "Paid Rs.250.00 to Swiggy. UPI Ref No 430912345678. Debited from HDFC Bank A/c XX1234", day(5) + 20_000));
        assertEquals(1, b.totals(day(1), NOW, null).debits);
        assertEquals(250, b.totals(day(1), NOW, null).debited, 0.001);
    }

    @Test
    public void theSamePaymentWithoutAReferenceFromTwoSendersWithinMinutesIsOne() {
        LedgerBook b = new LedgerBook();
        feed(b, "VM-HDFCBK", "Rs.250.00 debited from HDFC Bank A/c XX1234 on 05-11-26 for SWIGGY. Avl bal Rs 5,000", day(5));
        assertEquals(LedgerBook.Added.SAME_TRANSACTION, feed(b, "VM-PAYTMB", "Rs.250.00 paid to Swiggy from Paytm Payments Bank. Debited from HDFC Bank A/c XX1234", day(5) + 60_000));
        assertEquals(1, b.totals(day(1), NOW, null).debits);
    }

    @Test
    public void twoPaymentsOfTheSameAmountWithDifferentReferencesAreTwo() {
        LedgerBook b = new LedgerBook();
        assertEquals(LedgerBook.Added.NEW, feed(b, "VM-HDFCBK", "Rs.20.00 debited from HDFC Bank A/c XX1234 on 05-11-26 to VPA chai@ybl UPI Ref 430912345001", day(5)));
        assertEquals(LedgerBook.Added.NEW, feed(b, "VM-HDFCBK", "Rs.20.00 debited from HDFC Bank A/c XX1234 on 05-11-26 to VPA chai@ybl UPI Ref 430912345002", day(5) + 120_000));
        assertEquals(2, b.totals(day(1), NOW, null).debits);
    }

    @Test
    public void mergingFillsInTheAccountDigitsAndBalance() {
        LedgerBook b = new LedgerBook();
        feed(b, "VM-PHONPE", "Paid Rs.250.00 to Swiggy. UPI Ref No 430912345678.", day(5));
        feed(b, "VM-HDFCBK", "Rs.250.00 debited from HDFC Bank A/c XX1234 on 05-11-26 to VPA swiggy@ybl UPI Ref 430912345678. Avl bal Rs 5,000", day(5) + 20_000);
        assertEquals(1, b.totals(day(1), NOW, null).debits);
    }

    // ------------------------------------------------------------------ queries

    private static LedgerBook month() {
        LedgerBook b = new LedgerBook();
        feed(b, "VM-HDFCBK", "Update! INR 85,000.00 deposited in HDFC Bank A/c XX1234 on 01-NOV-26 for NEFT Cr-HDFC0001234-ACME TECHNOLOGIES-SALARY NOV-HDFCN12345678.Avl bal INR 1,02,000.50", day(1));
        feed(b, "VM-HDFCBK", "Rs. 500.00 credited to a/c XXXXXX1234 on 12-11-26 by VPA ravi.kumar@oksbi (UPI Ref No 431234567890)", day(4));
        feed(b, "VM-HDFCBK", "Rs. 300.00 credited to a/c XXXXXX1234 on 12-11-26 by VPA ravi.kumar@oksbi (UPI Ref No 431234567891)", day(9));
        feed(b, "VM-HDFCBK", "Interest of Rs.312.00 credited to your A/c XX1234 on 30-09-26.", day(10));
        feed(b, "VM-HDFCBK", "Refund of Rs.100.00 from AMAZON has been credited to A/c XX1234 on 06-11-26.", day(11));
        feed(b, "VM-SBIINB", "Dear UPI user A/C X5678 debited by 120.0 on date 12Nov26 trf to RAVI KUMAR Refno 431234567800.", day(12));
        feed(b, "VM-SBIINB", "Rs.2000 withdrawn at SBI ATM S1NW000123 from A/c X5678 on 12Nov26. Avl Bal Rs 8,000.00", day(13));
        feed(b, "AD-HDFCBK", "Rs.1,200.00 spent on your HDFC Bank Credit Card ending 4321 at AMAZON on 12-11-26.", day(13));
        feed(b, "AD-HDFCBK", "Payment of Rs.5000.00 has been received towards your HDFC Bank Credit Card ending 4321 on 12/11/26", day(13) + 1000);
        feed(b, "VM-HDFCBK", "Rs.5000.00 debited from a/c **1234 on 13-11-26 towards HDFC CREDIT CARD XX4321 payment", day(13) + 500);
        feed(b, "VM-ZOMATO", "Flat 50% off on your next order! Use code FEAST50. Order now", day(13));
        feed(b, "VM-AMAZON", "Flat 20% off today only. Shop now https://amzn.in/x", day(14) - 1000);
        feed(b, "+919876543210", "Congratulations! You have won Rs 25,00,000 in KBC lottery. Call 9876543210 now to claim", day(13));
        feed(b, "VM-HDFCBK", "123456 is the OTP for txn. Do not share OTP", day(13));
        return b;
    }

    @Test
    public void totalsSeparateTheMoneyYouHoldFromCardSpends() {
        LedgerBook.Totals t = month().totals(day(1), NOW, null);
        assertEquals(85000 + 500 + 300 + 312 + 100, t.credited, 0.001);
        assertEquals(5, t.credits);
        assertEquals(1, t.refundCount);
        assertEquals(100, t.refundTotal, 0.001);
        assertEquals(120 + 2000 + 5000, t.debited, 0.001);
        assertEquals(1200, t.cardSpent, 0.001);
        assertEquals(5000, t.cardPaid, 0.001);
    }

    @Test
    public void totalsPerBank() {
        LedgerBook b = month();
        LedgerBook.Selector sbi = new LedgerBook.Selector();
        sbi.bank = "SBI";
        LedgerBook.Totals t = b.totals(day(1), NOW, sbi);
        assertEquals(2120, t.debited, 0.001);
        assertEquals(0, t.credited, 0.001);
    }

    @Test
    public void whoPaidMeLeavesOutRefundsInterestAndCardPayments() {
        Map<String, Double> payers = month().payers(day(1), NOW, null);
        assertEquals(800.0, payers.get("Ravi Kumar"), 0.001);
        assertEquals(1, payers.size() - 1);
        assertTrue(payers.containsKey("Acme Technologies"));
        assertFalse(payers.containsKey(""));
    }

    @Test
    public void salaryIsOnlyWhatTheMessageSaysIsSalary() {
        LedgerBook b = month();
        Parsed s = b.salary(day(1), NOW);
        assertNotNull(s);
        assertEquals(85000, s.amount, 0.001);
        assertEquals("Acme Technologies", s.party);
        LedgerBook none = new LedgerBook();
        feed(none, "VM-HDFCBK", "Rs.85,000.00 credited to A/c XX1234 on 01-11-26 by NEFT from ACME TECHNOLOGIES.", day(1));
        assertNull(none.salary(day(1), NOW));
        assertEquals(85000, none.biggestCredit(day(1), NOW).amount, 0.001);
    }

    @Test
    public void countsPerKind() {
        Map<Parsed.Kind, Integer> c = month().counts(day(1), NOW + DAY);
        assertEquals(10, (int) c.get(Parsed.Kind.TRANSACTION));
        assertEquals(2, (int) c.get(Parsed.Kind.PROMOTION));
        assertEquals(1, (int) c.get(Parsed.Kind.SPAM));
        assertEquals(1, (int) c.get(Parsed.Kind.OTP));
    }

    @Test
    public void namingAnAccountByItsLastDigits() {
        LedgerBook b = month();
        b.setName("*|1234", "salary account");
        LedgerBook.AccountView v = view(b, "HDFC", "1234");
        assertEquals("salary account", b.accounts(NOW, TZ).stream().filter(x -> x.account.last4.equals("1234") && x.account.type == Account.Type.BANK).findFirst().get().name);
        LedgerBook.Selector s = new LedgerBook.Selector();
        s.name = "salary";
        assertEquals(1, b.select(b.accounts(NOW, TZ), s).size());
        assertNotNull(v);
    }

    @Test
    public void lastTransactionsAreNewestFirst() {
        List<Parsed> l = month().money(0, Long.MAX_VALUE, Parsed.Dir.NONE, null);
        for (int i = 1; i < l.size(); i++) assertTrue(l.get(i - 1).at >= l.get(i).at);
    }

    @Test
    public void pruneKeepsMoneyLongerThanNoise() {
        LedgerBook b = month();
        int removed = b.prune(NOW + 100 * DAY, 400, 60, 10_000);
        assertTrue(removed > 0);
        assertEquals(0, b.counts(0, Long.MAX_VALUE).get(Parsed.Kind.SPAM).intValue());
        assertEquals(10, b.counts(0, Long.MAX_VALUE).get(Parsed.Kind.TRANSACTION).intValue());
    }

    @Test
    public void twelveMinuteCrossChannelAlertMergesWhileAtmOneMinuteApartStaysTwo() {
        LedgerBook b = new LedgerBook();
        assertEquals(LedgerBook.Added.NEW, feed(b, "VM-HDFCBK",
                "Rs.500.00 debited from HDFC Bank A/c XX1234 on 05-11-26 for SWIGGY.", day(5)));
        assertEquals(LedgerBook.Added.SAME_TRANSACTION, feed(b, "VM-PHONPE",
                "Rs.500.00 paid to Swiggy. Debited from HDFC Bank A/c XX1234", day(5) + 12 * 60_000L));
        // Two genuine ATM withdrawals 1 minute apart with different references stay 2 transactions.
        assertEquals(LedgerBook.Added.NEW, feed(b, "VM-TMBANK",
                "Rs.10,000.00 withdrawn at ATM from A/c XX9012 on 14-09-26 Ref 111111222222.", day(6)));
        assertEquals(LedgerBook.Added.NEW, feed(b, "VM-TMBANK",
                "Rs.10,000.00 withdrawn at ATM from A/c XX9012 on 14-09-26 Ref 111111333333.", day(6) + 60_000L));
        assertEquals(3, b.totals(day(1), NOW, null).debits);
    }
}
