package com.example.voiceassistant.features.understand;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class FollowupsTest {
    @Test
    public void aStockFollowUpKeepsTheQuestion() {
        Followups f = new Followups();
        f.remember("tcs share price", 1000);
        assertEquals("infosys share price", f.resolve("and infosys", 2000));
        assertEquals("tata power share price", f.resolve("what about tata power?", 3000));
        f.remember("how is reliance doing", 4000);
        assertEquals("how is itc doing", f.resolve("how about itc", 5000));
    }

    @Test
    public void weatherAndBalanceFollowUps() {
        Followups f = new Followups();
        f.remember("what is the weather in chennai", 0);
        assertEquals("what is the weather in mumbai", f.resolve("and mumbai", 1000));
        f.remember("balance in hdfc", 2000);
        assertEquals("balance in sbi", f.resolve("and sbi", 3000));
    }

    @Test
    public void daysAndPronounsAreLeftToOthers() {
        Followups f = new Followups();
        f.remember("tcs share price", 0);
        assertNull(f.resolve("and tomorrow", 1000));
        assertNull(f.resolve("what about it", 1000));
        assertNull(f.resolve("and now", 1000));
        assertNull(f.resolve("and 3000", 1000));
        assertNull(f.resolve("tell me a joke", 1000));
        assertNull(f.resolve("and the one before that is a very long subject", 1000));
    }

    @Test
    public void staleOrUnknownContextGivesNothing() {
        Followups f = new Followups();
        assertNull(f.resolve("and infosys", 0));
        f.remember("call ravi", 0);
        assertNull(f.resolve("and infosys", 1000));
        f.remember("tcs share price", 0);
        assertNull(f.resolve("and infosys", Followups.WINDOW_MS + 1));
    }
}
