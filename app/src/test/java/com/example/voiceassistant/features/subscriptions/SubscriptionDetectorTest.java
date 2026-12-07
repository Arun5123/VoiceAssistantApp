package com.example.voiceassistant.features.subscriptions;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.sms.SmsInsights;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

/** Recurring charges from realistic bank / card / UPI SMS fixtures. */
public class SubscriptionDetectorTest {
    static final ZoneId ZONE = ZoneOffset.ofHoursMinutes(5, 30);
    static final LocalDate TODAY = LocalDate.of(2026, 11, 10); // Tuesday

    static long at(String isoDate) {
        return LocalDate.parse(isoDate).atTime(10, 0).atZone(ZONE).toInstant().toEpochMilli();
    }

    final List<SmsInsights.Message> inbox = new ArrayList<>();

    void sms(String sender, String date, String body) {
        inbox.add(new SmsInsights.Message(sender, body, at(date)));
    }

    List<Subscription> detect() {
        return SubscriptionDetector.detect(PaymentSms.fromMessages(inbox), TODAY, ZONE, Collections.emptySet());
    }

    static Subscription named(List<Subscription> subs, String name) {
        for (Subscription s : subs) if (s.name.equals(name)) return s;
        return null;
    }

    void netflixCard(String date) {
        sms("AX-HDFCBK", date, "Rs.649.00 spent on HDFC Bank Card x4321 at NETFLIX.COM on " + date + ":10:12:11.Avl bal Rs 52,000.");
    }

    @Test
    public void monthlyNetflixOnCardPredictsNextMonth() {
        netflixCard("2026-08-18");
        netflixCard("2026-09-18");
        netflixCard("2026-10-18");
        List<Subscription> subs = detect();
        Subscription n = named(subs, "Netflix");
        assertNotNull(subs.toString(), n);
        assertEquals(Subscription.Cadence.MONTHLY, n.cadence);
        assertEquals(649, n.amount, 0.001);
        assertEquals(LocalDate.of(2026, 11, 18), n.next);
        assertEquals(Services.Kind.SUBSCRIPTION, n.kind);
        assertFalse(n.guessed);
        assertEquals(3, n.count);
    }

    @Test
    public void upiAutopayMandateDebitsCount() {
        sms("VM-ICICIB", "2026-09-02", "Your A/c XX123 is debited with INR 119.00 on 02-Sep-26 towards SPOTIFY via UPI AutoPay. UPI Ref 4312.");
        sms("VM-ICICIB", "2026-10-02", "Your A/c XX123 is debited with INR 119.00 on 02-Oct-26 towards SPOTIFY via UPI AutoPay. UPI Ref 4313.");
        sms("VM-ICICIB", "2026-11-02", "Your A/c XX123 is debited with INR 119.00 on 02-Nov-26 towards SPOTIFY via UPI AutoPay. UPI Ref 4314.");
        Subscription s = named(detect(), "Spotify");
        assertNotNull(s);
        assertEquals(LocalDate.of(2026, 12, 2), s.next);
    }

    @Test
    public void eMandateDebitIsAPaymentButSetupAndPreDebitAreNot() {
        assertNotNull(PaymentSms.parse("AX-HDFCBK", "Rs.649.00 debited from A/c XX1234 on 05-11-26 towards NETFLIX via e-mandate. Ref 1234.", 0));
        assertNull(PaymentSms.parse("AX-HDFCBK", "UPI AutoPay mandate for Rs.649 towards NETFLIX has been successfully created on your A/c XX1234.", 0));
        assertNull(PaymentSms.parse("AX-HDFCBK", "Rs.649 will be debited from your HDFC Bank A/c XX1234 on 07-11-26 towards NETFLIX mandate.", 0));
        assertNull(PaymentSms.parse("AX-HDFCBK", "Pre-debit notification: INR 119 for Spotify on 02-12-26 via UPI AutoPay.", 0));
        assertNull(PaymentSms.parse("AX-HDFCBK", "Your transaction of Rs 649 at NETFLIX failed due to insufficient balance.", 0));
        assertNull(PaymentSms.parse("AX-HDFCBK", "123456 is your OTP for Rs 649 at NETFLIX. Do not share.", 0));
        assertNull(PaymentSms.parse("9876543210", "Rs 649 debited for Netflix, send me half", 0));
    }

