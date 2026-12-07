package com.example.voiceassistant.features.inbox;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.inbox.SenderClassifier.Kind;

import java.util.List;

import org.junit.Test;

public class SenderClassifierTest {

    private static ListRow chat(String title, String preview) {
        return new ListRow(title, preview, null, "10:00 am", 1, false, false, false, false, null, null);
    }

    private static ListRow group(String title, String sender, String preview) {
        return new ListRow(title, preview, sender, "10:00 am", 3, false, true, false, false, null, null);
    }

    private static ListRow email(String sender, String address, String subject, String snippet) {
        return new ListRow(sender, snippet, null, "10:00 am", 0, false, false, false, false, subject, address);
    }

    private static Kind wa(ListRow r) {
        return SenderClassifier.classify(InboxApp.WHATSAPP, r, null);
    }

    @Test
    public void friendsArePeople() {
        assertEquals(Kind.PERSON, wa(chat("Ravi", "Are you free tomorrow?")));
        assertEquals(Kind.PERSON, wa(chat("Amma", "Did you eat?")));
        assertEquals(Kind.PERSON, wa(chat("Priya Sharma", "Are you doing good?")));
    }

    @Test
    public void friendMentioningASaleStaysAPerson() {
        assertEquals(Kind.PERSON, wa(chat("Karthik", "Bro there's a sale at Decathlon, are you coming?")));
        assertEquals(Kind.PERSON, wa(chat("Meena", "I got 20% off on shoes da")));
    }

    @Test
    public void brandsArePromotions() {
        assertEquals(Kind.PROMO, wa(chat("Zomato", "Flat 50% off on your next order! Use code YUMMY")));
        assertEquals(Kind.PROMO, wa(chat("Swiggy", "Your cravings called")));
        assertEquals(Kind.PROMO, wa(chat("Amazon Pay India", "Get cashback on bill payments")));
        assertEquals(Kind.PROMO, wa(chat("Pothys Silks", "Diwali collection is here")));
    }

    @Test
    public void unknownBusinessesArePromotions() {
        assertEquals(Kind.PROMO, wa(chat("Sri Murugan Textiles", "New arrivals for Pongal")));
        assertEquals(Kind.PROMO, wa(chat("Apollo Hospitals", "Book your full body checkup")));
    }

    @Test
    public void numberWithMarketingIsPromotion() {
        assertEquals(Kind.PROMO, wa(chat("+91 98765 43210", "Mega sale! Upto 70% off. Shop now https://bit.ly/x")));
        assertEquals(Kind.PERSON, wa(chat("+91 98765 43210", "Hi, this is Suresh. Can you call me?")));
    }

    @Test
    public void otpsAndAlertsAreAutomated() {
        assertEquals(Kind.PROMO, wa(chat("Ravi", "123456 is your OTP. Do not share it with anyone")));
        assertTrue(SenderClassifier.isAutomated("Rs 500 debited from A/c XX1234"));
        assertTrue(SenderClassifier.isAutomated("Your order has been shipped"));
        assertFalse(SenderClassifier.isAutomated("Are you free tomorrow?"));
    }

    @Test
    public void smsSenderIds() {
        assertEquals(Kind.PROMO, SenderClassifier.classify(InboxApp.MESSAGES, chat("VM-HDFCBK", "Your statement is ready"), null));
        assertEquals(Kind.PROMO, SenderClassifier.classify(InboxApp.MESSAGES, chat("AX-AMAZON-S", "Big deals"), null));
        assertEquals(Kind.PROMO, SenderClassifier.classify(InboxApp.MESSAGES, chat("56767", "Recharge now"), null));
        assertEquals(Kind.PERSON, SenderClassifier.classify(InboxApp.MESSAGES, chat("Appa", "Call me"), null));
    }

    @Test
    public void groupsAreGroupsUnlessDealGroups() {
        assertEquals(Kind.GROUP, wa(group("Family", "Amma", "Dinner at 8")));
        assertEquals(Kind.GROUP, wa(group("College gang", "Priya", "Reunion on Sunday? 20% of us said yes")));
        assertEquals(Kind.PROMO, wa(group("Loot Deals Tamil", "Admin", "Flat 60% off on earbuds")));
        assertEquals(Kind.PROMO, wa(group("Tech News (channel)", null, "Phone launched")));
    }

    @Test
    public void groupWithOtpTextStaysGroup() {
        assertEquals(Kind.GROUP, wa(group("Family", "Appa", "What is the OTP for the gas booking?")));
    }

    @Test
    public void openedMessagesCount() {
        assertEquals(Kind.PROMO, SenderClassifier.classify(InboxApp.WHATSAPP, chat("Unknown", ""),
                List.of("Limited time offer! Flat 40% off. Shop now", "Reply STOP to unsubscribe")));
    }

    @Test
    public void emails() {
        assertEquals(Kind.PROMO, SenderClassifier.classify(InboxApp.GMAIL,
                email("Swiggy", "noreply@swiggy.in", "Your weekend treat", "50% off"), null));
        assertEquals(Kind.PROMO, SenderClassifier.classify(InboxApp.GMAIL,
                email("Medium Daily Digest", null, "Stories for you", "Top picks"), null));
        assertEquals(Kind.PROMO, SenderClassifier.classify(InboxApp.GMAIL,
                email("LinkedIn", null, "You appeared in 5 searches", "See who's looking"), null));
        assertEquals(Kind.PROMO, SenderClassifier.classify(InboxApp.OUTLOOK,
                email("Ravi", null, "Weekly newsletter", "Unsubscribe here. View in browser"), null));
        assertEquals(Kind.PERSON, SenderClassifier.classify(InboxApp.GMAIL,
                email("Ravi Kumar", "ravi.k@gmail.com", "Trip plan", "Can you check the dates and let me know?"), null));
        assertEquals(Kind.PERSON, SenderClassifier.classify(InboxApp.OUTLOOK,
                email("Meena Iyer", null, "Budget review", "Please send me the numbers by Friday"), null));
    }

    @Test
    public void senderNames() {
        assertEquals(SenderClassifier.Sender.BUSINESS, SenderClassifier.sender("HDFC Bank"));
        assertEquals(SenderClassifier.Sender.BUSINESS, SenderClassifier.sender("myntra.com"));
        assertEquals(SenderClassifier.Sender.NUMBER, SenderClassifier.sender("98765 43210"));
        assertEquals(SenderClassifier.Sender.PERSON, SenderClassifier.sender("Ravi Kumar"));
        assertEquals(SenderClassifier.Sender.PERSON, SenderClassifier.sender("Lakshmi"));
        assertEquals(SenderClassifier.Sender.PERSON, SenderClassifier.sender("Arun India")); // "india" alone is not a business
    }

    @Test
    public void scores() {
        assertEquals(0, SenderClassifier.score("Are you coming tonight?"));
        assertTrue(SenderClassifier.score("Mega sale! Flat 50% off. Shop now") >= 4);
        assertTrue(SenderClassifier.talks("Are you coming tomorrow?"));
        assertFalse(SenderClassifier.talks("New arrivals in store"));
    }
}
