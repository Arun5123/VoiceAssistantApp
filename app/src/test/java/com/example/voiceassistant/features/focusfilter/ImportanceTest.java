package com.example.voiceassistant.features.focusfilter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class ImportanceTest {
    static final ContactBook BOOK = ContactBook.of(Arrays.asList("Amma", "Ravi Kumar", "Priya ❤️"),
            Arrays.asList("+91 98765 43210"));

    private static Importance.Verdict v(String app, String sender, String text, boolean group) {
        return Importance.classify(app, sender, text, group, BOOK);
    }

    @Test
    public void contactsAreImportant() {
        Importance.Verdict x = v("com.whatsapp", "Amma", "Did you eat?", false);
        assertEquals(Importance.Kind.PERSON, x.kind);
        assertEquals(Importance.Level.IMPORTANT, x.level);
        assertEquals(Importance.Kind.PERSON, v("com.whatsapp", "Priya", "hi", false).kind);
        assertEquals(Importance.Kind.PERSON, v("com.google.android.apps.messaging", "+919876543210", "reached?", false).kind);
    }

    @Test
    public void contactSayingUrgentIsUrgent() {
        assertEquals(Importance.Level.URGENT, v("com.whatsapp", "Ravi Kumar", "Call me now, it's urgent", false).level);
        assertEquals(Importance.Level.URGENT, v("com.whatsapp", "Amma", "Appa is in hospital", false).level);
    }

    @Test
    public void otpAndBankAreImportant() {
        assertEquals(Importance.Kind.OTP, v("com.google.android.apps.messaging", "VM-HDFCBK",
                "482913 is your OTP for login. Do not share it.", false).kind);
        Importance.Verdict bank = v("com.google.android.apps.messaging", "VM-HDFCBK",
                "Rs.2,400.00 debited from A/c XX1234 on 10-11-26 at AMAZON. Not you? Call 18002586161", false);
        assertEquals(Importance.Kind.BANK, bank.kind);
        assertEquals(Importance.Level.IMPORTANT, bank.level);
    }

    @Test
    public void calendarIsImportant() {
        assertEquals(Importance.Kind.CALENDAR, v("com.google.android.calendar", "Team sync", "In 10 minutes", false).kind);
    }

    @Test
    public void groupsAndPromotionsAreHeld() {
        Importance.Verdict g = v("com.whatsapp", "Family: Amma", "Good morning", true);
        assertEquals(Importance.Kind.GROUP, g.kind);
        assertEquals(Importance.Level.HOLD, g.level);
        assertEquals(Importance.Kind.PROMO, v("com.google.android.apps.messaging", "AD-MYNTRA", "Flat 50% off today only", false).kind);
        assertEquals(Importance.Kind.PROMO, v("com.whatsapp", "Pothys Silks", "New arrivals in store", false).kind);
        assertEquals(Importance.Kind.PROMO, v("com.instagram.android", "someone", "Shop now: https://x.co", false).kind);
        assertEquals(Importance.Level.HOLD, v("com.whatsapp", "Unknown Person", "hello", false).level);
    }

    @Test
    public void emailsFromPeopleMatterButNewslettersWait() {
        assertEquals(Importance.Kind.EMAIL, v("com.google.android.gm", "Karthik S", "Invoice question for Monday", false).kind);
        assertEquals(Importance.Level.HOLD, v("com.google.android.gm", "Swiggy", "Your weekly offers", false).level);
        assertEquals(Importance.Level.HOLD, v("com.google.android.gm", "Karthik S", "Webinar: 30% off, unsubscribe here", false).level);
    }

    @Test
    public void missedCalls() {
        assertEquals(Importance.Level.IMPORTANT, Importance.missedCall("9876543210", "Ravi", false, BOOK).level);
        assertEquals(Importance.Level.IMPORTANT, Importance.missedCall("+91 98765 43210", "", false, BOOK).level);
        assertEquals(Importance.Level.HOLD, Importance.missedCall("8000000000", "", false, BOOK).level);
        Importance.Verdict r = Importance.missedCall("8000000000", "", true, BOOK);
        assertEquals(Importance.Kind.REPEAT_CALL, r.kind);
        assertEquals(Importance.Level.URGENT, r.level);
    }

    @Test
    public void otpNeedsACodeWordAndNotAnAmount() {
        assertTrue(Importance.isOtp("Your verification code is 5521"));
        assertFalse(Importance.isOtp("Paid Rs 5000 at the store"));
        assertFalse(Importance.isOtp("Use code SAVE now"));
    }
}