    @Test
    public void autopayExecutedReceiptCountsWithKnownName() {
        PaymentSms.Payment p = PaymentSms.parse("JD-PAYTMB",
                "UPI AutoPay of Rs.129 for YouTube Premium executed successfully from your A/c. Ref 44.", 0);
        assertNotNull(p);
        assertEquals(129, p.amount, 0.001);
        assertEquals("YouTube Premium", Services.nameIn(p.haystack()));
    }

    @Test
    public void yearlyGoogleOneFromTwoCharges() {
        sms("AX-HDFCBK", "2025-12-01", "Rs.1,300.00 spent on HDFC Bank Card x4321 at GOOGLE *Google One on 2025-12-01:09:00:00.");
        sms("AX-HDFCBK", "2025-12-01", "Rs.1,300.00 spent on HDFC Bank Card x4321 at GOOGLE *Google One. Txn 2.");
        sms("AX-HDFCBK", "2024-12-02", "Rs.1,300.00 spent on HDFC Bank Card x4321 at GOOGLE *Google One on 2024-12-02:09:00:00.");
        // 2024 is outside a 400-day read in the app, but the detector takes what it's given.
        Subscription g = named(detect(), "Google One");
        assertNotNull(g);
        assertEquals(Subscription.Cadence.YEARLY, g.cadence);
        assertEquals(LocalDate.of(2026, 12, 1), g.next);
        assertEquals(1300 / 12.0, g.perMonth(), 1.0);
    }

    @Test
    public void singleNetflixChargeIsAGuessedMonthly() {
        netflixCard("2026-10-25");
        Subscription n = named(detect(), "Netflix");
        assertNotNull(n);
        assertTrue(n.guessed);
        assertEquals(LocalDate.of(2026, 11, 25), n.next);
    }

    @Test
    public void singleBigPrimeChargeIsYearly() {
        sms("AX-HDFCBK", "2026-03-15", "Rs.1,499.00 spent on HDFC Bank Card x4321 at AMAZON PRIME on 2026-03-15:11:00:00.");
        Subscription p = named(detect(), "Amazon Prime");
        assertNotNull(p);
        assertEquals(Subscription.Cadence.YEARLY, p.cadence);
        assertEquals(LocalDate.of(2027, 3, 15), p.next);
    }

    @Test
    public void stoppedSubscriptionHasEnded() {
        netflixCard("2026-05-18");
        netflixCard("2026-06-18");
        netflixCard("2026-07-18");
        assertNull(named(detect(), "Netflix"));
    }

    @Test
    public void priceRiseStillOneSubscription() {
        netflixCard("2026-08-18");
        sms("AX-HDFCBK", "2026-09-18", "Rs.649.00 spent on HDFC Bank Card x4321 at NETFLIX.COM on 2026-09-18.");
        sms("AX-HDFCBK", "2026-10-18", "Rs.699.00 spent on HDFC Bank Card x4321 at NETFLIX.COM on 2026-10-18.");
        Subscription n = named(detect(), "Netflix");
        assertNotNull(n);
        assertEquals(699, n.amount, 0.001);
        assertEquals(3, n.count);
    }

    @Test
    public void jio28DayRechargeUsesPlanLength() {
        sms("JX-JIOPAY", "2026-08-20", "Recharge of Rs.299 for Jio number 98XXXXXX10 is successful. Txn ID BR000123.");
        sms("JX-JIOPAY", "2026-09-17", "Recharge of Rs.299 for Jio number 98XXXXXX10 is successful. Txn ID BR000124.");
        sms("JX-JIOPAY", "2026-10-15", "Recharge of Rs.299 for Jio number 98XXXXXX10 is successful. Txn ID BR000125.");
        Subscription j = named(detect(), "Jio");
        assertNotNull(detect().toString(), j);
        assertEquals(Services.Kind.RECHARGE, j.kind);
        assertEquals(28, j.planDays);
        assertEquals(LocalDate.of(2026, 11, 12), j.next);
    }

