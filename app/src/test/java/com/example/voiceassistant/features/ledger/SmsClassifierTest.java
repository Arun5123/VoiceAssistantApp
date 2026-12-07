package com.example.voiceassistant.features.ledger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Realistic Indian SMS, bank by bank, and the traps that must not become money. */
public class SmsClassifierTest {
    static final long AT = 1_762_300_000_000L;

    static Parsed c(String sender, String body) {
        return SmsClassifier.classify(sender, body, AT);
    }

    /** A completed money message: direction, amount, account (type and last digits). */
    static Parsed money(String sender, String body, Parsed.Dir dir, double amount, Account.Type type, String bank, String last4) {
        Parsed p = c(sender, body);
        assertEquals(body, Parsed.Kind.TRANSACTION, p.kind);
        assertEquals(body, Parsed.Status.DONE, p.status);
        assertEquals(body, dir, p.dir);
        assertEquals(body, amount, p.amount, 0.001);
        assertNotNull(body, p.account);
        assertEquals(body, type, p.account.type);
        if (bank != null) assertEquals(body, bank, p.account.bank);
        if (last4 != null) assertEquals(body, last4, p.account.last4);
        return p;
    }

    static Parsed debit(String sender, String body, double amount, String bank, String last4) {
        return money(sender, body, Parsed.Dir.DEBIT, amount, Account.Type.BANK, bank, last4);
    }

    static Parsed credit(String sender, String body, double amount, String bank, String last4) {
        return money(sender, body, Parsed.Dir.CREDIT, amount, Account.Type.BANK, bank, last4);
    }

    static Parsed notMoney(String sender, String body, Parsed.Kind kind) {
        Parsed p = c(sender, body);
        assertEquals(body + " -> " + p, kind, p.kind);
        assertFalse(body, p.isMoney());
        return p;
    }

    // ------------------------------------------------------------------ HDFC

    @Test
    public void hdfcUpiSent() {
        Parsed p = debit("VM-HDFCBK", "Sent Rs.250.00\nFrom HDFC Bank A/C *1234\nTo SWIGGY\nOn 05/11/26\nRef 430912345678\n"
                + "Not You?\nCall 18002586161/SMS BLOCK UPI to 7308080808", 250, "HDFC", "1234");
        assertEquals(Parsed.Sub.UPI, p.sub);
        assertEquals("Swiggy", p.party);
        assertFalse(p.refHash.isEmpty());
        assertFalse(p.hasBalance());
    }

    @Test
    public void hdfcDebitCardWithBalance() {
        Parsed p = money("AD-HDFCBK", "Rs.1,499.00 spent on HDFC Bank Card x4321 at AMAZON PAY INDIA on 2026-11-05:14:22:10."
                + "Avl bal: Rs.82,501.00. Not you? Call 18002586161", Parsed.Dir.DEBIT, 1499, Account.Type.DEBIT_CARD, "HDFC", "4321");
        assertEquals(82501.0, p.balance, 0.001);
    }

    @Test
    public void hdfcNeftSalaryWithBalance() {
        Parsed p = credit("VM-HDFCBK", "Update! INR 85,000.00 deposited in HDFC Bank A/c XX1234 on 01-NOV-26 for NEFT Cr-HDFC0001234-ACME TECHNOLOGIES-SALARY NOV-HDFCN12345678."
                + "Avl bal INR 1,02,000.50. Cheque deposits in A/C are subject to clearing", 85000, "HDFC", "1234");
        assertEquals(Parsed.Sub.SALARY, p.sub);
        assertEquals("Acme Technologies", p.party);
        assertEquals(102000.5, p.balance, 0.001);
    }

    @Test
    public void hdfcNeftWithoutTheWordSalaryIsNotCalledSalary() {
        Parsed p = credit("VM-HDFCBK", "Rs.85,000.00 credited to A/c XX1234 on 01-11-26 by NEFT from ACME TECHNOLOGIES. Avl bal Rs 1,02,000 -HDFC Bank", 85000, "HDFC", "1234");
        assertEquals(Parsed.Sub.TRANSFER, p.sub);
        assertEquals("Acme Technologies", p.party);
    }

    @Test
    public void hdfcUpiCredit() {
        Parsed p = credit("VK-HDFCBK", "Rs. 500.00 credited to a/c XXXXXX1234 on 12-11-26 by VPA ravi.kumar@oksbi (UPI Ref No 431234567890)", 500, "HDFC", "1234");
        assertEquals(Parsed.Sub.UPI, p.sub);
        assertEquals("Ravi Kumar", p.party);
    }

