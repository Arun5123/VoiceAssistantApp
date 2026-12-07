package com.example.voiceassistant.features.understand;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** BUG-30: a follow-up only carries a subject of the same kind as the last request. */
public class Round5FollowupsTest {
    private static String after(String last, String follow) {
        Followups f = new Followups();
        f.remember(last, 1000);
        return f.resolve(follow, 2000);
    }

    @Test
    public void aCompanyIsNotAPlace() {
        assertNull(after("what is the weather in chennai", "and infosys"));
        assertNull(after("what is the weather", "and tcs"));
        assertNull(after("how far is madurai", "and reliance"));
    }

    @Test
    public void aPlaceIsNotACompany() {
        assertNull(after("tcs share price", "and mumbai"));
        assertNull(after("how is infosys doing", "and london"));
    }

    @Test
    public void anAccountTakesBanksNotCompanies() {
        assertNull(after("balance in hdfc", "and infosys"));
        assertEquals("balance in sbi", after("balance in hdfc", "and sbi"));
        assertEquals("balance in salary", after("balance in hdfc", "and salary"));
    }

    @Test
    public void sameKindStillFollows() {
        assertEquals("what is the weather in mumbai", after("what is the weather in chennai", "and mumbai"));
        assertEquals("what is the weather in coimbatore", after("what is the weather", "what about coimbatore"));
        assertEquals("infosys share price", after("tcs share price", "and infosys"));
        assertEquals("how is infosys doing", after("how is tcs doing", "and infosys"));
    }
}