    @Test
    public void unknownMonthlyPayeeNeedsThreeCharges() {
        sms("AX-HDFCBK", "2026-09-05", "Rs.450.00 spent on HDFC Bank Card x4321 at HINDU EPAPER on 2026-09-05.");
        sms("AX-HDFCBK", "2026-10-05", "Rs.450.00 spent on HDFC Bank Card x4321 at HINDU EPAPER on 2026-10-05.");
        assertTrue(detect().isEmpty());
        sms("AX-HDFCBK", "2026-11-05", "Rs.450.00 spent on HDFC Bank Card x4321 at HINDU EPAPER on 2026-11-05.");
        List<Subscription> subs = detect();
        assertEquals(subs.toString(), 1, subs.size());
        assertEquals("Hindu Epaper", subs.get(0).name);
    }

    @Test
    public void everydaySpendingAndPeopleAreNotSubscriptions() {
        for (String d : new String[]{"2026-08-05", "2026-09-05", "2026-10-05", "2026-11-05"}) {
            sms("VM-ICICIB", d, "ICICI Bank Acct XX123 debited for Rs 540.00 on " + d + "; ZOMATO credited. UPI:4312.");
            sms("JD-SBIUPI", d, "Dear UPI user A/C X5678 debited by 3000.0 on date " + d + " trf to LAKSHMI S Refno 4312.");
            sms("AX-HDFCBK", d, "Rs.2,000.00 spent on HDFC Bank Card x4321 at BHARAT PETROLEUM on " + d + ".");
        }
        assertTrue(detect().toString(), detect().isEmpty());
    }

    @Test
    public void electricityAndCardBillPaymentsAreNotSubscriptions() {
        for (String d : new String[]{"2026-08-04", "2026-09-04", "2026-10-04"}) {
            sms("VM-HDFCBK", d, "Rs.1,240.00 debited from A/c XX1234 on " + d + " towards TANGEDCO electricity bill via BBPS. Ref 99.");
            sms("VM-HDFCBK", d, "Rs.18,240.00 debited from A/c XX1234 towards HDFC Bank Credit Card XX4321 on " + d + ".");
        }
        assertTrue(detect().toString(), detect().isEmpty());
    }

    @Test
    public void irregularAmountsOrGapsAreNotRecurring() {
        sms("AX-HDFCBK", "2026-07-01", "Rs.450.00 spent on HDFC Bank Card x4321 at PLAYSTORE GAMES on 2026-07-01.");
        sms("AX-HDFCBK", "2026-07-09", "Rs.450.00 spent on HDFC Bank Card x4321 at PLAYSTORE GAMES on 2026-07-09.");
        sms("AX-HDFCBK", "2026-09-30", "Rs.450.00 spent on HDFC Bank Card x4321 at PLAYSTORE GAMES on 2026-09-30.");
        sms("AX-HDFCBK", "2026-10-03", "Rs.450.00 spent on HDFC Bank Card x4321 at PLAYSTORE GAMES on 2026-10-03.");
        assertTrue(detect().toString(), detect().isEmpty());
    }

    @Test
    public void sipAndEmiAreKeptAsTheirOwnKinds() {
        for (String d : new String[]{"2026-08-05", "2026-09-05", "2026-10-05", "2026-11-05"}) {
            sms("VM-HDFCBK", d, "Your A/c XX1234 has been debited with Rs.12,500 towards ACH D- HDFC LOAN EMI on " + d + ".");
            sms("VM-HDFCBK", d, "Rs.5,000.00 debited from A/c XX1234 on " + d + " towards BSE STAR MF SIP via NACH. Ref 1.");
        }
        List<Subscription> subs = detect();
        Subscription emi = named(subs, "Loan EMI");
        Subscription sip = named(subs, "SIP");
        assertNotNull(subs.toString(), emi);
        assertNotNull(subs.toString(), sip);
        assertEquals(Services.Kind.EMI, emi.kind);
        assertEquals(Services.Kind.SIP, sip.kind);
        assertFalse(emi.isSubscriptionLike());
    }