    @Test
    public void hdfcCreditCardSpendHasNoBalance() {
        Parsed p = money("AX-HDFCBK", "Rs.1,200.00 spent on your HDFC Bank Credit Card ending 1234 at AMAZON on 12-11-26. Avl Limit Rs 88,800",
                Parsed.Dir.DEBIT, 1200, Account.Type.CREDIT_CARD, "HDFC", "1234");
        assertEquals(Parsed.Sub.CARD_SPEND, p.sub);
        assertFalse("a limit is never a balance", p.hasBalance());
        assertEquals(88800, p.limit, 0.001);
    }

    @Test
    public void hdfcCardBillPaymentReceivedOnTheCard() {
        Parsed p = money("VM-HDFCBK", "Payment of Rs.5000.00 has been received towards your HDFC Bank Credit Card ending 1234 on 12/11/26",
                Parsed.Dir.CREDIT, 5000, Account.Type.CREDIT_CARD, "HDFC", "1234");
        assertEquals(Parsed.Sub.CARD_PAYMENT, p.sub);
    }

    @Test
    public void bankSideOfACardBillPaymentIsOneDebitFromTheAccount() {
        Parsed p = debit("VM-HDFCBK", "Rs.5000.00 debited from a/c **1234 on 12-11-26 towards HDFC CREDIT CARD XX9999 payment. Avl bal Rs 20,000", 5000, "HDFC", "1234");
        assertEquals(Parsed.Sub.CARD_PAYMENT, p.sub);
        assertEquals(20000, p.balance, 0.001);
    }

    @Test
    public void hdfcBalanceEnquiry() {
        Parsed p = notMoney("VM-HDFCBK", "Your A/c XX1234 balance is Rs 23,400.50 as on 12-NOV-26. -HDFC Bank", Parsed.Kind.BALANCE);
        assertEquals(23400.5, p.balance, 0.001);
        assertEquals("1234", p.account.last4);
    }

    @Test
    public void hdfcEmiDebit() {
        Parsed p = debit("VM-HDFCBK", "Rs.5,250.00 debited from A/c XX1234 on 05-11-26 towards EMI for Loan A/c LN123456. Avl Bal Rs 20,000", 5250, "HDFC", "1234");
        assertEquals(Parsed.Sub.EMI, p.sub);
    }

    // ------------------------------------------------------------------ SBI

    @Test
    public void sbiUpiBareAmount() {
        Parsed p = debit("AX-SBIUPI", "Dear UPI user A/C X1234 debited by 120.0 on date 12Nov26 trf to RAVI KUMAR Refno 431234567890. If not u? call 1800111109 for other services-18001234-SBI",
                120, "SBI", "1234");
        assertEquals("Ravi Kumar", p.party);
        assertEquals(Parsed.Sub.UPI.equals(p.sub) || Parsed.Sub.TRANSFER.equals(p.sub), true);
    }

    @Test
    public void sbiCreditWithAvailBal() {
        Parsed p = credit("VM-SBIINB", "Your A/C XXXXXXXX1234 has been credited with INR 25,000.00 on 05/11/26. Total Avail.Bal INR 40,100.50. -SBI", 25000, "SBI", "1234");
        assertEquals(40100.5, p.balance, 0.001);
    }

    @Test
    public void sbiAtmWithdrawal() {
        Parsed p = debit("VM-SBIINB", "Rs.2000 withdrawn at SBI ATM S1NW000123 from A/c X1234 on 12Nov26 Txn.No 1234. Avl Bal Rs 8,000.00", 2000, "SBI", "1234");
        assertEquals(Parsed.Sub.ATM, p.sub);
        assertEquals("ATM", p.party);
        assertEquals(8000, p.balance, 0.001);
    }

    @Test
    public void sbiCardSpendWithLinkIsStillAMoneyMessage() {
        Parsed p = money("VM-SBICRD", "Rs.1,250.00 spent on your SBI Credit Card ending 4567 at BIGBASKET on 12/11/26. Trxn. not done by you? Report at https://sbicard.com/Dispute",
                Parsed.Dir.DEBIT, 1250, Account.Type.CREDIT_CARD, "SBI", "4567");
        assertEquals("Bigbasket", p.party);
    }

    @Test
    public void sbiBalanceMessage() {
        Parsed p = notMoney("VM-SBIINB", "Your A/c X1234 balance is Rs 8,000.00 as on 12-Nov-26 -SBI", Parsed.Kind.BALANCE);
        assertEquals(8000, p.balance, 0.001);
    }

