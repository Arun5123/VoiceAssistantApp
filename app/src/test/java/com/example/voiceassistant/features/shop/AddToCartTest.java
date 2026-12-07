package com.example.voiceassistant.features.shop;

import static org.junit.Assert.*;

import org.junit.Test;

/** The add-to-cart step on real product pages: only Add to cart is ever found or pressed, and the report never over-claims. */
public class AddToCartTest {
    private static Node n(String text, String desc, boolean clickable, Node parent) {
        Node x = new Node();
        x.text = text;
        x.desc = desc;
        x.clickable = clickable;
        if (parent != null) parent.add(x);
        return x;
    }

    @Test public void flipkartPageFindsAddToCartAndSeesItCannotBeDelivered() {
        Node page = Fixtures.load("fk_item_nodeliver");
        Node add = CartCheck.findAdd(page);
        assertNotNull(add);
        assertEquals("Add to cart", add.label());
        assertTrue(CartCheck.cannotBuy(page));
        assertEquals(2, CartCheck.cartCount(Platform.FLIPKART, Fixtures.load("fk_scroll1")));
    }

    @Test public void meeshoPageHasBothButtonsAndOnlyAddIsFound() {
        Node page = Fixtures.load("me_item");
        Node add = CartCheck.findAdd(page);
        assertNotNull(add);
        assertTrue(add.label().equalsIgnoreCase("Add to Cart"));
        assertFalse(CartCheck.cannotBuy(page));
        assertEquals(2, CartCheck.cartCount(Platform.MEESHO, page));
        // Buy Now exists on the page but is never the node found, and the press guard refuses it
        boolean buy = false;
        for (Node x : page.all()) if (x.label().equals("Buy Now")) {
            buy = true;
            assertFalse(ShopScreen.tapSafe(x));
            assertNotSame(x, add);
        }
        assertTrue(buy);
    }

    @Test public void buyPayAndCheckoutLabelsAreNeverPressed() {
        for (String label : new String[]{"Buy Now", "Buy at ₹12,249, EMI @ ₹4,201 x 3m", "Place Order", "Pay now", "Proceed to checkout", "Continue to payment", "Add to cart and buy"}) {
            Node b = n(label, "", true, null);
            assertFalse(label, ShopScreen.tapSafe(b));
            Node root = new Node();
            root.add(b);
            assertNull(label, CartCheck.findAdd(root));
        }
        // a bare "Add" (warranty, gift wrap) is not taken on a product page
        Node root = new Node();
        n("Add", "", true, root);
        assertNull(CartCheck.findAdd(root));
    }

    @Test public void verifyUsesTheCartCountOrGoToCart() {
        Node before = new Node();
        Node badge = n("", "2", true, before);
        badge.top = 87; badge.right = 705;
        Node after = new Node();
        Node badge2 = n("", "3", true, after);
        badge2.top = 87; badge2.right = 705;
        assertEquals(CartCheck.Result.ADDED, CartCheck.verify(Platform.FLIPKART, before, after));
        // unchanged count and the same button: pressed, not proven
        assertEquals(CartCheck.Result.PRESSED, CartCheck.verify(Platform.FLIPKART, before, before));
        // no badge, but the button became Go to cart
        Node b2 = new Node();
        n("Add to cart", "", true, b2);
        Node a2 = new Node();
        n("Go to cart", "", true, a2);
        assertEquals(CartCheck.Result.ADDED, CartCheck.verify(Platform.MEESHO, b2, a2));
        // a size sheet opened instead
        Node a3 = new Node();
        n("Select Size", "", false, a3);
        assertEquals(CartCheck.Result.NEEDS_CHOICE, CartCheck.verify(Platform.MEESHO, b2, a3));
    }

    @Test public void amazonResultsAreInsideAWebViewSoItStaysOpenOnly() {
        // the real Amazon search screen exposes its bar and tabs but none of the product cards
        Node page = Fixtures.load("am_search");
        assertTrue(Parsers.parse(Platform.AMAZON, page, Fixtures.NOW, Fixtures.IST).isEmpty());
        assertFalse(Platform.AMAZON.canRead());
        assertEquals(1, CartCheck.cartCount(Platform.AMAZON, page));
    }

    @Test public void reportsNeverOverClaim() {
        Offer o = new Offer(Platform.SHOPSY);
        o.title = "POCO M7 5G (Ocean Blue, 128 GB)";
        for (CartCheck.Result r : CartCheck.Result.values()) {
            for (boolean ta : new boolean[]{false, true}) {
                String s = AddReport.say(r, o, ta);
                assertFalse(s, s.contains("%") || s.contains("{") || s.contains("null") || s.contains("$"));
                assertTrue(s, s.contains("Shopsy"));
            }
        }
        assertTrue(AddReport.say(CartCheck.Result.ADDED, o, false).contains("only Add to cart"));
        assertTrue(AddReport.say(CartCheck.Result.PRESSED, o, false).contains("didn't show"));
        assertFalse(AddReport.say(CartCheck.Result.PRESSED, o, false).toLowerCase().startsWith("added"));
        assertTrue(AddReport.say(CartCheck.Result.UNAVAILABLE, o, false).contains("didn't add"));
        assertTrue(AddReport.wentThrough(CartCheck.Result.ADDED) && AddReport.wentThrough(CartCheck.Result.PRESSED));
        assertFalse(AddReport.wentThrough(CartCheck.Result.UNAVAILABLE));
        assertTrue(AddReport.outOfRange(9, 6, false).contains("1 to 6"));
    }
}