    @Test
    public void weeklyChargeFound() {
        for (String d : new String[]{"2026-10-13", "2026-10-20", "2026-10-27", "2026-11-03"}) {
            sms("AX-HDFCBK", d, "Rs.99.00 spent on HDFC Bank Card x4321 at CULT FIT on " + d + ".");
        }
        Subscription g = named(detect(), "Gym");
        assertNotNull(g);
        assertEquals(Subscription.Cadence.WEEKLY, g.cadence);
        assertEquals(LocalDate.of(2026, 11, 10), g.next);
    }

    @Test
    public void insurancePremiumYearly() {
        sms("VM-SBIINB", "2025-11-20", "Rs 24,500 debited from A/c XX5678 on 20-11-25 towards LIC premium policy 123456. Ref 2.");
        sms("VM-SBIINB", "2024-11-21", "Rs 24,500 debited from A/c XX5678 on 21-11-24 towards LIC premium policy 123456. Ref 1.");
        Subscription l = named(detect(), "LIC premium");
        assertNotNull(detect().toString(), l);
        assertEquals(Services.Kind.INSURANCE, l.kind);
        assertEquals(LocalDate.of(2026, 11, 20), l.next);
    }

    @Test
    public void ignoredNamesAreLeftOut() {
        netflixCard("2026-09-18");
        netflixCard("2026-10-18");
        HashSet<String> ignored = new HashSet<>(Collections.singletonList(Subscription.key("Netflix")));
        assertTrue(SubscriptionDetector.detect(PaymentSms.fromMessages(inbox), TODAY, ZONE, ignored).isEmpty());
    }

    @Test
    public void sameDayDuplicateCountsOnce() {
        netflixCard("2026-09-18");
        sms("AX-HDFCBK", "2026-09-18", "Rs.649.00 spent on HDFC Bank Card x4321 at NETFLIX.COM. Txn 2.");
        netflixCard("2026-10-18");
        assertEquals(2, named(detect(), "Netflix").count);
    }

    @Test
    public void airtelPaymentsBankAndJioMartAreNotRecharges() {
        assertEquals("", Services.nameIn("Rs 200 sent from Airtel Payments Bank a/c"));
        assertEquals("", Services.nameIn("paid at JIO MART"));
        assertEquals("Airtel broadband", Services.nameIn("payment of Rs 999 for Airtel Xstream Fiber received"));
        assertEquals("Airtel", Services.nameIn("Recharge of Rs 349 on Airtel mobile successful"));
    }

    @Test
    public void findAndRenewingBetween() {
        netflixCard("2026-09-12");
        netflixCard("2026-10-12");
        List<Subscription> subs = detect();
        assertNotNull(SubscriptionDetector.find(subs, "netflix"));
        assertNull(SubscriptionDetector.find(subs, "spotify"));
        assertEquals(1, SubscriptionDetector.renewingBetween(subs, TODAY, TODAY.plusDays(7)).size());
        assertEquals(0, SubscriptionDetector.renewingBetween(subs, TODAY, TODAY.plusDays(1)).size());
    }

    @Test
    public void atmWithdrawalsAndPharmacyRunsAreNotSubscriptions() {
        String[] months = {"2026-07-05", "2026-08-05", "2026-09-05", "2026-10-05"};
        for (String d : months) {
            sms("AX-SBIINB", d, "Rs.10000.00 withdrawn at ATM S1AN000123 from A/c XX1234 on " + d + ". Avl bal Rs 40,000.");
        }
        String[] weeks = {"2026-10-12", "2026-10-19", "2026-10-26", "2026-11-02", "2026-11-09"};
        for (String d : weeks) {
            sms("AX-HDFCBK", d, "Rs.1081.00 spent on HDFC Bank Card x4321 at R JAYASRI PHARM DINDIGUL on " + d + ":10:12:11.");
        }
        assertTrue(detect().toString(), detect().isEmpty());
    }
}
