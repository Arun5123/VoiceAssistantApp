package com.example.voiceassistant.features;

import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Shopping, food and card phrases reach ShopFeature; everything next to them keeps the owner it had without it. */
public class Batch11ShopRoutingTest {
    private static final List<String> OURS = Arrays.asList(
            "I need to purchase a Poco M8 phone", "compare prices for Poco M8", "compare Poco M8 prices", "cheapest Mangaldeep agarbatti", "is the Poco M8 cheaper on Meesho",
            "order Mangaldeep agarbatti from Flipkart", "search Poco M8 on Shopsy", "order milk from Blinkit", "buy a charger from Flipkart", "I want to buy a Samsung Galaxy M15",
            "I want a burger", "best biryani near me", "find burgers near me", "I feel like pizza", "search biryani on Swiggy", "order a pizza from Dominos",
            "what offers are running on Swiggy", "any offers on Zomato", "Dominos offers",
            "buy my grocery list on Blinkit", "how much will my shopping list cost", "price my grocery list", "order my groceries on Blinkit",
            "I have an HDFC Millennia credit card ending 1234", "add my SBI debit card ending 4321", "I use PhonePe UPI", "my cards", "what cards do I have",
            "remove my SBI debit card", "which card should I use", "any offers for my cards", "which card gives the best offer", "use the cards from my messages");

    private static final List<String> NEIGHBOURS = Arrays.asList(
            "add milk to my shopping list", "add rice to my grocery list", "what is on my shopping list", "read my shopping list", "clear my shopping list", "I bought rice",
            "what did I pay for rice", "note the price of rice 62 rupees a kilo", "what is the price of gold", "gold rate today", "TCS share price", "how is TCS doing",
            "search for python tutorials on google", "search cats on youtube", "what is a burger", "how do I make a burger", "tell me a joke", "remind me to buy milk",
            "I need to buy milk", "remind me to order food", "how much did I spend on food", "play burger song", "cheapest flight to Delhi", "compare TCS and Infosys",
            "order food", "order biryani on Swiggy", "order a pizza", "order a burger", "book a cab", "open Flipkart", "open Swiggy", "open Zomato", "open Blinkit",
            "what's my credit card bill", "my credit card limit", "I lost my credit card", "what is my HDFC card number", "save my PAN card", "block my debit card",
            "how much is my credit card bill", "when is my HDFC card bill due", "I paid my HDFC card bill", "weather today", "what can you do", "stop", "cancel", "yes", "no",
            "what's the best phone", "my balance", "what's my balance", "bank balance", "delete my notes", "show my messages", "open my money book",
            "what is the capital of France", "what's the weather", "my bills", "any bills due", "read my messages", "who owes me", "split 2400 between Ravi, Priya and me",
            "I want a coffee break", "tell me about pizza history", "what is the cheapest way to travel to Chennai", "sort my messages", "sort my photos",
            "search for the best restaurants", "where is the nearest restaurant", "what is the price of petrol", "show my reminders", "show my notes",
            "what offers do I have on my sim", "any new offers", "how do I pay with a credit card", "which bank is best", "what is a credit card", "credit card tips",
            "I want to buy a house", "I want to purchase gold", "buy bitcoin", "buy 10 TCS shares", "order a cab", "call my card company");

    private static String owner(String spoken, String skip) {
        String command = Batch9CollisionTest.prepare(spoken);
        for (boolean early : new boolean[] {true, false}) {
            for (Feature f : FeatureRegistry.all()) {
                if (f.overridesBuiltIns() != early || (skip != null && f.getClass().getSimpleName().equals(skip))) continue;
                if (f.matches(command)) return f.getClass().getSimpleName();
            }
        }
        return "-";
    }

    @Test
    public void shopPhrasesReachShop() {
        List<String> problems = new ArrayList<>();
        for (String s : OURS) {
            String got = owner(s, null);
            if (!got.equals("ShopFeature")) problems.add("'" + s + "': expected ShopFeature but got " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " routing problems:\n" + String.join("\n", problems));
    }

    @Test
    public void neighboursKeepTheirOwner() {
        List<String> problems = new ArrayList<>();
        for (String s : NEIGHBOURS) {
            String got = owner(s, null), before = owner(s, "ShopFeature");
            if (!got.equals(before)) problems.add("'" + s + "': was " + before + " but now " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " stolen:\n" + String.join("\n", problems));
    }

    @Test
    public void everydayCommandsAreNotStolen() {
        List<String> problems = new ArrayList<>();
        for (String s : Batch9CollisionTest.COMMON) {
            String got = owner(s, null), before = owner(s, "ShopFeature");
            if (!got.equals(before)) problems.add("'" + s + "': was " + before + " but now " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " stolen:\n" + String.join("\n", problems));
    }

    /** Follow-ups only belong to the shop right after a search. */
    @Test
    public void followUpsNeedAFreshSearch() {
        com.example.voiceassistant.features.shop.ShopSession.clear();
        for (String s : new String[] {"sort by price", "search another one", "add it to my cart", "open the Flipkart one", "add number 2 to the cart", "add the second one to my cart"}) {
            if (owner(s, null).equals("ShopFeature")) fail("'" + s + "' taken with no search");
        }
    }
}
