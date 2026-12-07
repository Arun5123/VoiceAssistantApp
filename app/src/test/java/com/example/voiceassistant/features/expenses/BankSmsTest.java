package com.example.voiceassistant.features.expenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Real-looking Indian bank SMS: what counts as spending, how much, to whom, and which category. */
public class BankSmsTest {
    private static final long AT = 1_762_300_000_000L;

    private static Txn parse(String sender, String body) {
        return BankSms.parse(sender, body, AT);
    }

    private static void debit(String sender, String body, double amount, String merchant, String category, String bank) {
        Txn t = parse(sender, body);
        assertNotNull("expected a debit: " + body, t);
        assertEquals(body, Txn.Kind.DEBIT, t.kind);
        assertEquals(body, amount, t.amount, 0.001);
        if (merchant != null) assertEquals(body, merchant, t.merchant);
        assertEquals(body, category, t.category);
        if (bank != null) assertEquals(body, bank, t.bank);
    }

    private static void ignored(String sender, String body) {
        assertNull("should be ignored: " + body, parse(sender, body));
    }

    // ------------------------------------------------------------------ HDFC

    @Test
    public void hdfcUpiSent() {
        debit("VM-HDFCBK", "Sent Rs.250.00\nFrom HDFC Bank A/C *1234\nTo SWIGGY\nOn 05/11/26\nRef 430912345678\n"
                + "Not You?\nCall 18002586161/SMS BLOCK UPI to 7308080808", 250, "Swiggy", SpendCategories.FOOD, "HDFC");
    }

    @Test
    public void hdfcCardSpent() {
        debit("AD-HDFCBK", "Rs.1,499.00 spent on HDFC Bank Card x4321 at AMAZON PAY INDIA on 2026-11-05:14:22:10."
                + "Avl bal: Rs.82,501.00. Not you? Call 18002586161", 1499, null, SpendCategories.SHOPPING, "HDFC");
    }

    @Test
    public void hdfcRefundCountsNegative() {
        Txn t = parse("VM-HDFCBK", "Refund of Rs.1,299.00 from AMAZON has been credited to your HDFC Bank Card ending 4321 on 06-11-26.");
        assertNotNull(t);
        assertEquals(Txn.Kind.REFUND, t.kind);
        assertEquals(-1299, t.signed(), 0.001);
        assertEquals("Amazon", t.merchant);
        assertEquals(SpendCategories.SHOPPING, t.category);
    }

    @Test
    public void hdfcSalaryCreditIgnored() {
        ignored("VM-HDFCBK", "Rs.85,000.00 credited to A/c XX1234 on 01-11-26 by NEFT from ACME TECHNOLOGIES. Avl bal Rs 1,02,000 -HDFC Bank");
    }

    @Test
    public void hdfcOtpIgnored() {
        ignored("VM-HDFCBK", "123456 is the OTP for your transaction of Rs.2,500 at FLIPKART on HDFC Bank card 4321. "
                + "Valid for 5 mins. Do not share it with anyone.");
    }

    @Test
    public void hdfcDeclinedIgnored() {
        ignored("VM-HDFCBK", "Your transaction of Rs.500 at ZOMATO on HDFC Bank Card x4321 has been declined due to insufficient balance.");
    }

    @Test
    public void cardBillPaymentIsNotSpending() {
        ignored("VM-HDFCBK", "Payment of Rs.18,240.00 received towards your HDFC Bank Credit Card ending 4321. Thank you.");
        ignored("VM-HDFCBK", "Rs.18,240.00 debited from A/c XX1234 towards HDFC Bank Credit Card XX4321 on 10-11-26.");
    }

    @Test
    public void cardStatementIsNotSpending() {
        ignored("AD-HDFCBK", "Statement for HDFC Bank Credit Card ending 4321: Total Amt Due Rs.18,240.00, Min Amt Due Rs.912.00. Pay by 13-11-2026.");
    }

    // ------------------------------------------------------------------ ICICI

    @Test
    public void iciciUpiDebited() {
        debit("JM-ICICIB", "ICICI Bank Acct XX123 debited for Rs 540.00 on 05-Nov-26; ZOMATO credited. UPI:431234567890. "
                + "Call 18002662 for dispute. SMS BLOCK 123 to 9215676766.", 540, "Zomato", SpendCategories.FOOD, "ICICI");
    }

    @Test
    public void iciciCardFuel() {
        debit("JM-ICICIB", "INR 2,350.00 spent using ICICI Bank Card XX9876 on 05-Nov-26 on IND*BHARAT PETROLEUM. "
                + "Avl Limit: INR 1,45,000.00. If not you, call 1800 2662/SMS BLOCK 9876 to 9215676766", 2350,
                "Bharat Petroleum", SpendCategories.FUEL, "ICICI");
    }

    @Test
    public void iciciBalanceAlertIgnored() {
        ignored("JM-ICICIB", "Available balance in your A/c XX1234 as on 05-Nov-26 is Rs.45,678.90. -ICICI Bank");
    }

    // ------------------------------------------------------------------ SBI

    @Test
    public void sbiUpiToPersonIsTransfer() {
        debit("JD-SBIUPI", "Dear UPI user A/C X5678 debited by 120.0 on date 05Nov26 trf to RAVI KUMAR Refno 431212345678. "
                + "If not u? call 1800111109. -SBI", 120, "Ravi Kumar", SpendCategories.TRANSFERS, "SBI");
    }