    @Test
    public void sbiDebitCardDeclinedIsNotMoney() {
        Parsed p = notMoney("VM-SBIINB", "Transaction of Rs.1,200.00 on your SBI Debit Card X1234 at AMAZON has been declined due to insufficient balance.", Parsed.Kind.OTHER);
        assertEquals(Parsed.Status.FAILED, p.status);
    }

    // ------------------------------------------------------------------ ICICI

    @Test
    public void iciciThreeDigitAccount() {
        Parsed p = debit("JD-ICICIT", "ICICI Bank Acct XX123 debited for Rs 500.00 on 12-Nov-26; ZOMATO credited. UPI:431234567890. Call 18002662 for dispute. SMS BLOCK 123 to 9215676766.",
                500, "ICICI", "123");
        assertEquals("Zomato", p.party);
        assertEquals(Parsed.Sub.UPI, p.sub);
    }

    @Test
    public void iciciUpiCredit() {
        Parsed p = credit("JD-ICICIT", "Dear Customer, Acct XX123 is credited with Rs 10,000.00 on 12-Nov-26 from RAVI KUMAR. UPI:431234567890-ICICI Bank.", 10000, "ICICI", "123");
        assertEquals("Ravi Kumar", p.party);
    }

    @Test
    public void iciciCardSpendWithAvailableLimit() {
        Parsed p = money("JD-ICICIB", "Rs 3,500.00 spent on ICICI Bank Card XX4321 on 12-Nov-26 at AMAZON. Avl Lmt: Rs 96,500.00. To dispute call 18002662",
                Parsed.Dir.DEBIT, 3500, Account.Type.CREDIT_CARD, "ICICI", "4321");
        assertFalse(p.hasBalance());
        assertEquals(96500, p.limit, 0.001);
    }

    // ------------------------------------------------------------------ Axis, Kotak

    @Test
    public void axisUpiDebit() {
        Parsed p = debit("AX-AXISBK", "Debit INR 500.00 A/c no. XX1234 12-11-26 10:10:10 UPI/P2M/431234567890/ZOMATO SMS BLOCKUPI Cust ID to 919951860002 if not you - Axis Bank",
                500, "Axis", "1234");
        assertEquals("Zomato", p.party);
    }

    @Test
    public void axisCredit() {
        Parsed p = credit("AX-AXISBK", "INR 5000.00 credited to A/c no. XX1234 on 12-11-26 10:10:10 IST. Info- UPI/P2A/431234567890/RAVI KUMAR. Avl bal INR 25,000.00 - Axis Bank",
                5000, "Axis", "1234");
        assertEquals("Ravi Kumar", p.party);
        assertEquals(25000, p.balance, 0.001);
    }

    @Test
    public void axisCardSpend() {
        Parsed p = money("AX-AXISBK", "Spent INR 1,200 Axis Bank Card no. XX9876 12-11-26 10:10:10 IST SWIGGY Avl Limit INR 48,800 SMS BLOCK 9876 to 919951860002 -Axis Bank",
                Parsed.Dir.DEBIT, 1200, Account.Type.CREDIT_CARD, "Axis", "9876");
        assertFalse(p.hasBalance());
    }

    @Test
    public void kotakUpiSentAndReceived() {
        Parsed p = debit("VM-KOTAKB", "Sent Rs.500.00 from Kotak Bank AC X1234 to ravi@okaxis on 12-11-26.UPI Ref 431234567890. Not you? Call 1800 209 9955", 500, "Kotak", "1234");
        assertEquals("Ravi", p.party);
        credit("VM-KOTAKB", "Received Rs.2,000.00 in your Kotak Bank AC X1234 from ravi@ybl on 12-11-26.UPI Ref:431234567890.", 2000, "Kotak", "1234");
    }

    // ------------------------------------------------------------------ IOB, Indian Bank, Canara, others

    @Test
    public void iobDebitWithCrBalance() {
        Parsed p = debit("AD-IOBCHN", "Your a/c no. XXXXXXX1234 is debited with Rs.500.00 on 12-NOV-26 and credited to a/c no. XXXXXX5678 (UPI Ref no 431234567890). Balance: Rs.1,500.00 Cr",
                500, "IOB", "1234");
        assertEquals(1500, p.balance, 0.001);
    }

    @Test
    public void indianBank() {
        Parsed p = debit("VM-INDBNK", "A/c *1234 debited Rs. 1,000.00 on 12/11/26 to RAVI KUMAR. UPI:431234567890. Bal: Rs 9,000.00", 1000, "Indian Bank", "1234");
        assertEquals(9000, p.balance, 0.001);
    }

