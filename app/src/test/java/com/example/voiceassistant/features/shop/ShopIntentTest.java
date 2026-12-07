package com.example.voiceassistant.features.shop;

import static org.junit.Assert.*;

import org.junit.Test;

public class ShopIntentTest {
    private static ShopIntent i(String s) {
        return ShopIntent.parse(s);
    }

    private static void is(String phrase, ShopIntent.Type t) {
        ShopIntent x = i(phrase);
        assertNotNull(phrase, x);
        assertEquals(phrase, t, x.type);
    }

    private static void none(String phrase) {
        ShopIntent x = i(phrase);
        assertNull(phrase + " -> " + (x == null ? "" : x.type + " " + x.query), x);
    }

    @Test public void addToCartSwitch() {
        is("turn on add to cart", ShopIntent.Type.CART_ON);
        is("enable adding to the cart", ShopIntent.Type.CART_ON);
        is("add to cart on", ShopIntent.Type.CART_ON);
        is("turn off add to cart", ShopIntent.Type.CART_OFF);
        is("stop adding to the cart", ShopIntent.Type.CART_OFF);
        is("is add to cart on", ShopIntent.Type.CART_STATUS);
        is("add to cart", ShopIntent.Type.ADD_TO_CART);
        is("add it to my cart", ShopIntent.Type.ADD_TO_CART);
        assertFalse(ShopIntent.isFollowUp(i("turn on add to cart")));
    }

    @Test public void compare() {
        ShopIntent x = i("I need to purchase a Poco M8 phone");
        assertEquals(ShopIntent.Type.COMPARE, x.type);
        assertEquals("poco m8 phone", x.query);
        assertEquals("poco m8", i("compare prices for Poco M8").query);
        assertEquals("poco m8", i("compare poco m8 prices").query);
        assertEquals("mangaldeep agarbatti", i("cheapest mangaldeep agarbatti").query);
        assertEquals(Ranker.Sort.PRICE, i("cheapest mangaldeep agarbatti").sort);
        x = i("is the poco m8 cheaper on meesho");
        assertEquals(ShopIntent.Type.COMPARE, x.type);
        assertEquals(Platform.MEESHO, x.platform);
        assertEquals("poco m8", x.query);
        is("where can I buy a poco m8 cheaper", ShopIntent.Type.COMPARE);
        is("check the price of boat airdopes on all shopping apps", ShopIntent.Type.COMPARE);
        is("I want to buy a samsung galaxy m15", ShopIntent.Type.COMPARE);
        is("find the cheapest iphone 15 cover", ShopIntent.Type.COMPARE);
        // Amazon is a known app now (open-only until verified); "isn't installed" comes from the scan plan, not the parser.
        assertEquals(Platform.AMAZON, i("compare prices for iphone 15 on amazon").platform);
        assertNull(i("compare prices for iphone 15 on amazon").missing);
        assertEquals(Platform.AMAZON, i("search poco m8 on amazon").platform);
        assertEquals(Platform.AMAZON, i("is the poco m8 cheaper on amazon").platform);
        assertEquals("bigbasket", i("compare prices for basmati rice on bigbasket").missing);
    }

    @Test public void orderFromOneApp() {
        ShopIntent x = i("order Mangaldeep agarbatti from Flipkart");
        assertEquals(ShopIntent.Type.ORDER, x.type);
        assertEquals(Platform.FLIPKART, x.platform);
        assertEquals("mangaldeep agarbatti", x.query);
        is("search poco m8 on shopsy", ShopIntent.Type.ORDER);
        assertEquals(Platform.SHOPSY, i("search poco m8 on shopsy").platform);
        is("order milk from blinkit", ShopIntent.Type.ORDER);
        is("buy a poco m8 from flipkart", ShopIntent.Type.ORDER);
        x = i("order a charger from amazon");
        assertNull(x.missing);
        assertEquals(Platform.AMAZON, x.platform);
    }

    @Test public void food() {
        ShopIntent x = i("I want a burger");
        assertEquals(ShopIntent.Type.FOOD, x.type);
        assertEquals("burger", x.query);
        assertEquals(Ranker.Sort.RATING, x.sort);
        assertEquals("biryani", i("best biryani near me").query);
        is("find burgers near me", ShopIntent.Type.FOOD);
        is("I feel like pizza", ShopIntent.Type.FOOD);
        is("search biryani on swiggy", ShopIntent.Type.FOOD);
        assertEquals(Platform.SWIGGY, i("search biryani on swiggy").platform);
        assertEquals(Platform.DOMINOS, i("order a pizza from dominos").platform);
        is("where can I get dosa near me", ShopIntent.Type.FOOD);
        is("what offers are running on swiggy", ShopIntent.Type.APP_OFFERS);
        assertEquals(Platform.SWIGGY, i("what offers are running on swiggy").platform);
        is("any offers on zomato", ShopIntent.Type.APP_OFFERS);
        is("dominos offers", ShopIntent.Type.APP_OFFERS);
        is("what offers on dominos today", ShopIntent.Type.APP_OFFERS);
    }