    @Test
    public void sbiAtmIsCash() {
        debit("AX-SBIINB", "Dear Customer, Rs.2000 withdrawn at SBI ATM S1NW000123 from A/c X5678 on 05Nov26 Transaction Number 1234. "
                + "Avl Bal Rs.12,345.00. If not withdrawn by you, call 1800111109 -SBI", 2000, "ATM", SpendCategories.CASH, "SBI");
    }

    @Test
    public void sbiCollectRequestIgnored() {
        ignored("JD-SBIUPI", "ARUN has requested money of Rs 500 from you on UPI. On approving, the amount will be debited from your A/c.");
    }

    // ------------------------------------------------------------------ Axis

    @Test
    public void axisUpiMerchant() {
        debit("AX-AXISBK", "INR 899.00 debited\nA/c no. XX4567\n05-11-26, 19:20:11\nUPI/P2M/431298765432/BIGBASKET\n"
                + "Not you? SMS BLOCKUPI Cust ID to 919951860002\nAxis Bank", 899, "Bigbasket", SpendCategories.GROCERIES, "Axis");
    }

    @Test
    public void axisUpiPersonIsTransfer() {
        debit("AX-AXISBK", "INR 1,500.00 debited\nA/c no. XX4567\n05-11-26, 21:02:45\nUPI/P2A/431298765433/LAKSHMI S\n"
                + "Not you? SMS BLOCKUPI Cust ID to 919951860002\nAxis Bank", 1500, "Lakshmi S", SpendCategories.TRANSFERS, "Axis");
    }

    @Test
    public void axisCardSpent() {
        debit("AX-AXISBK", "Spent\nCard no. XX7788\nINR 3200\n05-11-26 20:15:33 IST\nRELIANCE SMART\nAvl Limit: INR 52000\n"
                + "Not you? SMS BLOCK 7788 to 919951860002\nAxis Bank", 3200, "Reliance Smart", SpendCategories.GROCERIES, "Axis");
    }

    // ------------------------------------------------------------------ Kotak

    @Test
    public void kotakUpiToVpa() {
        debit("BZ-KOTAKB", "Sent Rs.180.00 from Kotak Bank AC X9012 to uber.india@icici on 05-11-26.UPI Ref 431255556666. "
                + "Not you, https://kotak.com/KBANKT/Fraud", 180, null, SpendCategories.TRAVEL, "Kotak");
    }

    @Test
    public void kotakNeftIsTransfer() {
        debit("BZ-KOTAKB", "Rs 15,000.00 debited from your Kotak Bank a/c XX9012 towards NEFT to SURESH BABU on 05-Nov-26. "
                + "Ref No KKBKH12345. Not you? Call 18602662666", 15000, null, SpendCategories.TRANSFERS, "Kotak");
    }

    // ------------------------------------------------------------------ UPI apps, others

    @Test
    public void upiToPhoneNumberIsTransfer() {
        debit("VM-SBIUPI", "You have paid Rs.60.00 to 9876543210@ybl via UPI from SBI A/c XX5678. UPI Ref 431200001111",
                60, "", SpendCategories.TRANSFERS, "SBI");
    }

    @Test
    public void loanEmiAutoDebitIsBills() {
        debit("VM-HDFCBK", "Your A/c XX1234 has been debited with Rs.12,500 towards ACH D- HDFC LOAN EMI on 05-11-26.",
                12500, null, SpendCategories.BILLS, "HDFC");
    }

    @Test
    public void messagesFromPeopleIgnored() {
        ignored("+919876543210", "Rs 500 debited from my account, sent to you on UPI");
    }

    @Test
    public void futureDebitIgnored() {
        ignored("VM-HDFCBK", "Rs.499 will be debited from your HDFC Bank A/c XX1234 on 07-11-26 towards NETFLIX mandate.");
    }

    @Test
    public void bankFromSender() {
        assertEquals("HDFC", BankSms.bank("VM-HDFCBK", "Sent Rs 10 to x"));
        assertEquals("Kotak", BankSms.bank("BZ-KOTAKB", "Sent Rs 10"));
        assertEquals("", BankSms.bank("VM-PAYTM1", "Sent Rs 10"));
    }

    @Test
    public void cardFeesInterestGstAndReversalsAndInvestments() {
        debit("AD-HDFCBK", "Late payment fee of Rs.750.00 debited on your HDFC Bank Credit Card XX4321 on 10-11-26.",
                750, null, SpendCategories.FEES, "HDFC");
        debit("AD-HDFCBK", "Finance charges of Rs.420.00 and GST debited on your HDFC Bank Credit Card XX4321.",
                420, null, SpendCategories.FEES, "HDFC");
        debit("VM-TMBANK", "Sent Rs.300.00 from TMB A/c X9012 to INDSTOCKS MF SIP on 05-11-26 Ref 123456789012.",
                300, "Indstocks Mf Sip", SpendCategories.INVESTMENTS, "TMB");
        Txn rev = parse("VM-HDFCBK", "Rs 500.00 debited on 05-11-26 has been reversed to your A/c XX1234.");
        assertNotNull(rev);
        assertEquals(Txn.Kind.REFUND, rev.kind);
        assertEquals(-500, rev.signed(), 0.001);
    }
}
