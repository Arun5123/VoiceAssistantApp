package com.example.voiceassistant.features.shop;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

/**
 * The offer matcher on a REAL Flipkart product page: POCO M7 5G (₹12,499), captured read-only on 2026-11-16 with
 * .jarvis-work/batch12/stage/shop/capture-offer.sh (deep link + swipes, address redacted). fk_offer.xml = the "Bank offers"
 * part (PNB credit ₹750 off; Flipkart Axis credit ₹625 cashback; ICICI credit EMI ₹1,000 off), fk_offer_emi.xml = the "EMI
 * offers" part (ICICI credit EMI ₹1,000 off, SBI credit EMI ₹750 off, HDFC debit EMI with no discount, Flipkart EMI).
 */
public class OfferPageTest {
    private static final double PRICE = 12_499;
    private static final PayCard HDFC_CREDIT = new PayCard("HDFC", PayCard.Type.CREDIT, "", "Millennia", "1111");
    private static final PayCard AXIS_CREDIT = new PayCard("Axis", PayCard.Type.CREDIT, "", "Flipkart", "2222");
    private static final PayCard PNB_CREDIT = new PayCard("PNB", PayCard.Type.CREDIT, "", "", "4444");
    private static final PayCard SBI_DEBIT = new PayCard("SBI", PayCard.Type.DEBIT, "", "", "3333");
    private static final PayCard HDFC_DEBIT = new PayCard("HDFC", PayCard.Type.DEBIT, "", "", "5555");

    /** What ShopEngine.collectLines hands the matcher for one screen: the joined tiles, then every text line. */
    private static List<String> screenLines(String fixture) {
        Node page = Fixtures.load(fixture);
        List<String> lines = new ArrayList<>(OfferTiles.lines(page));
        for (String s : page.texts()) if (!lines.contains(s)) lines.add(s);
        return lines;
    }

    @Test public void tilesAreJoinedWithTheirBank() {
        assertEquals(Arrays.asList(
                "₹750 off on Punjab National Credit Card",
                "₹625 cashback on Flipkart Axis Credit Card",
                "₹1,000 off on ICICI Bank Credit Card EMI (3 months)",
                "₹750 off on SBI Credit Card EMI (3 months)"), OfferTiles.lines(Fixtures.load("fk_offer")));
        // Lower on the page: Flipkart EMI (no bank) and HDFC debit-card EMI with no discount: nothing to offer.
        assertTrue(OfferTiles.lines(Fixtures.load("fk_offer_emi")).isEmpty());
    }

    @Test public void realPagePicksTheRightCard() {
        List<BankOffer> offers = BankOffer.fromLines(screenLines("fk_offer"));
        assertEquals(750, offers.get(0).saving(PNB_CREDIT, PRICE), 0.01);
        assertEquals(625, offers.get(1).saving(AXIS_CREDIT, PRICE), 0.01);
        String said = BankOffer.advise(offers, Arrays.asList(HDFC_CREDIT, AXIS_CREDIT, PNB_CREDIT), PRICE, false, !Platform.FLIPKART.offerPageVerified());
        assertTrue(said, said.startsWith("Pay with your PNB credit card ending 4 4 4 4: it saves about 750 rupees"));
        assertTrue(said, said.contains("Next best is your Axis Flipkart credit card ending 2 2 2 2: 625 rupees."));
        assertFalse("Flipkart's page is verified: not an estimate", said.startsWith("Estimated"));
    }

    /** Before OfferTiles, "Credit Card • ₹1,000 off" alone counted for EVERY credit card: an HDFC card was told it saves ₹1,000. */
    @Test public void aTileHalfIsNotAnOfferForEveryCard() {
        List<BankOffer> offers = BankOffer.fromLines(screenLines("fk_offer"));
        for (BankOffer o : offers) assertEquals(o.line, 0, o.saving(HDFC_CREDIT, PRICE), 0.001);
        assertEquals("None of the offers running now fit your cards, so no card gets a discount on this.",
                BankOffer.advise(offers, Arrays.asList(HDFC_CREDIT, HDFC_DEBIT, SBI_DEBIT), PRICE, false, false));
        // The old reading of the same screen (text lines only) would have recommended the HDFC card.
        List<BankOffer> naive = new ArrayList<>();
        for (String s : Fixtures.load("fk_offer").texts()) {
            BankOffer o = BankOffer.parse(s);
            if (o != null) naive.add(o);
        }
        assertFalse(BankOffer.rank(naive, Collections.singletonList(HDFC_CREDIT), PRICE).isEmpty());
    }

