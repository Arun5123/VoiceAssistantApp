package com.example.voiceassistant.features.subscriptions;

import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.answers.QueryRewriter;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.FeatureRegistry;
import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Batch 9 money phrases (subscriptions, split bills, did-I-pay) reach their feature through the
 * whole registry, and nearby phrases of other features are not taken.
 */
public class MoneyRoutingTest {
    static String prepare(String spoken) {
        String normalized = TextMatcher.normalize(spoken.replaceAll("(?<=\\d),(?=\\d)", "")).replace(" dot ", ".");
        return QueryRewriter.clean(normalized);
    }

    static String firstMatch(String command) {
        for (boolean early : new boolean[]{true, false}) {
            for (Feature f : FeatureRegistry.all()) {
                if (f.overridesBuiltIns() != early) continue;
                if (f.matches(command)) return f.getClass().getSimpleName();
            }
        }
        return null;
    }

    private static final Map<String, String> PHRASES = new LinkedHashMap<>();

    private static void p(String owner, String... phrases) {
        for (String s : phrases) PHRASES.put(s, owner);
    }

    static {
        p("SubscriptionsFeature", "What subscriptions do I have?", "How much do I spend on subscriptions?",
                "list my recurring payments", "when does Netflix renew", "any renewals this week", "stop tracking Netflix",
                "I cancelled Spotify", "start tracking Netflix again", "stop subscription alerts", "cancel my Netflix subscription");
        p("SplitBillFeature", "Split 2,400 between Ravi, Priya and me", "split 1,500 dinner, I paid, Ravi had extra 300",
                "split the bill", "split 2400 four ways", "who owes me money?", "how much does Ravi owe me", "Ravi paid me back",
                "Ravi paid me back 500", "I paid Kumar back", "do I owe anyone");
        p("BillCheckFeature", "Did I pay the EB bill?", "did I pay the electricity bill", "have I paid the gas bill",
                "did I pay the water bill", "did I pay the broadband bill", "did I pay my phone bill", "did I pay the rent",
                "did I pay my credit card bill", "is the TNEB bill paid", "did I pay the LIC premium");
        p("ExpensesFeature", "how much did I spend on Netflix", "how much did I spend on food this month",
                "when is my credit card bill due", "how much is my credit card bill");
        p("BillDueFeature", "when is my electricity bill due");
        p("BillCardsFeature", "any bills due this week"); // P16a bills merge
        p("UpiPayFeature", "pay Ravi 200", "send 500 rupees to Amma");
        p("PhoneFeature|DeviceEarlyFeature", "split screen");
        p("FollowUpFeature", "who owes me", "what am I waiting for");
    }

    @Test
    public void moneyPhrasesReachTheirFeature() {
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, String> e : PHRASES.entrySet()) {
            String got = firstMatch(prepare(e.getKey()));
            boolean ok = false;
            for (String want : e.getValue().split("\\|")) if (want.equals(got)) ok = true;
            if (!ok) problems.add("'" + e.getKey() + "': expected " + e.getValue() + " but got " + got);
        }
        assertTrue(problems.size() + " routing problems:\n" + String.join("\n", problems), problems.isEmpty());
    }
}