    @Test
    public void canaraDebitAndCredit() {
        Parsed d = debit("AD-CANBNK", "An amount of INR 1,000.00 has been DEBITED to your account XXX1234 on 12/11/2026. Total Avail.bal INR 5,000.00. - Canara Bank", 1000, "Canara", "1234");
        assertEquals(5000, d.balance, 0.001);
        Parsed k = credit("AD-CANBNK", "An amount of INR 7,500.00 has been CREDITED to your account XXX1234 on 12/11/2026. Total Avail.bal INR 12,500.00. - Canara Bank", 7500, "Canara", "1234");
        assertEquals(12500, k.balance, 0.001);
    }

    @Test
    public void paytmWalletSpendAndTopUp() {
        Parsed p = money("VM-PAYTMB", "Rs.100 paid to Chai Shop from Paytm Wallet. Updated balance Rs.400.00. Txn ID 123456789.", Parsed.Dir.DEBIT, 100, Account.Type.WALLET, "Paytm", "");
        assertEquals(400, p.balance, 0.001);
        Parsed t = money("VM-PAYTMB", "Rs 500 added to your Paytm Wallet. Updated balance Rs 900.", Parsed.Dir.CREDIT, 500, Account.Type.WALLET, "Paytm", "");
        assertEquals(900, t.balance, 0.001);
    }

    @Test
    public void paytmPaymentsBankAccount() {
        Parsed p = credit("VM-PAYTMB", "Received Rs.300 in your Paytm Payments Bank a/c XX1234 from Ravi. Balance Rs.1,300", 300, "Paytm", "1234");
        assertEquals(1300, p.balance, 0.001);
    }

    @Test
    public void unionAndPnbAndBarodaFormats() {
        debit("VM-UBOI", "A/c XX1234 Debited for Rs:850.00 on 12-11-2026 18:21:05 by Mob Bk ref no 431234567890. Avl Bal Rs:6,150.00", 850, "Union Bank", "1234");
        credit("VM-BOBSMS", "Rs.2500.00 Credited to your A/c XX1234 on 12-11-26 thru UPI/431234567890. Total Bal: Rs.14,000.00 CR", 2500, "Bank of Baroda", "1234");
        debit("AD-PNBSMS", "A/c XX1234 debited INR 400.00 Dt 12-11-26 10:10 Bal INR 3,600.00 CR. Not you? Call 18001802222", 400, "PNB", "1234");
    }

    // ------------------------------------------------------------------ traps

    @Test
    public void promotionalLoanIsNeverACredit() {
        notMoney("VM-HDFCBK-P", "Dear Customer, you have a pre-approved personal loan of Rs.5,00,000. Apply now at https://hdfcbk.io/x T&C apply", Parsed.Kind.PROMOTION);
        notMoney("AX-ICICIB-P", "Pre-approved loan of Rs 5,00,000 credited to your account instantly! Apply now", Parsed.Kind.PROMOTION);
        notMoney("VM-HDFCBK", "Get Rs.5,00,000 credited to your account in 2 minutes. Instant personal loan, no documents. Click hdfcbk.io/loan", Parsed.Kind.PROMOTION);
        Parsed spam = c("JD-LOANSB", "Get Rs.5,00,000 credited to your account in 2 mins. Instant loan with no documents needed. Click bit.ly/xx");
        assertEquals(Parsed.Kind.SPAM, spam.kind);
    }

    @Test
    public void cashbackAndOfferTextsAreNotMoney() {
        notMoney("VM-HDFCBK", "Spend Rs 5000 on your HDFC Bank Credit Card and get Rs 500 cashback. T&C apply", Parsed.Kind.PROMOTION);
        notMoney("AX-PAYTMB", "Now get Rs 100 credited to your wallet on your first UPI transaction! Use code FIRST100. T&C", Parsed.Kind.PROMOTION);
    }

    @Test
    public void failedPaymentsAreNotMoney() {
        Parsed a = notMoney("VM-HDFCBK", "UPI txn of Rs.500.00 failed on HDFC Bank a/c XX1234. If debited, amount will be reversed in 3-5 working days.", Parsed.Kind.OTHER);
        assertEquals(Parsed.Status.FAILED, a.status);
        Parsed b = notMoney("VM-SBIINB", "Your UPI payment of Rs 500 to Zomato failed. Amount debited if any will be refunded within 5 working days.", Parsed.Kind.OTHER);
        assertEquals(Parsed.Status.FAILED, b.status);
        Parsed d = notMoney("AX-AXISBK", "Your transaction of INR 2,000.00 on Axis Bank Card no. XX9876 was declined. Reason: insufficient funds", Parsed.Kind.OTHER);
        assertEquals(Parsed.Status.FAILED, d.status);
    }

