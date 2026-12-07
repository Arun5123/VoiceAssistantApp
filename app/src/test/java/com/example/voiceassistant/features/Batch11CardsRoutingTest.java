package com.example.voiceassistant.features;

import static org.junit.Assert.fail;

import com.example.voiceassistant.features.cards.CardsFeature;

import org.junit.After;
import org.junit.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The cards feature's phrases reach it through the real registry order and take nothing that belonged to others. */
public class Batch11CardsRoutingTest {
    private static String owner(String spoken) {
        return Batch9CollisionTest.firstMatch(Batch9CollisionTest.prepare(spoken)).replace("(early)", "");
    }

    @After
    public void reset() {
        CardsFeature.setShowingForTest(null);
    }

    private static void check(Map<String, String> want, List<String> problems) {
        for (Map.Entry<String, String> e : want.entrySet()) {
            String got = owner(e.getKey());
            if (!got.equals(e.getValue())) problems.add("'" + e.getKey() + "': expected " + e.getValue() + " but got " + got);
        }
    }

    @Test
    public void cardPhrasesReachCardsFeature() {
        Map<String, String> m = new LinkedHashMap<>();
        for (String s : new String[] {"show that again", "show me the details", "show it again", "show the card again", "stop showing pop ups", "turn off pop ups",
                "show pop ups again", "turn on pop ups", "show my portfolio in detail", "portfolio details", "show my watchlist details", "watchlist in detail"})
            m.put(s, "CardsFeature");
        List<String> problems = new ArrayList<>();
        check(m, problems);
        if (!problems.isEmpty()) fail(String.join("\n", problems));
    }

    @Test
    public void closeItOnlyWhilePopupIsOpen() {
        List<String> problems = new ArrayList<>();
        CardsFeature.setShowingForTest(true);
        Map<String, String> open = new LinkedHashMap<>();
        for (String s : new String[] {"close it", "close the card", "close the pop up", "dismiss it"}) open.put(s, "CardsFeature");
        check(open, problems);
        CardsFeature.setShowingForTest(false);
        for (String s : new String[] {"close it", "close the card", "dismiss it"}) {
            String got = owner(s);
            if (got.equals("CardsFeature")) problems.add("'" + s + "' taken by cards with no pop-up open");
        }
        if (!problems.isEmpty()) fail(String.join("\n", problems));
    }

    @Test
    public void neighboursKeepTheirOwner() {
        Map<String, String> k = new LinkedHashMap<>();
        for (String s : new String[] {"how is my portfolio", "how is my watchlist", "how is TCS doing", "TCS share price", "how is the market"}) k.put(s, "InvestFeature");
        k.put("analyse TCS", "FundFeature");
        k.put("when are TCS results", "TraderFeature");
        k.put("what can you do", "PersonaFeature");
        for (String s : new String[] {"close the door", "show me the weather", "show my photos", "show me the time", "close the app", "close whatsapp", "show details of the bill"}) {
            String got = owner(s);
            if (got.equals("CardsFeature")) fail("'" + s + "' stolen by CardsFeature");
        }
        List<String> problems = new ArrayList<>();
        check(k, problems);
        if (!problems.isEmpty()) fail(String.join("\n", problems));
    }
}
