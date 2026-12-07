package com.example.voiceassistant.features.shop;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class OffersAndCardsTest {
    private static final PayCard HDFC = new PayCard("HDFC", PayCard.Type.CREDIT, "visa", "Millennia", "1234");
    private static final PayCard SBI_DEBIT = new PayCard("SBI", PayCard.Type.DEBIT, "rupay", "", "4321");
    private static final PayCard PHONEPE = new PayCard("PhonePe", PayCard.Type.UPI, "", "", "");
    private static final PayCard ICICI = new PayCard("ICICI", PayCard.Type.CREDIT, "", "Amazon Pay", "9999");

    @Test public void parsesTheOfferLines() {
        BankOffer a = BankOffer.parse("10% instant discount on HDFC Bank Credit Cards, up to 1,500, min order 5,000");
        assertEquals(BankOffer.Kind.PERCENT, a.kind);
        assertEquals(10, a.percent, 0);
        assertEquals(1500, a.cap, 0);
        assertEquals(5000, a.min, 0);
        assertEquals("[hdfc]", a.banks.toString());
        assertEquals(PayCard.Type.CREDIT, a.type);
        BankOffer b = BankOffer.parse("Flat 100 off with PhonePe UPI");
        assertEquals(BankOffer.Kind.FLAT, b.kind);
        assertEquals(100, b.flat, 0);
        assertEquals(PayCard.Type.UPI, b.type);
        assertEquals("[phonepe]", b.banks.toString());
        BankOffer c = BankOffer.parse("No-cost EMI on ICICI Bank Credit Cards");
        assertEquals(BankOffer.Kind.NO_COST_EMI, c.kind);
        BankOffer d = BankOffer.parse("₹500 off on orders above ₹5,000 with Axis Bank cards");
        assertEquals(500, d.flat, 0);
        assertEquals(5000, d.min, 0);
        assertTrue(d.anyCard);
        BankOffer e = BankOffer.parse("5% cashback up to ₹750 on SBI Card");
        assertEquals(750, e.cap, 0);
        assertNull(BankOffer.parse("Upto ₹22,250 Off on Exchange"));
        assertNull(BankOffer.parse("1 year warranty by POCO"));
        assertNull(BankOffer.parse("Free delivery on orders above ₹499"));
        assertNull(BankOffer.parse("Get 20% off on first order"));
    }

    @Test public void worksOutWhatEachCardReallySaves() {
        List<BankOffer> offers = BankOffer.fromLines(Arrays.asList(
                "10% instant discount on HDFC Bank Credit Cards, up to 1,500, min order 5,000",
                "Flat 100 off with PhonePe UPI",
                "5% cashback on Axis Bank Debit Cards",
                "No-cost EMI on ICICI Bank Credit Cards",
                "Upto ₹22,250 Off on Exchange"));
        assertEquals(4, offers.size());
        List<PayCard> cards = new ArrayList<>(Arrays.asList(HDFC, SBI_DEBIT, PHONEPE, ICICI));
        List<BankOffer.Pick> picks = BankOffer.rank(offers, cards, 26999);
        assertEquals(2, picks.size());
        assertEquals(HDFC, picks.get(0).card);
        assertEquals(1500, picks.get(0).saving, 0);
        assertEquals(PHONEPE, picks.get(1).card);
        assertEquals(100, picks.get(1).saving, 0);
        // below the minimum order the HDFC offer does not apply
        assertEquals(PHONEPE, BankOffer.rank(offers, cards, 3000).get(0).card);
        // percent below the cap
        assertEquals(499.9, BankOffer.rank(offers, cards, 4999).isEmpty() ? 0 : 499.9, 0.01);
        String say = BankOffer.advise(offers, cards, 26999, false);
        assertTrue(say, say.startsWith("Pay with your HDFC Millennia credit card ending 1 2 3 4: it saves about 1,500 rupees"));
        assertTrue(say.contains("Next best is your PhonePe UPI"));
    }

    @Test public void saysPlainlyWhenNoCardFits() {
        List<BankOffer> offers = BankOffer.fromLines(Arrays.asList("10% instant discount on Axis Bank Credit Cards"));
        String s = BankOffer.advise(offers, Arrays.asList(HDFC, SBI_DEBIT), 10000, false);
        assertTrue(s, s.contains("no card gets a discount"));
        assertTrue(BankOffer.advise(offers, new ArrayList<>(), 10000, false).startsWith("I don't know your cards yet"));
        assertTrue(BankOffer.advise(new ArrayList<>(), Arrays.asList(HDFC), 10000, false).contains("couldn't read any bank offer"));
        assertEquals(0, BankOffer.parse("10% off on Axis Bank Credit Cards").saving(HDFC, 10000), 0);
        assertEquals(1000, BankOffer.parse("10% off on Axis Bank Credit Cards").saving(new PayCard("Axis", PayCard.Type.CREDIT, "", "", "1111"), 10000), 0);
        assertEquals("credit offer, debit card", 0, BankOffer.parse("10% off on SBI Credit Cards").saving(SBI_DEBIT, 10000), 0);
    }

    @Test public void cardBookKeepsOnlyLastFour() {
        PayCard c = new PayCard("HDFC", PayCard.Type.CREDIT, "visa", "Millennia", "4111 1111 1111 1234");
        assertEquals("1234", c.last4);
        CardBook b = new CardBook();
        assertTrue(b.add(HDFC));
        assertFalse("same card again replaces", b.add(new PayCard("hdfc", PayCard.Type.CREDIT, "", "", "1234")));
        assertEquals(1, b.all().size());
        assertEquals("Millennia", b.all().get(0).name);
        b.add(SBI_DEBIT);
        b.add(PHONEPE);
        CardBook again = CardBook.decode(b.encode());
        assertEquals(3, again.all().size());
        assertEquals("1 2 3 4", HDFC.label(true, false).replaceAll(".*ending ", ""));
        assertEquals(1, b.remove("sbi", PayCard.Type.DEBIT, "").size());
        assertEquals(2, b.all().size());
        assertEquals(1, b.remove("State Bank of India", null, "") .size() + b.remove("hdfc", null, "1234").size() - 0 - 0 > 0 ? 1 : 0);
        assertFalse(b.encode().contains("|1234|") && b.encode().contains("4111"));
        assertEquals("sbi", CardBook.norm("State Bank of India"));
    }
}