    @Test
    public void aReversalThatSaysMoneyCameBackIsAnOffsettingCredit() {
        Parsed p = money("VM-HDFCBK", "Your UPI txn of Rs 500 was reversed. Rs 500.00 credited back to A/c XX1234 on 12-11-26. Avl bal Rs 5,000", Parsed.Dir.CREDIT, 500, Account.Type.BANK, "HDFC", "1234");
        assertEquals(Parsed.Sub.REFUND, p.sub);
        Parsed q = money("VM-HDFCBK", "UPI txn failed. Rs 500 debited has been reversed to your a/c XX1234.", Parsed.Dir.CREDIT, 500, Account.Type.BANK, "HDFC", "1234");
        assertEquals(Parsed.Sub.REFUND, q.sub);
    }

    @Test
    public void aBareReversalNoticeMovesNoMoneyInTheBook() {
        Parsed p = notMoney("VM-HDFCBK", "Your transaction of Rs.500.00 at AMAZON on card XX4321 has been reversed.", Parsed.Kind.OTHER);
        assertEquals(Parsed.Status.REVERSED, p.status);
    }

    @Test
    public void refundCreditedToCardIsACredit() {
        Parsed p = money("VM-HDFCBK", "Refund of Rs.1,299.00 from AMAZON has been credited to your HDFC Bank Card ending 4321 on 06-11-26.", Parsed.Dir.CREDIT, 1299,
                Account.Type.CARD, "HDFC", "4321");
        assertEquals(Parsed.Sub.REFUND, p.sub);
    }

    @Test
    public void promisedRefundHasNotMovedYet() {
        Parsed p = notMoney("AX-AMAZON", "Refund of Rs 1,299 initiated for your Amazon order. It will be credited to your original payment method in 5-7 business days.", Parsed.Kind.OTHER);
        assertEquals(Parsed.Status.FUTURE, p.status);
    }

    @Test
    public void futureDebitsAreNotDebitsYet() {
        Parsed a = notMoney("VM-HDFCBK", "Rs.2,000.00 will be debited from your a/c XX1234 on 05-12-26 towards EMI (auto-debit)", Parsed.Kind.BILL);
        assertEquals(Parsed.Status.FUTURE, a.status);
        Parsed b = notMoney("AX-HDFCBK", "Your Netflix subscription of Rs 649 will be auto-debited on 15-Nov from your card ending 1234.", Parsed.Kind.OTHER);
        assertEquals(Parsed.Status.FUTURE, b.status);
        notMoney("VM-SBIINB", "Mandate created for Netflix Rs 649 monthly on A/c X1234. Auto-pay starts 15-Nov-26.", Parsed.Kind.OTHER);
    }

    @Test
    public void paymentRequestsAreNotMoney() {
        Parsed p = notMoney("VM-PAYTMB", "Ravi Kumar has requested Rs 500 from you on UPI. Open your UPI app to approve. Never enter your PIN to receive money.", Parsed.Kind.OTHER);
        assertEquals(Parsed.Status.REQUEST, p.status);
    }

    @Test
    public void otpThatMentionsAnAmountIsAnOtp() {
        notMoney("VM-HDFCBK", "123456 is the OTP for txn of INR 1,200.00 at AMAZON on HDFC Bank Card ending 1234. Valid for 10 mins. Do not share OTP with anyone.", Parsed.Kind.OTP);
        notMoney("JD-ICICIB", "OTP is 482910 for transaction of INR 2,499.00 at FLIPKART on ICICI Bank Card XX4321. Valid for 5 mins. Do not share with anyone.", Parsed.Kind.OTP);
        notMoney("AX-AXISBK", "Use OTP 774411 to approve payment of Rs 500 to ZOMATO. Never share your OTP.", Parsed.Kind.OTP);
        notMoney("AZ-AMAZON", "Your Amazon delivery OTP is 4821. Share it with the delivery agent only.", Parsed.Kind.OTP);
    }

    @Test
    public void aRealDebitThatSaysNeverShareYourOtpIsStillADebit() {
        debit("VM-HDFCBK", "Rs.700.00 debited from HDFC Bank A/c XX1234 on 12-11-26 to VPA ravi@ybl. Never share your OTP/PIN with anyone. Avl bal Rs 5,000", 700, "HDFC", "1234");
    }