    /** "5% Cashback | ₹1,500 Gift Vouchers, Flipkart Axis Bank Credit Card, Apply Now" advertises a new card: no saving. */
    @Test public void applyForACardPromoIsNotAnOffer() {
        List<BankOffer> offers = BankOffer.fromLines(screenLines("fk_offer_emi"));
        for (BankOffer o : offers) {
            assertEquals(o.line, 0, o.saving(AXIS_CREDIT, PRICE), 0.001);
            assertEquals(o.line, 0, o.saving(HDFC_DEBIT, PRICE), 0.001);
        }
    }

    /** Offer lines in the text shapes other pages use (not from a capture): still parsed, and marked estimated when asked. */
    @Test public void textShapedOfferLines() {
        List<String> lines = Arrays.asList(
                "Bank Offer",
                "5% cashback on Flipkart Axis Bank Credit Card upto ₹4,000 per statement quarter",
                "10% off up to ₹1,500 on HDFC Bank Credit Card EMI Txns, Min Txn Value: ₹5,000",
                "Get extra 20% off (price inclusive of cashback/coupon)");
        List<BankOffer> offers = BankOffer.fromLines(lines);
        assertEquals(2, offers.size());
        assertEquals(624.95, offers.get(0).saving(AXIS_CREDIT, PRICE), 0.01);
        assertEquals(1_249.9, offers.get(1).saving(HDFC_CREDIT, PRICE), 0.01);
        assertEquals("below the minimum", 0, offers.get(1).saving(HDFC_CREDIT, 4_000), 0.001);
        String said = BankOffer.advise(offers, Arrays.asList(AXIS_CREDIT, HDFC_CREDIT), PRICE, false, true);
        assertTrue(said, said.startsWith("Estimated: Pay with your HDFC"));
        assertTrue(said, said.endsWith("Check the discount on the payment page."));
        assertFalse(BankOffer.advise(offers, Arrays.asList(AXIS_CREDIT, HDFC_CREDIT), PRICE, false, false).startsWith("Estimated"));
        assertFalse("nothing to estimate when no card fits", BankOffer.advise(offers, Collections.singletonList(SBI_DEBIT), PRICE, false, true).startsWith("Estimated"));
    }

    @Test public void swiggyMenuPageGivesDishPrices() {
        List<Offer> menu = Parsers.swiggyMenu(Fixtures.load("sw_menu"));
        assertEquals(2, menu.size());
        assertEquals("Hyper Crunchy Chicken Burger", menu.get(0).title);
        assertEquals(308, menu.get(0).price, 0.001);
        assertEquals(4.4, menu.get(0).rating, 0.001);
        assertEquals(53, menu.get(0).ratingCount);
        assertEquals("BurgerMan", menu.get(0).seller);
        assertEquals(158, menu.get(1).price, 0.001);
        assertEquals(2, Dishes.matching(menu, "burger").size());
        assertTrue(Dishes.matching(menu, "biryani").isEmpty());
        String said = Dishes.say(menu, false);
        assertTrue(said, said.startsWith("BurgerMan: Hyper Crunchy Chicken Burger "));
        assertTrue(said, said.contains("308, 4.4 stars; Classic Chicken Burger "));
        // The menu page is not a results page: the restaurant-list reader gives nothing for it (no wrong rows).
        assertTrue(Parsers.parse(Platform.SWIGGY, Fixtures.load("sw_menu"), Fixtures.NOW, Fixtures.IST).isEmpty());
    }
}
