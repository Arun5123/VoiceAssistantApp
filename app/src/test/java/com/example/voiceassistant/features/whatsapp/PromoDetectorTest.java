package com.example.voiceassistant.features.whatsapp;

import static com.example.voiceassistant.features.whatsapp.Samples.m;
import static com.example.voiceassistant.features.whatsapp.Samples.person;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

/** Promotions versus people, with realistic messages. */
public class PromoDetectorTest {

    private static Chat.Kind kind(String name, String... texts) {
        NotificationReaderServiceMessages msgs = new NotificationReaderServiceMessages(name, texts);
        Chat c = ChatBuilder.build(List.of(person(name, msgs.array)), WhatsAppCommand.Apps.ALL).get(0);
        return PromoDetector.classify(c);
    }

    /** Builds the message array for one sender. */
    private static final class NotificationReaderServiceMessages {
        final com.example.voiceassistant.services.NotificationReaderService.Message[] array;

        NotificationReaderServiceMessages(String name, String... texts) {
            array = new com.example.voiceassistant.services.NotificationReaderService.Message[texts.length];
            for (int i = 0; i < texts.length; i++) array[i] = m(name, texts[i], texts.length - i);
        }
    }

    @Test
    public void brandsAndShopsArePromotions() {
        assertEquals(Chat.Kind.PROMO, kind("Zomato", "Your cravings called 🍕 Get 60% off up to ₹120. Order now!"));
        assertEquals(Chat.Kind.PROMO, kind("Myntra", "Big Fashion Festival is LIVE. Up to 80% off on top brands"));
        assertEquals(Chat.Kind.PROMO, kind("HDFC Bank", "Your pre-approved personal loan of Rs 5,00,000 is ready"));
        assertEquals(Chat.Kind.PROMO, kind("Sri Murugan Stores", "Diwali special offers on all sweets, visit us today!"));
        assertEquals(Chat.Kind.PROMO, kind("Kumar Textiles", "New arrivals in silk sarees"));
    }

    @Test
    public void unknownNumbersWithMarketingWords() {
        assertEquals(Chat.Kind.PROMO, kind("+91 98400 12345",
                "Congratulations! You have won a free gift. Claim now at bit.ly/win123. Reply STOP to opt out"));
        assertEquals(Chat.Kind.PROMO, kind("+91 90000 11111", "Get instant loan up to Rs 2 lakh. Apply now. T&C apply"));
        // A stranger who simply talks is a person.
        assertEquals(Chat.Kind.PERSON, kind("+91 98765 43210", "Hi, this is Suresh from your college. Are you free tomorrow?"));
    }

    @Test
    public void friendsWithLinksOrSalesStayPeople() {
        assertEquals(Chat.Kind.PERSON, kind("Ravi", "Check this out https://youtu.be/dQw4w9WgXcQ"));
        assertEquals(Chat.Kind.PERSON, kind("Priya", "Myntra has a sale, shall we go shopping tomorrow?"));
        assertEquals(Chat.Kind.PERSON, kind("Karthik", "I got 50% off on my flight lol"));
        assertEquals(Chat.Kind.PERSON, kind("Amma", "Call me when you're free"));
        assertEquals(Chat.Kind.PERSON, kind("Deepa", "https://www.amazon.in/dp/B0C123 is this the one you wanted?"));
    }

    @Test
    public void aForwardedAdvertFromAContactIsAPromotion() {
        assertEquals(Chat.Kind.PROMO, kind("Suresh Uncle",
                "MEGA SALE 🔥🔥 Flat 70% OFF on all mobiles. Limited time offer! Shop now bit.ly/xyz T&C apply"));
    }

    @Test
    public void senderNames() {
        assertEquals(PromoDetector.Sender.BUSINESS, PromoDetector.sender("Swiggy"));
        assertEquals(PromoDetector.Sender.BUSINESS, PromoDetector.sender("Apollo Pharmacy"));
        assertEquals(PromoDetector.Sender.NUMBER, PromoDetector.sender("+91 98765 43210"));
        assertEquals(PromoDetector.Sender.PERSON, PromoDetector.sender("Ravi Kumar"));
        assertEquals(PromoDetector.Sender.PERSON, PromoDetector.sender("Amma"));
    }
    /** Reviewer: a contact saved by trade with a plain message is someone to answer; brands stay businesses. */
    @Test
    public void tradeNamedContactsWithPlainMessagesStayPeople() {
        assertEquals(Chat.Kind.PERSON, kind("Mani Travels", "Cab will be at your gate by 6"));
        assertEquals(Chat.Kind.PERSON, kind("Suresh Bank", "Sent the documents"));
        assertEquals(Chat.Kind.PROMO, kind("Mani Travels", "Special offer! Ooty package at Rs 4999. Book now"));
        assertEquals(Chat.Kind.PROMO, kind("Swiggy", "Your order is on the way"));
        assertEquals(Chat.Kind.PROMO, kind("HDFC Bank", "Your account statement is ready"));
        assertTrue(PromoDetector.brand("HDFC Bank"));
        assertFalse(PromoDetector.brand("Mani Travels"));
    }

    /** Reviewer: deal groups are promotions; a friends' group talking about a sale is still a group. */
    @Test
    public void dealGroupsVersusFriendsGroups() {
        Chat deals = ChatBuilder.build(List.of(Samples.group("Loot Deals Tamilnadu",
                m("Admin", "Flat 60% off on boAt earphones. Grab now amzn.to/abc", 3))), WhatsAppCommand.Apps.ALL).get(0);
        assertEquals(Chat.Kind.PROMO, PromoDetector.classify(deals));
        Chat friends = ChatBuilder.build(List.of(Samples.group("College Gang",
                m("Ravi", "Flipkart sale is live, 50% off on phones", 3), m("Karthik", "I'm buying one da", 2))),
                WhatsAppCommand.Apps.ALL).get(0);
        assertEquals(Chat.Kind.GROUP, PromoDetector.classify(friends));
    }
}