    @Test
    public void foreignCurrencyIsFlaggedNotInvented() {
        Parsed p = c("VM-HDFCBK", "Spent USD 40.00 on HDFC Bank Credit Card ending 1234 at NETFLIX on 12-11-26");
        assertEquals(Parsed.Kind.TRANSACTION, p.kind);
        assertTrue(p.unknownAmount);
        assertEquals(0, p.amount, 0.0);
    }

    @Test
    public void lowBalanceWarningIsNotABalance() {
        Parsed p = c("VM-HDFCBK", "Your A/c XX1234 balance is below Rs 1000. Maintain min bal to avoid charges.");
        assertEquals(Parsed.Kind.OTHER, p.kind);
        assertFalse(p.hasBalance());
    }

    @Test
    public void feesInterestAndDeposits() {
        assertEquals(Parsed.Sub.FEE, debit("VM-HDFCBK", "Rs.17.70 debited from A/c XX1234 on 12-11-26 towards SMS alert charges (GST incl). Avl bal Rs 5,000.", 17.7, "HDFC", "1234").sub);
        assertEquals(Parsed.Sub.INTEREST, credit("VM-SBIINB", "Interest of Rs.312.00 credited to your A/c XX1234 on 30-09-26. Avl Bal Rs.45,000.", 312, "SBI", "1234").sub);
        assertEquals(Parsed.Sub.DEPOSIT, credit("VM-HDFCBK", "Rs.10,000.00 deposited at CDM in A/c XX1234 on 12-11-26. Avl Bal Rs 20,000", 10000, "HDFC", "1234").sub);
    }

    // ------------------------------------------------------------------ other kinds

    @Test
    public void billsAndDueReminders() {
        Parsed a = notMoney("VM-HDFCBK", "Your HDFC Bank Credit Card ending 1234 statement is generated. Total Amount Due Rs.12,345.00, Minimum Amount Due Rs.617.00, Due Date 05-DEC-26.", Parsed.Kind.BILL);
        assertEquals(12345, a.amount, 0.001);
        Parsed b = notMoney("TNEBCL", "Your TNEB electricity bill of Rs.1,240.00 for consumer no 1234 is due on 20-Nov-26. Pay online to avoid disconnection.", Parsed.Kind.BILL);
        assertEquals(1240, b.amount, 0.001);
        assertEquals("electricity", b.note);
        notMoney("AX-AIRTEL", "Dear customer, your Airtel postpaid bill of Rs.599 is due on 15-Nov. Pay now via Airtel Thanks app", Parsed.Kind.BILL);
        notMoney("VM-LICIND", "LIC premium of Rs 5,000 due on 28-11-26 for policy 123456789. Pay online to avoid lapse.", Parsed.Kind.BILL);
    }

    @Test
    public void reminderThatSaysIgnoreIfAlreadyPaidIsNotADebit() {
        Parsed p = c("VM-HDFCBK", "Reminder: Rs 3,200 is due on your HDFC Bank Credit Card XX1234 by 05-Dec-26. Please ignore if already paid.");
        assertEquals(Parsed.Kind.BILL, p.kind);
    }

    @Test
    public void deliveries() {
        notMoney("AZ-AMAZON", "Your Amazon order of Boat Rockerz has been shipped. Track at https://amzn.in/abc", Parsed.Kind.DELIVERY);
        notMoney("VK-BLUDRT", "Your shipment AWB 123456789 is out for delivery today.", Parsed.Kind.DELIVERY);
    }

    @Test
    public void promotions() {
        notMoney("VM-ZOMATO", "Flat 50% off on your next order! Use code FEAST50. Order now", Parsed.Kind.PROMOTION);
        notMoney("AD-AIRTEL-P", "Recharge with Rs 299 and get 1.5GB/day for 28 days", Parsed.Kind.PROMOTION);
        notMoney("JK-MYNTRA", "End of Reason Sale: up to 70% off. Shop now", Parsed.Kind.PROMOTION);
    }

    @Test
    public void spamAndScams() {
        notMoney("+919876543210", "Congratulations! You have won Rs 25,00,000 in KBC lottery. Call 9876543210 now to claim", Parsed.Kind.SPAM);
        notMoney("AX-SBIKYC", "Your SBI account will be blocked today. Update KYC immediately: http://bit.ly/sbi-kyc", Parsed.Kind.SPAM);
        notMoney("+919123456789", "Dear user Rs 5000 credited to your a/c XX1234 by mistake. Please return to 9123456789", Parsed.Kind.SPAM);
        notMoney("VK-WINBIG", "Play teen patti and win real cash daily. Download now", Parsed.Kind.SPAM);
        notMoney("+918888888888", "Earn Rs 5000 per day work from home part time job join our telegram group", Parsed.Kind.SPAM);
    }

