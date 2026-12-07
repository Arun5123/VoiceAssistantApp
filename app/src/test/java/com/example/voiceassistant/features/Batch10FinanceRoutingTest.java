package com.example.voiceassistant.features;

import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Batch 10 finance features (shares, interest schemes, bill planner): their phrases reach them
 * through the real registry order, and they take nothing that belonged to an older feature, a
 * built-in command or the web answers.
 */
public class Batch10FinanceRoutingTest {

    private static final Set<String> NEW = new HashSet<>(Arrays.asList("InvestFeature", "SchemesFeature", "BillPlanFeature"));

    private static final Map<String, String> OURS = new LinkedHashMap<>();

    private static void p(String owner, String... phrases) {
        for (String s : phrases) OURS.put(s, owner);
    }

    static {
        p("InvestFeature", "how is Reliance doing", "TCS share price", "Nifty today", "how is the market", "what's the share price of Infosys",
                "add Infosys to my watchlist", "remove ITC from my watchlist", "how is my watchlist", "clear my watchlist",
                "I bought 10 TCS at 3500", "I sold 5 TCS at 3800", "I bought 10 shares of Infosys at 1,520 rupees", "how is my portfolio",
                "remove TCS from my portfolio", "any dividends coming", "when is the ITC dividend", "dividend yield of Coal India",
                "any investment ideas", "where should I invest", "buy 10 shares of TCS", "stop dividend alerts", "Sensex",
                "how is HDFC Bank doing", "SBI share price");
        p("SchemesFeature", "best interest scheme", "best FD rates", "PPF interest rate", "where should I keep 1 lakh for 1 year",
                "SBI FD rate", "which scheme gives the highest interest", "how much will 1 lakh become in NSC", "my FD gives 6.5 percent",
                "update the PPF rate to 7.2 percent", "where should I invest 2 lakhs for 3 years", "post office FD interest rate");
        p("BillPlanFeature", "plan my bills this month", "can I afford my bills", "bill planner",
                "which bill should I pay first", "my salary comes on the 1st",
                "my salary is 60000 and comes on the 1st");
    }

    /** Phrases next to the new features that keep their old owner ("-" = no feature: built-in or web answer). */
    private static final Map<String, String> KEPT = new LinkedHashMap<>();

    private static void k(String owner, String... phrases) {
        for (String s : phrases) KEPT.put(s, owner);
    }

    static {
        k("BillDueFeature", "stop bill alerts", "when is my electricity bill due");
        // P16a bills merge: one bills answer
        k("BillCardsFeature", "any bills due this week", "any bills due next week", "is any bill due today", "any bills due", "my bills",
                "upcoming bills", "pay my bills", "what bills are due this week", "what bills are due this month", "what do I have to pay this month");
        k("BillCheckFeature", "did I pay my electricity bill");
        k("ExpensesFeature", "how much did I spend today", "how much did I spend on food this month", "when is my credit card bill due");
        k("MoneyFeature", "I spent 250 rupees on lunch", "got 5000 salary", "my balance this month", "set my monthly budget to 20000",
                "I bought milk for 50 rupees", "I bought 2 shirts for 1500", "my salary is 60000");
        k("ListsFeature", "add milk and bread to my shopping list", "what's on my shopping list", "clear my shopping list");
        k("SubscriptionsFeature", "what subscriptions do I have", "how much do I spend on subscriptions", "stop tracking Netflix");
        k("UpiPayFeature", "pay Ravi 200");
        k("-", "gold rate today", "dollar rate", "petrol price", "how is Ravi doing", "what is a dividend", "what is PPF", "what is Paytm",
                "home loan interest rate", "is the iPhone in stock", "who is the CEO of TCS", "tell me about Infosys",
                "add this movie to my watchlist", "buy milk", "plan a trip to Ooty", "can I afford a car", "what is the repo rate",
                "how is the weather", "open Paytm", "open Zomato", "today's news", "cricket score", "what is the interest rate");
    }

    private static String owner(String spoken) {
        return Batch9CollisionTest.firstMatch(Batch9CollisionTest.prepare(spoken)).replace("(early)", "");
    }

    @Test
    public void financePhrasesReachTheirFeature() {
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, String> e : OURS.entrySet()) {
            String got = owner(e.getKey());
            if (!got.equals(e.getValue())) problems.add("'" + e.getKey() + "': expected " + e.getValue() + " but got " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " routing problems:\n" + String.join("\n", problems));
    }

    @Test
    public void neighbouringPhrasesKeepTheirOwner() {
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, String> e : KEPT.entrySet()) {
            String got = owner(e.getKey());
            if (!got.equals(e.getValue())) problems.add("'" + e.getKey() + "': expected " + e.getValue() + " but got " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " routing problems:\n" + String.join("\n", problems));
    }

    @Test
    public void commonCommandsAreNotStolenByFinanceFeatures() {
        List<String> problems = new ArrayList<>();
        for (String s : Batch9CollisionTest.COMMON) {
            String got = owner(s);
            if (NEW.contains(got)) problems.add("'" + s + "' taken by " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " stolen:\n" + String.join("\n", problems));
    }
}
