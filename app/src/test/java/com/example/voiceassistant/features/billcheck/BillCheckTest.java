package com.example.voiceassistant.features.billcheck;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.sms.SmsInsights;
import com.example.voiceassistant.features.subscriptions.PaymentSms;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/** "Did I pay the EB bill?": questions, SMS matching and answers. */
public class BillCheckTest {
    static final ZoneId ZONE = ZoneOffset.ofHoursMinutes(5, 30);
    static final LocalDate TODAY = LocalDate.of(2026, 11, 10);

    static long at(String isoDate) {
        return LocalDate.parse(isoDate).atTime(11, 0).atZone(ZONE).toInstant().toEpochMilli();
    }

    final List<SmsInsights.Message> inbox = new ArrayList<>();

    void sms(String sender, String date, String body) {
        inbox.add(new SmsInsights.Message(sender, body, at(date)));
    }

    BillCheck.Answer ask(String kind, BillCheck.Due due) {
        return BillCheck.answer(kind, PaymentSms.fromMessages(inbox), "", due, TODAY, ZONE, false);
    }

    // ------------------------------------------------------------------ questions

    @Test
    public void questionsNameTheBill() {
        assertEquals(BillKinds.ELECTRICITY, BillKinds.asked("did i pay the eb bill"));
        assertEquals(BillKinds.ELECTRICITY, BillKinds.asked("have i paid the electricity bill this month"));
        assertEquals(BillKinds.ELECTRICITY, BillKinds.asked("did i pay my current bill"));
        assertEquals(BillKinds.ELECTRICITY, BillKinds.asked("is the tneb bill paid"));
        assertEquals(BillKinds.GAS, BillKinds.asked("did i pay for the gas cylinder"));
        assertEquals(BillKinds.WATER, BillKinds.asked("did i pay the water bill"));
        assertEquals(BillKinds.BROADBAND, BillKinds.asked("did i pay the broadband bill"));
        assertEquals(BillKinds.BROADBAND, BillKinds.asked("did i pay the airtel broadband bill"));
        assertEquals(BillKinds.MOBILE, BillKinds.asked("did i pay my phone bill"));
        assertEquals(BillKinds.RENT, BillKinds.asked("did i pay the rent"));
        assertEquals(BillKinds.RENT, BillKinds.asked("have i paid rent this month"));
        assertEquals(BillKinds.CARD, BillKinds.asked("did i pay my credit card bill"));
        assertEquals(BillKinds.CARD, BillKinds.asked("did i pay my hdfc card bill"));
        assertEquals(BillKinds.CARD, BillKinds.asked("did i pay the credit card"));
        assertEquals(BillKinds.INSURANCE, BillKinds.asked("did i pay the lic premium"));
        assertEquals(BillKinds.LOAN, BillKinds.asked("did i pay my loan emi"));
        assertEquals(BillKinds.MAINTENANCE, BillKinds.asked("did i pay the maintenance"));
        assertEquals(BillKinds.ELECTRICITY, BillKinds.asked("eb bill கட்டினேனா"));
    }

    @Test
    public void otherQuestionsAreNotOurs() {
        assertNull(BillKinds.asked("did i pay ravi"));
        assertNull(BillKinds.asked("did i pay ravi back"));
        assertNull(BillKinds.asked("how much did i pay for the electricity bill"));
        assertNull(BillKinds.asked("when is my electricity bill due"));
        assertNull(BillKinds.asked("pay the eb bill"));
        assertNull(BillKinds.asked("remind me to pay the eb bill"));
        assertNull(BillKinds.asked("did i pay with my credit card at amazon"));
        assertNull(BillKinds.asked("did i call amma"));
        assertNull(BillKinds.asked("did i pay"));
    }

    // ------------------------------------------------------------------ SMS matching

    @Test
    public void billerKeywordsMatchTheirBill() {
        assertTrue(BillKinds.pays(BillKinds.ELECTRICITY, "rs 1240 debited towards tangedco via bbps"));
        assertTrue(BillKinds.pays(BillKinds.ELECTRICITY, "payment of rs.890 received for bescom account 123"));
        assertTrue(BillKinds.pays(BillKinds.GAS, "rs 1105 paid to indane gas booking"));
        assertTrue(BillKinds.pays(BillKinds.GAS, "hp gas cylinder payment successful"));
        assertTrue(BillKinds.pays(BillKinds.BROADBAND, "act fibernet bill payment of rs 1059 successful"));
        assertTrue(BillKinds.pays(BillKinds.MOBILE, "recharge of rs 349 on airtel mobile is successful"));
        assertFalse(BillKinds.pays(BillKinds.MOBILE, "payment of rs 999 for airtel xstream fiber received"));
        assertTrue(BillKinds.pays(BillKinds.CARD, "rs.18,240.00 debited from a/c xx1234 towards hdfc bank credit card xx4321"));
        assertFalse(BillKinds.pays(BillKinds.MOBILE, "rs 5000 debited towards your airtel axis credit card"));
        assertFalse(BillKinds.pays(BillKinds.ELECTRICITY, "rs 500 spent at swiggy"));
    }

    // ------------------------------------------------------------------ answers

    @Test
    public void paidThisMonthWithDateAndAmount() {
        sms("VM-HDFCBK", "2026-11-04", "Rs.1,240.00 debited from A/c XX1234 on 04-11-26 towards TANGEDCO via BBPS. Ref 99.");
        BillCheck.Answer a = ask(BillKinds.ELECTRICITY, null);
        assertTrue(a.paid);
        assertEquals("Yes, you paid your electricity bill: 1,240 rupees on 4 November.", a.text);
    }