    @Test
    public void realKycNoticeFromTheBankIsNotSpam() {
        Parsed p = c("VM-HDFCBK", "Dear Customer, your KYC is due for update. Please visit your nearest branch with ID proof. -HDFC Bank");
        assertEquals(Parsed.Kind.OTHER, p.kind);
    }

    @Test
    public void personalMessagesStayPersonalAndKeepNothing() {
        Parsed p = c("+919876543210", "Hi da, reach home? I will transfer 500 rupees tonight");
        assertEquals(Parsed.Kind.PERSONAL, p.kind);
        assertEquals("", p.snippet);
        assertEquals("", p.sender);
    }

    @Test
    public void personalMessageThatLooksLikeABankMessageIsNotMoney() {
        Parsed p = c("+919876543210", "Rs 500 debited from your A/c XX1234");
        assertFalse(p.isMoney());
    }

    // ------------------------------------------------------------------ more formats

    @Test
    public void moreRealFormats() {
        assertEquals(Parsed.Sub.ATM, debit("VM-SBIINB", "Cash Wdl of Rs 2,000.00 from A/c XX1234 at ATM on 12-11-26. Avl Bal Rs 8,000", 2000, "SBI", "1234").sub);
        Parsed dc = money("JD-ICICIB", "Dear Customer, You have made a Debit Card transaction of Rs. 1,250.00 on 12-Nov-26 at AMAZON using Card XX4321. Avl Bal: Rs 5,000.00",
                Parsed.Dir.DEBIT, 1250, Account.Type.DEBIT_CARD, "ICICI", "4321");
        assertEquals(5000, dc.balance, 0.001);
        debit("VM-HDFCBK", "IMPS: Rs 5000 sent from A/c XX1234 to Beneficiary RAVI KUMAR (Ref 123456789012). Avl bal Rs 9,000", 5000, "HDFC", "1234");
        Parsed nach = debit("VM-HDFCBK", "Dear Customer, Rs.2,000.00 is debited from your a/c XX1234 for NACH debit towards LIC premium. Avl Bal Rs 18,000", 2000, "HDFC", "1234");
        assertEquals(Parsed.Sub.EMI, nach.sub);
        assertEquals("", nach.party);
        credit("ICICI", "ICICI Bank: Your a/c XX123 is credited with Rs 25000 on 05-Nov-26 via NEFT-SALARY NOV. Avl bal Rs 32,000", 25000, "ICICI", "123");
        debit("AD-IDFCFB", "Rs 1,200 debited from IDFC FIRST Bank a/c X1234 on 12/11/26 to UPI/ravi@ybl/431234567890. Bal Rs 9,000", 1200, "IDFC First", "1234");
        Parsed lite = money("VM-PAYTMB", "Paid Rs.50 via UPI Lite to Tea Stall. Lite balance Rs.450.", Parsed.Dir.DEBIT, 50, Account.Type.WALLET, "UPI Lite", "");
        assertEquals(450, lite.balance, 0.001);
        Parsed app = credit("TX-PHONPE", "Received Rs 600 from Ravi on PhonePe. UPI Ref 431234567891. Bank: HDFC XX1234", 600, "HDFC", "1234");
        assertEquals("Ravi", app.party);
        debit("VM-HDFCBK", "Money Transfer: Rs 700 to Ravi Kumar via NEFT is successful. Ref 123456789.", 700, "HDFC", "");
        money("AD-SBICRD", "Rs 4,999 spent on SBI Card XX4567 at CROMA on 12-11-26. Trxn Limit Rs 50,000", Parsed.Dir.DEBIT, 4999, Account.Type.CREDIT_CARD, "SBI", "4567");
    }

    @Test
    public void remindersAndStatementsAreNeverDebits() {
        notMoney("VM-HDFCBK", "Reminder: your HDFC Bank Credit Card payment of Rs 3,200 is due on 05-Dec. Pay via UPI to avoid late fee.", Parsed.Kind.BILL);
        notMoney("VM-ICICIB", "Your EMI of Rs 5,250 is overdue. Pay now to avoid late charges.", Parsed.Kind.BILL);
        notMoney("AX-AXISBK", "Your Axis Bank Credit Card ending 9876 statement of Rs 14,000 is generated. Pay by 02-Dec to avoid late fee.", Parsed.Kind.BILL);
        notMoney("VM-HDFCBK", "HDFC Bank: Rs 3,000 EMI for your loan a/c XX5678 will be debited from your a/c XX1234 on 05-Dec. Maintain sufficient balance.", Parsed.Kind.BILL);
        notMoney("VM-JIOPAY", "Recharge of Rs 299 is successful for 9876543210. Validity till 12-Dec-26.", Parsed.Kind.BILL);
    }