    @Test public void grocery() {
        is("buy my grocery list on blinkit", ShopIntent.Type.GROCERY);
        assertTrue(i("buy my grocery list on blinkit").buyList);
        assertEquals(Platform.BLINKIT, i("buy my grocery list on blinkit").platform);
        is("how much will my shopping list cost", ShopIntent.Type.GROCERY);
        assertFalse(i("how much will my shopping list cost").buyList);
        is("price my grocery list", ShopIntent.Type.GROCERY);
        is("order my groceries on blinkit", ShopIntent.Type.GROCERY);
    }

    @Test public void cards() {
        ShopIntent x = i("I have an HDFC Millennia credit card ending 1234");
        assertEquals(ShopIntent.Type.CARD_ADD, x.type);
        assertEquals("HDFC", x.card.bank);
        assertEquals(PayCard.Type.CREDIT, x.card.type);
        assertEquals("1234", x.card.last4);
        assertEquals("millennia", x.card.name.toLowerCase());
        x = i("add my SBI debit card ending 4321");
        assertEquals(PayCard.Type.DEBIT, x.card.type);
        assertEquals("SBI", x.card.bank);
        x = i("I have a RuPay credit card from Axis ending 5566");
        assertEquals("rupay", x.card.network.toLowerCase());
        assertEquals("5566", x.card.last4);
        x = i("I use PhonePe UPI");
        assertEquals(PayCard.Type.UPI, x.card.type);
        assertEquals("PhonePe", x.card.bank);
        x = i("I have an HDFC credit card");
        assertEquals("", x.card.last4);
        x = i("I have an HDFC credit card 4111 1111 1111 1111");
        assertTrue(x.sensitive);
        x = i("my icici credit card cvv is 123");
        assertTrue(x.sensitive);
        is("my cards", ShopIntent.Type.CARD_LIST);
        is("what cards do I have", ShopIntent.Type.CARD_LIST);
        x = i("remove my SBI debit card");
        assertEquals(ShopIntent.Type.CARD_REMOVE, x.type);
        assertEquals("sbi", x.removeBank);
        assertEquals(PayCard.Type.DEBIT, x.removeType);
        is("forget my hdfc card", ShopIntent.Type.CARD_REMOVE);
        is("which card should I use", ShopIntent.Type.WHICH_CARD);
        is("any offers for my cards", ShopIntent.Type.WHICH_CARD);
        is("which card gives the best offer", ShopIntent.Type.WHICH_CARD);
        is("use the cards from my messages", ShopIntent.Type.CARD_SEED);
    }

    @Test public void followUps() {
        assertEquals(Ranker.Sort.PRICE, i("sort by price").sort);
        assertEquals(Ranker.Sort.RATING, i("sort by rating").sort);
        assertEquals(Ranker.Sort.FAST, i("sort by fastest delivery").sort);
        is("search another one", ShopIntent.Type.ANOTHER);
        is("open the flipkart one", ShopIntent.Type.OPEN_PICK);
        assertEquals(Platform.FLIPKART, i("open the flipkart one").platform);
        is("add it to my cart", ShopIntent.Type.ADD_TO_CART);
        is("open my cart", ShopIntent.Type.OPEN_CART);
        is("which is the cheapest", ShopIntent.Type.SORT);
    }

    @Test public void mustNotMatch() {
        for (String s : new String[]{
                "add milk to my shopping list", "what is on my shopping list", "read my shopping list", "I bought rice", "what did I pay for rice",
                "what is the price of gold", "price of tcs share", "tcs share price", "search for python tutorials on google", "search cats on youtube",
                "what is a burger", "how do I make a burger", "tell me a joke", "remind me to buy milk", "I need to buy milk",
                "how much did I spend on food", "play burger song", "cheapest flight to delhi", "cheapest petrol near me", "compare tcs and infosys",
                "order food", "order biryani on swiggy", "order a pizza", "book a cab", "what's my credit card bill", "my credit card limit",
                "I lost my credit card", "what is my hdfc card number", "call my card company", "remove my name from the list", "what offers are there on my sim",
                "delete my money book", "open flipkart", "open swiggy", "weather today", "what can you do", "stop", "cancel", "no", "yes",
                "what's the best phone", "add rice to my grocery list", "clear my shopping list", "how much is my grocery bill", "my balance",
                "I want a coffee break", "I want to eat", "tell me about pizza history", "what is the cheapest way to travel to chennai"}) {
            none(s);
        }
    }

    @Test public void captureCommandIsNarrow() {
        assertEquals(ShopIntent.Type.CAPTURE, i("capture the shop screen").type);
        assertEquals(ShopIntent.Type.CAPTURE, i("capture screen tree").type);
        assertEquals(ShopIntent.Type.CAPTURE, i("capture the offer page").type);
        ShopIntent x = i("capture the screen");
        assertTrue(x == null || x.type != ShopIntent.Type.CAPTURE);
        x = i("take a screenshot");
        assertTrue(x == null || x.type != ShopIntent.Type.CAPTURE);
    }

    @Test public void amazonPayIsNotTheAmazonShop() {
        assertNull(Platform.named("i have an amazon pay icici card"));
        assertEquals(Platform.AMAZON, Platform.named("search it on amazon"));
    }
}
