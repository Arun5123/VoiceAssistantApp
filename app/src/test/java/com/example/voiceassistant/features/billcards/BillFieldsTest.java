package com.example.voiceassistant.features.billcards;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;

/** Reading the bill / consumer id, biller, amount, due date and recharge validity from synthetic messages. Pure JVM. */
public class BillFieldsTest {
    private static final LocalDate SENT = LocalDate.of(2026, 12, 1);

    @Test
    public void tnebBill() {
        BillFields.Result r = BillFields.parse("VM-TNEBLT-S", "TNEB: Consumer No 09-123-456-789 bill of Rs 1,240.00 for Nov is due on 12-12-2026. Pay online.", SENT);
        assertNotNull(r);
        assertEquals(BillTypes.ELECTRICITY, r.type);
        assertEquals("TNEB", r.biller);
        assertEquals("09-123-456-789", r.id);
        assertEquals(1240.0, r.amount, 0.001);
        assertEquals(LocalDate.of(2026, 12, 12), r.due);
        assertFalse(r.recharge);
    }

    @Test
    public void bescomBill() {
        BillFields.Result r = BillFields.parse("AD-BESCOM", "Dear customer, your electricity bill for RR No ABC1234567 amount Rs.860 is due by 15 Dec 2026.", SENT);
        assertNotNull(r);
        assertEquals("BESCOM", r.biller);
        assertEquals("ABC1234567", r.id);
        assertEquals(860.0, r.amount, 0.001);
        assertEquals(LocalDate.of(2026, 12, 15), r.due);
    }

    @Test
    public void actFibernetBill() {
        BillFields.Result r = BillFields.parse("VK-ACTFBR", "ACT Fibernet: Your bill of Rs 1,180 for account no 1234567890 is due on 20 Dec 2026.", SENT);
        assertNotNull(r);
        assertEquals(BillTypes.BROADBAND, r.type);
        assertEquals("ACT Fibernet", r.biller);
        assertEquals("1234567890", r.id);
        assertEquals(1180.0, r.amount, 0.001);
    }

    @Test
    public void lpgBill() {
        BillFields.Result r = BillFields.parse("VM-INDANE", "Your LPG cylinder bill Rs 905 is due on 10 Dec 2026, consumer no 4567890123.", SENT);
        assertNotNull(r);
        assertEquals(BillTypes.GAS, r.type);
        assertEquals("Indane Gas", r.biller);
        assertEquals("4567890123", r.id);
    }

    @Test
    public void postpaidMobileBillKeepsTheNumber() {
        BillFields.Result r = BillFields.parse("AX-AIRTEL", "Airtel postpaid bill Rs 799 for 9000000003 is due on 18 Dec 2026.", SENT);
        assertNotNull(r);
        assertEquals(BillTypes.MOBILE, r.type);
        assertEquals("9000000003", r.id);
    }

    @Test
    public void minimumDueAndBalanceAreNotTheAmount() {
        assertEquals(5200.0, BillFields.amount("Minimum amount due Rs 260. Total amount due Rs 5,200 by 12 Dec."), 0.001);
        assertEquals(0, BillFields.amount("Avl Bal Rs 9,000. Offer: save Rs 100"), 0.001);
    }

    @Test
    public void idNeedsFourDigitsAndIsNeverADate() {
        assertEquals("", BillFields.id("Your account ending soon. Bill date 2026-12-05 consumer no 12"));
        assertEquals("", BillFields.id("bill no. 05-12-2026"));
        assertEquals("XX1234", BillFields.id("A/c XX1234 premium due"));
    }

    @Test
    public void notBills() {
        assertNull(BillFields.parse("VM-TNEBLT", "Your OTP is 123456. Bill payment code, do not share.", SENT));
        assertNull(BillFields.parse("VM-TNEBLT", "Payment of Rs 1,240 received for your electricity bill. Thank you for the payment.", SENT));
        assertNull(BillFields.parse("AX-AIRTEL", "Get cashback offer on your next recharge of Rs 299!", SENT));
        assertFalse(BillFields.looksLikeBill("see you at 5, bring the bill"));
    }

    @Test
    public void airtelRecharge() {
        BillFields.Result r = BillFields.recharge("AX-AIRTEL", "Your prepaid plan of Rs 299 for 9876543210 expires on 12 Dec 2026. Recharge now to continue.", SENT);
        assertNotNull(r);
        assertTrue(r.recharge);
        assertEquals(BillTypes.MOBILE, r.type);
        assertEquals("Airtel", r.biller);
        assertEquals("9876543210", r.id);
        assertEquals(299.0, r.amount, 0.001);
        assertEquals(LocalDate.of(2026, 12, 12), r.due);
    }

    @Test
    public void jioRechargeInDays() {
        BillFields.Result r = BillFields.recharge("JM-JIOINF", "Jio: Hi, your plan validity ends in 2 days. Recharge Rs 239 for 9000000001 to stay connected.", SENT);
        assertNotNull(r);
        assertEquals("Jio", r.biller);
        assertEquals(LocalDate.of(2026, 12, 3), r.due);
        assertEquals(239.0, r.amount, 0.001);
        assertEquals("9000000001", r.id);
    }

    @Test
    public void jioPerSecondTariffIsNotTheAmount() {
        // P20: the phone said "Jio mobile recharge 0.01 rupees"; the tariff figure came before the price.
        BillFields.Result r = BillFields.recharge("JM-JIOINF",
                "Jio: Your plan expires on 12 Dec 2026. Data after expiry is charged at Rs 0.01/sec. Recharge with Rs 239 to continue.", SENT);
        assertNotNull(r);
        assertEquals(239.0, r.amount, 0.001);
        assertEquals(0, BillFields.amount("Jio: Out-of-plan data is Rs 0.01/sec."), 0.001);
        assertEquals(0, BillFields.amount("Airtel: calls after the pack are 1p/sms."), 0.001);
        assertEquals(199.0, BillFields.amount("Rs 199 per month for 2 GB a day."), 0.001);
    }

    @Test
    public void viRechargeTomorrow() {
        BillFields.Result r = BillFields.recharge("VM-VILINF", "Vi: Your Vi prepaid number 9000000002 plan expires tomorrow. Recharge with Rs 199.", SENT);
        assertNotNull(r);
        assertEquals("Vi", r.biller);
        assertEquals(SENT.plusDays(1), r.due);
    }

    @Test
    public void tataPlayRechargeDue() {
        BillFields.Result r = BillFields.recharge("VM-TPLAY", "Tata Play: Your subscriber ID 1234567890 balance is low. Recharge due on 14 Dec 2026 with Rs 450.", SENT);
        assertNotNull(r);
        assertEquals(BillTypes.DTH, r.type);
        assertEquals("Tata Play", r.biller);
        assertEquals("1234567890", r.id);
        assertEquals(450.0, r.amount, 0.001);
        assertEquals(LocalDate.of(2026, 12, 14), r.due);
    }

    @Test
    public void rechargeReceiptsAndPromosAreNotNotices() {
        assertNull(BillFields.recharge("AX-AIRTEL", "Recharge of Rs 299 is successful. Validity extended till 10 Jan 2027.", SENT));
        assertNull(BillFields.recharge("AX-AIRTEL", "Offer: recharge with Rs 299 and win a prize, plan expires soon", SENT));
        assertNull(BillFields.recharge("VM-TNEBLT", "Your electricity plan expires on 12 Dec 2026, recharge", SENT));
        assertTrue(BillFields.isRechargeReceipt("Recharge of Rs 299 is successful. Validity extended."));
    }
}