    @Test
    public void bankSaysCreditedByMistakeAndReturnIsBait() {
        notMoney("VK-BANKIN", "Dear customer, Rs 25,000 credited by mistake to your account. Kindly return by transfer to 9876543210 to avoid action.", Parsed.Kind.SPAM);
    }

    @Test
    public void shopMessagesWithRupeesAreNotMoneyInTheBook() {
        notMoney("SWIGGY", "Your order of Rs 450 has been placed. Arriving in 30 mins.", Parsed.Kind.DELIVERY);
        notMoney("JK-ZUDIO", "Your payment of Rs 1,599 for order ZU12345 is received. Thank you for shopping.", Parsed.Kind.OTHER);
        notMoney("AX-MYGATE", "Rs 4,000 won in contest! Claim your reward now: https://x.top/claim", Parsed.Kind.SPAM);
    }

    // ------------------------------------------------------------------ privacy and ids

    @Test
    public void sanitizeMasksLongDigitRuns() {
        assertEquals("Call XXXX3210 or XXXX7890 for Rs 1,50,000 offer", SmsClassifier.sanitize("Call 9876543210 or 123456787890 for Rs 1,50,000 offer", 100));
        assertEquals("OTP 1234 stays short", SmsClassifier.sanitize("OTP 1234 stays short", 100));
    }

    @Test
    public void onlyLastFourDigitsAreKept() {
        assertEquals("1234", new Account(Account.Type.BANK, "SBI", "123456789012345678901234").last4);
        Parsed p = c("VM-SBIINB", "Dear Customer, Your A/C 12345678901 has been credited with Rs 100.00 on 12/11/26. Avl Bal Rs 500.00");
        assertEquals("8901", p.account.last4 + "");
        assertEquals("12345678901".substring(7), p.account.last4);
    }

    @Test
    public void everyKindOfMessageIsClassifiedWithoutThrowing() {
        for (String s : new String[]{"", "   ", "hello", "Rs", "Rs. credited", "debited", "A/c", "OTP", "balance", "Avl bal", "₹", "credited Rs", "Rs 5 Rs 6 Rs 7"}) {
            assertNotNull(SmsClassifier.classify("VM-HDFCBK", s, AT));
            assertNotNull(SmsClassifier.classify("+919876543210", s, AT));
            assertNotNull(SmsClassifier.classify(null, s, AT));
        }
        assertNotNull(SmsClassifier.classify("VM-HDFCBK", null, AT));
    }

    @Test
    public void kotakDisputeAndInterBankSenderKeepOwnBankAndRealParty() {
        Parsed p = debit("VM-KOTAKB", "Transaction of Rs.2,890.00 on Kotak Bank AC X5678 on 01-10-26. Ref 430912345678. Not you? Call 18002099955 for dispute",
                2890, "Kotak", "5678");
        assertFalse("Dispute must not be parsed as payee: " + p.party, "Dispute".equalsIgnoreCase(p.party));

        Parsed cr = credit("VM-TMBANK", "Your A/c XX9012 is credited with Rs.2,829.00 on 09-10-26 from HDFC Bank A/c XX1234. Avl bal Rs 44,684.37.",
                2829, "TMB", "9012");
        assertEquals("TMB", cr.account.bank);
        assertEquals("9012", cr.account.last4);
    }

    @Test
    public void dltHeaderVariantsHashToSameIdAndEmiSplitsPrincipalInterest() {
        String body = "Sent Rs.250.00 from HDFC Bank A/c XX1234 to SWIGGY Ref 430912345678";
        Parsed a = SmsClassifier.classify("VM-HDFCBK", body, AT);
        Parsed b = SmsClassifier.classify("AD-HDFCBK-S", body, AT + 1000);
        assertEquals(a.id, b.id);

        Parsed emi = debit("VM-HDFCBK", "Rs.15,000.00 debited from A/c XX1234 towards Loan EMI (Principal Rs.11,200.00, Interest Rs.3,800.00) on 05-11-26.",
                15000, "HDFC", "1234");
        assertEquals(Parsed.Sub.EMI, emi.sub);
        assertEquals(11200, emi.emiPrincipal, 0.001);
        assertEquals(3800, emi.emiInterest, 0.001);
    }
}
