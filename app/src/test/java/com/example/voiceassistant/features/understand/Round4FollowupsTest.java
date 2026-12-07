package com.example.voiceassistant.features.understand;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** BUG-19: follow-ups through the sentence as the router really sees it (normalised and cleaned), not the hand-written canonical forms. */
public class Round4FollowupsTest {
    private static String routed(String spoken) {
        return Understand.asRouted(spoken);
    }

    private static String followUp(String first, String second) {
        Followups f = new Followups();
        f.remember(routed(first), 0);
        return f.resolve(routed(second), 1000);
    }

    @Test
    public void andInfosysAfterAPriceQuestion() {
        assertEquals("infosys share price", followUp("what's TCS trading at", "and Infosys?"));
        assertEquals("infosys share price", followUp("price of TCS share", "and Infosys?"));
        assertEquals("infosys share price", followUp("what is the share price of TCS", "what about Infosys?"));
        assertEquals("infosys share price", followUp("TCS stock price", "and Infosys"));
        assertEquals("infosys share price", followUp("TCS share price", "and Infosys?"));
    }

    @Test
    public void andMumbaiAfterTheWeather() {
        assertEquals("what is the weather in mumbai", followUp("what's the weather", "and Mumbai?"));
        assertEquals("what is the weather in mumbai", followUp("weather in Chennai", "and Mumbai?"));
    }

    @Test
    public void andSbiAfterABalance() {
        assertEquals("balance in sbi", followUp("what's my balance", "and SBI?"));
        assertEquals("balance in sbi", followUp("balance in HDFC", "and SBI?"));
    }
}