    @Test
    public void notThisMonthSaysTheLastOne() {
        sms("VM-HDFCBK", "2026-10-04", "Rs.1,240.00 debited from A/c XX1234 on 04-10-26 towards TANGEDCO via BBPS. Ref 98.");
        sms("VM-HDFCBK", "2026-09-04", "Rs.1,100.00 debited from A/c XX1234 on 04-09-26 towards TANGEDCO via BBPS. Ref 97.");
        BillCheck.Answer a = ask(BillKinds.ELECTRICITY, null);
        assertFalse(a.paid);
        assertEquals("I couldn't find an electricity bill payment this month. The last one was 1,240 rupees on 4 October.", a.text);
    }

    @Test
    public void bimonthlyEbBillLooksBackTwoMonths() {
        sms("VM-HDFCBK", "2026-09-20", "Rs.2,480.00 debited from A/c XX1234 on 20-09-26 towards TNEB LT bill. Ref 98.");
        sms("VM-HDFCBK", "2026-07-21", "Rs.2,300.00 debited from A/c XX1234 on 21-07-26 towards TNEB LT bill. Ref 97.");
        BillCheck.Answer a = ask(BillKinds.ELECTRICITY, null);
        assertTrue(a.text, a.paid);
        assertEquals("Yes, you paid your electricity bill: 2,480 rupees on 20 September.", a.text);
    }

    @Test
    public void newBillAfterThePaymentIsNotPaid() {
        sms("VM-HDFCBK", "2026-10-04", "Rs.1,240.00 debited from A/c XX1234 on 04-10-26 towards TANGEDCO via BBPS. Ref 98.");
        BillCheck.Due due = new BillCheck.Due(1310, LocalDate.of(2026, 11, 15), at("2026-11-02"), false);
        BillCheck.Answer a = ask(BillKinds.ELECTRICITY, due);
        assertFalse(a.paid);
        assertEquals("I couldn't find an electricity bill payment this month. The last one was 1,240 rupees on 4 October. "
                + "The new bill of 1,310 rupees is due on Sunday.", a.text);
    }

    @Test
    public void paymentAfterTheBillPaysIt() {
        sms("VM-HDFCBK", "2026-11-05", "Rs.1,310.00 debited from A/c XX1234 on 05-11-26 towards TANGEDCO via BBPS. Ref 99.");
        BillCheck.Due due = new BillCheck.Due(1310, LocalDate.of(2026, 11, 15), at("2026-11-02"), false);
        assertTrue(ask(BillKinds.ELECTRICITY, due).paid);
    }

    @Test
    public void billerReceiptCounts() {
        sms("TM-ACTFBR", "2026-11-03", "Dear customer, payment of Rs.1,059 received for your ACT Fibernet account 1234. Thank you!");
        BillCheck.Answer a = ask(BillKinds.BROADBAND, null);
        assertTrue(a.text, a.paid);
    }

    @Test
    public void creditCardPaymentFromBankCounts() {
        sms("VM-HDFCBK", "2026-11-08", "Rs.18,240.00 debited from A/c XX1234 towards HDFC Bank Credit Card XX4321 on 08-11-26.");
        BillCheck.Answer a = ask(BillKinds.CARD, new BillCheck.Due(18240, LocalDate.of(2026, 11, 13), at("2026-10-25"), false));
        assertEquals("Yes, you paid your credit card bill: 18,240 rupees on 8 November.", a.text);
    }

    @Test
    public void nothingAtAllSaysSo() {
        BillCheck.Answer a = ask(BillKinds.GAS, null);
        assertFalse(a.askPayee);
        assertEquals("I couldn't find any gas bill payment in your messages from the last four months. "
                + "If you paid in cash or through an app that doesn't send an SMS, I wouldn't see it.", a.text);
    }

    @Test
    public void rentToAPersonAsksWhoThenFindsIt() {
        sms("JD-SBIUPI", "2026-11-02", "Dear UPI user A/C X5678 debited by 15000.0 on date 02Nov26 trf to KUMAR S Refno 4312.");
        BillCheck.Answer a = ask(BillKinds.RENT, null);
        assertTrue(a.askPayee);
        BillCheck.Answer b = BillCheck.answer(BillKinds.RENT, PaymentSms.fromMessages(inbox), "Kumar", null, TODAY, ZONE, false);
        assertEquals("Yes, you paid your rent: 15,000 rupees on 2 November.", b.text);
        assertEquals("Kumar", BillCheckFeature.landlord("I pay it to kumar"));
        assertEquals("Kumar S", BillCheckFeature.landlord("my landlord is kumar s"));
        assertEquals("", BillCheckFeature.landlord("I don't know, maybe check later today please"));
    }

    @Test
    public void rentKeywordInUpiNote() {
        sms("VM-ICICIB", "2026-11-01", "ICICI Bank Acct XX123 debited for Rs 18000.00 on 01-Nov-26; NOBROKER RENT credited. UPI:4312.");
        assertTrue(ask(BillKinds.RENT, null).paid);
    }

    @Test
    public void tamilAnswer() {
        sms("VM-HDFCBK", "2026-11-04", "Rs.1,240.00 debited from A/c XX1234 on 04-11-26 towards TANGEDCO via BBPS. Ref 99.");
        String t = BillCheck.answer(BillKinds.ELECTRICITY, PaymentSms.fromMessages(inbox), "", null, TODAY, ZONE, true).text;
        assertEquals("ஆம், மின்சார பில் கட்டிவிட்டீர்கள்: நவம்பர் 4 அன்று 1,240 ரூபாய்.", t);
    }
}
