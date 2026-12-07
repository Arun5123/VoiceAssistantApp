package com.example.voiceassistant.features.billcards;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.billdue.DueBill;
import com.example.voiceassistant.features.expenses.CardBill;
import com.example.voiceassistant.features.sms.SmsInsights;
import com.example.voiceassistant.features.subscriptions.PaymentSms;
import com.example.voiceassistant.features.subscriptions.Services;
import com.example.voiceassistant.features.subscriptions.Subscription;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Merging the sources, bucketing by date, dropping paid items, recharge notices. Synthetic messages only. Pure JVM. */
public class BillGatherTest {
    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);

    private static long at(LocalDate d) {
        return d.atTime(10, 0).atZone(ZONE).toInstant().toEpochMilli();
    }

    private static SmsInsights.Message sms(String sender, String body, LocalDate sent) {
        return new SmsInsights.Message(sender, body, at(sent));
    }

    private static BillGather.Inputs inputs() {
        BillGather.Inputs in = new BillGather.Inputs();
        in.zone = ZONE;
        return in;
    }

    @Test
    public void billGetsItsIdFromTheMessageAndSortsByDate() {
        LocalDate sent = TODAY.minusDays(1);
        SmsInsights.Message m = sms("VM-TNEBLT-S", "TNEB: Consumer No 09-123-456-789 bill of Rs 1,240 is due on 12-12-2026.", sent);
        BillGather.Inputs in = inputs();
        in.sms = Collections.singletonList(m);
        in.bills = Arrays.asList(
                new DueBill("gas", "gas", 905, TODAY.plusDays(20), at(sent) - 1000, "VM-INDANE", false),
                new DueBill(BillTypes.ELECTRICITY, "electricity", 1240, LocalDate.of(2026, 12, 12), m.at, m.sender, false));
        List<PendingBill> out = BillGather.gather(in, TODAY);
        assertEquals(2, out.size());
        PendingBill first = out.get(0);
        assertEquals(BillTypes.ELECTRICITY, first.type);
        assertEquals("TNEB", first.biller);
        assertEquals("09-123-456-789", first.billId);
        assertEquals("billdue", first.paidStore);
        assertEquals(BillTypes.GAS, out.get(1).type);
    }

    @Test
    public void paidBillsAreDropped() {
        BillGather.Inputs in = inputs();
        in.bills = Arrays.asList(new DueBill("gas", "gas", 905, TODAY.plusDays(3), at(TODAY), "VM-INDANE", true));
        in.cards = Arrays.asList(new CardBill("HDFC", "4321", 5200, 260, TODAY.plusDays(2), at(TODAY), true));
        assertTrue(BillGather.gather(in, TODAY).isEmpty());
    }

    @Test
    public void cardBillShowsLastFourAndOwnPaidList() {
        BillGather.Inputs in = inputs();
        CardBill c = new CardBill("HDFC", "4321", 5200, 260, TODAY.plusDays(2), at(TODAY), false);
        in.cards = Collections.singletonList(c);
        List<PendingBill> out = BillGather.gather(in, TODAY);
        assertEquals(1, out.size());
        assertEquals("XXXX4321", out.get(0).billId);
        assertEquals(PendingBill.Source.CARD_SMS, out.get(0).source);
        assertEquals("expenses", out.get(0).paidStore);
        in.paidKeys = Collections.singletonList(out.get(0).paidKey);
        assertTrue(BillGather.gather(in, TODAY).isEmpty());
    }

    @Test
    public void rechargeNoticeIsListedAndAReceiptClearsIt() {
        LocalDate sent = TODAY.minusDays(2);
        BillGather.Inputs in = inputs();
        SmsInsights.Message notice = sms("AX-AIRTEL", "Your prepaid plan of Rs 299 for 9876543210 expires on 12 Dec 2026. Recharge now.", sent);
        in.sms = Collections.singletonList(notice);
        List<PendingBill> out = BillGather.gather(in, TODAY);
        assertEquals(1, out.size());
        assertTrue(out.get(0).recharge);
        assertEquals("9876543210", out.get(0).billId);
        assertEquals(LocalDate.of(2026, 12, 12), out.get(0).due);

        List<SmsInsights.Message> both = new ArrayList<>();
        both.add(notice);
        both.add(sms("AX-AIRTEL", "Recharge of Rs 299 is successful. Validity extended till 10 Jan 2027.", TODAY));
        in.sms = both;
        assertTrue(BillGather.gather(in, TODAY).isEmpty());
    }

    @Test
    public void onlyTheNewestNoticePerNumberCounts() {
        BillGather.Inputs in = inputs();
        in.sms = Arrays.asList(
                sms("AX-AIRTEL", "Your plan of Rs 299 for 9876543210 expires on 05 Nov 2026. Recharge now.", TODAY.minusDays(30)),
                sms("AX-AIRTEL", "Your plan of Rs 299 for 9876543210 expires on 12 Dec 2026. Recharge now.", TODAY.minusDays(1)));
        List<PendingBill> out = BillGather.gather(in, TODAY);
        assertEquals(1, out.size());
        assertEquals(LocalDate.of(2026, 12, 12), out.get(0).due);
    }

    @Test
    public void emailBillMergesWithTheSameSmsBill() {
        LocalDate sent = TODAY.minusDays(1);
        BillGather.Inputs in = inputs();
        in.bills = Collections.singletonList(new DueBill(BillTypes.ELECTRICITY, "electricity", 1240, LocalDate.of(2026, 12, 12), at(sent), "VM-TNEBLT", false));
        in.sms = Collections.singletonList(sms("VM-TNEBLT", "TNEB bill of Rs 1,240 due on 12-12-2026.", sent));
        in.notes = Collections.singletonList(new BillGather.Note(PendingBill.Source.EMAIL, "TNEB <alerts@example.invalid>",
                "Your TNEB bill. Consumer No 09-123-456-789, amount Rs 1,240 due 12 Dec 2026", at(sent)));
        List<PendingBill> out = BillGather.gather(in, TODAY);
        assertEquals(1, out.size());
        assertEquals("09-123-456-789", out.get(0).billId);
        assertEquals(PendingBill.Source.SMS, out.get(0).source);
    }

    @Test
    public void emailAndWhatsAppBillsAreFoundAlone() {
        BillGather.Inputs in = inputs();
        in.notes = Arrays.asList(
                new BillGather.Note(PendingBill.Source.EMAIL, "BESCOM", "Your electricity bill for RR No ABC1234567 amount Rs.860 is due by 15 Dec 2026.", at(TODAY.minusDays(2))),
                new BillGather.Note(PendingBill.Source.WHATSAPP, "Indane Gas", "Your LPG cylinder bill Rs 905 is due on 10 Dec 2026, consumer no 4567890123.", at(TODAY.minusDays(1))),
                new BillGather.Note(PendingBill.Source.WHATSAPP, "Ravi", "bring the bill tomorrow", at(TODAY)));
        List<PendingBill> out = BillGather.gather(in, TODAY);
        assertEquals(2, out.size());
        assertEquals("Indane Gas", out.get(0).biller);
        assertEquals(PendingBill.Source.WHATSAPP, out.get(0).source);
        assertEquals("BESCOM", out.get(1).biller);
        assertEquals("ABC1234567", out.get(1).billId);
    }

    @Test
    public void mailReceiptAfterTheBillCancelsIt() {
        BillGather.Inputs in = inputs();
        in.notes = Arrays.asList(
                new BillGather.Note(PendingBill.Source.EMAIL, "BESCOM", "Your electricity bill for RR No ABC1234567 amount Rs.860 is due by 15 Dec 2026.", at(TODAY.minusDays(3))),
                new BillGather.Note(PendingBill.Source.EMAIL, "BESCOM", "Payment of Rs 860 received for your electricity bill. Thank you for the payment.", at(TODAY.minusDays(1))));
        assertTrue(BillGather.gather(in, TODAY).isEmpty());
    }

    @Test
    public void autoDebitsOnlyWithinAWeekAndNotWhenTheSameChargeIsABill() {
        BillGather.Inputs in = inputs();
        Subscription soon = new Subscription("Netflix", Services.Kind.SUBSCRIPTION, 649, Subscription.Cadence.MONTHLY, 30, TODAY.minusDays(28), TODAY.plusDays(2), 3, false);
        Subscription far = new Subscription("Hotstar", Services.Kind.SUBSCRIPTION, 299, Subscription.Cadence.MONTHLY, 30, TODAY.minusDays(20), TODAY.plusDays(20), 3, false);
        Subscription emi = new Subscription("Bike", Services.Kind.EMI, 3200, Subscription.Cadence.MONTHLY, 30, TODAY.minusDays(25), TODAY.plusDays(4), 5, false);
        in.subs = Arrays.asList(soon, far, emi);
        in.bills = Collections.singletonList(new DueBill(BillTypes.LOAN, "loan", 3200, TODAY.plusDays(5), at(TODAY), "VM-LOANCO", false));
        List<PendingBill> out = BillGather.gather(in, TODAY);
        assertEquals(2, out.size());
        PendingBill netflix = out.get(0);
        assertEquals("Netflix", netflix.biller);
        assertTrue(netflix.auto);
        assertEquals(BillTypes.LOAN, out.get(1).type);
        assertFalse(out.get(1).auto);
    }

    @Test
    public void veryOldBillsAndUndatedStaleOnesAreDropped() {
        BillGather.Inputs in = inputs();
        in.bills = Arrays.asList(
                new DueBill("gas", "gas", 905, TODAY.minusDays(45), at(TODAY.minusDays(60)), "VM-INDANE", false),
                new DueBill("water", "water", 300, null, at(TODAY.minusDays(30)), "VM-CMWSSB", false),
                new DueBill("water", "water", 310, null, at(TODAY.minusDays(3)), "VM-CMWSSB", false));
        List<PendingBill> out = BillGather.gather(in, TODAY);
        assertEquals(1, out.size());
        assertEquals(310.0, out.get(0).amount, 0.001);
        assertNotNull(out.get(0).key());
        assertEquals(null, out.get(0).due);
    }

    @Test
    public void billMatchedToPaymentSmsIsOfferedAsLooksPaidAndNeedsConfirmation() {
        LocalDate sent = TODAY.minusDays(2);
        PendingBill eb = new PendingBill(BillTypes.ELECTRICITY, "TNEB", "091234", 1240, TODAY.plusDays(4),
                PendingBill.Source.SMS, false, false, at(sent), "billdue", "electricity|" + TODAY.plusDays(4));
        PaymentSms.Payment pay = new PaymentSms.Payment(1240, "TNEB", "Rs.1240.00 debited to TNEB via UPI Ref 430912345678",
                "HDFC", "VM-HDFCBK", at(TODAY.minusDays(1)));
        List<BillGather.PaymentMatch> matches = BillGather.looksPaidMatches(
                Collections.singletonList(eb), Collections.singletonList(pay), java.time.ZoneId.of("Asia/Kolkata"));
        assertEquals(1, matches.size());
        String spoken = BillsAnswer.compose(Collections.singletonList(eb), Collections.singletonList(eb),
                Collections.emptyList(), matches, BillCardsIntent.all(), TODAY, false, false);
        assertTrue(spoken, spoken.contains("looks paid"));
        String lockedSpoken = BillsAnswer.compose(Collections.singletonList(eb), Collections.singletonList(eb),
                Collections.emptyList(), matches, BillCardsIntent.all(), TODAY, true, false);
        assertFalse(lockedSpoken, lockedSpoken.contains("looks paid"));
    }
}
