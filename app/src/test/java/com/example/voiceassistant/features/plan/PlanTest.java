package com.example.voiceassistant.features.plan;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.FeatureRegistry;

import org.junit.Test;

/** BUG-26: SIM plan balance phrases, operator SMS parsing, and that bank balance keeps its owner. */
public class PlanTest {
    private static String owner(String s) {
        for (Feature f : FeatureRegistry.all()) if (f.matches(s)) return f.id();
        return "none";
    }

    @Test
    public void planPhrasesAreOurs() {
        for (String s : new String[]{"what's my data balance", "my data balance", "how much data is left", "what's my talktime balance", "what's my talktime",
                "my main balance", "what is my main balance", "how much data do i have left", "check my data balance", "data left", "my plan validity",
                "when does my plan expire", "how much talktime is left", "sim balance"}) {
            assertEquals(s, "plan", owner(s));
        }
    }

    @Test
    public void bankAndOtherBalancesKeepTheirOwners() {
        assertEquals("ledger", owner("what's my balance"));
        assertEquals("ledger", owner("balance in hdfc"));
        assertEquals("ledger", owner("how much do i have in all accounts"));
        for (String s : new String[]{"my balance this month", "what is data usage", "turn on mobile data", "what is mobile data", "how much data does youtube use",
                "when does my car insurance expire", "my balance"}) {
            assertEquals(s, null, PlanIntent.classify(s));
        }
    }

    @Test
    public void parsesOperatorMessages() {
        PlanSms.Info a = PlanSms.parse("JX-JIOPAY-S", "Jio: You have 1.2 GB data left of 1.5 GB daily quota. Plan validity 20-Nov-2026.", 1);
        assertEquals("jio", a.operator);
        assertEquals("1.2 GB", a.dataLeft);
        assertEquals("20-Nov-2026", a.validity);
        PlanSms.Info b = PlanSms.parse("AX-AIRTEL", "Dear customer, your Main Balance is Rs 23.45. Data left 340MB. Valid till 12-12-2026", 1);
        assertEquals("airtel", b.operator);
        assertEquals("23.45", b.mainBalance);
        assertEquals("340 MB", b.dataLeft);
        PlanSms.Info c = PlanSms.parse("VM-VIINFO", "Your balance is Rs.1,045.20. 0.5GB of data remaining.", 1);
        assertEquals("vi", c.operator);
        assertEquals("1045.20", c.mainBalance);
        assertEquals("0.5 GB", c.dataLeft);
        PlanSms.Info d = PlanSms.parse("AD-BSNLTN", "BSNL: Main balance Rs 12.50. Validity: 01-01-2027", 1);
        assertEquals("bsnl", d.operator);
        assertEquals("12.50", d.mainBalance);
        PlanSms.Info e = PlanSms.parse("JK-JIOPAY", "Daily high speed data of your plan has been exhausted.", 1);
        assertEquals("0 MB", e.dataLeft);
    }

    @Test
    public void ignoresBankAndPromoMessages() {
        assertNull(PlanSms.parse("HDFCBK", "Rs 500 debited from A/c XX1234. Avl Bal Rs 12,000.", 1));
        assertNull(PlanSms.parse("VM-HDFCBK", "Your a/c balance is Rs 4000", 1));
        assertNull(PlanSms.parse("JX-JIOPAY", "Recharge with Rs 239 and enjoy 1.5GB/day for 28 days.", 1));
        assertNull(PlanSms.parse("AX-SWIGGY", "Your balance is Rs 100 in Swiggy money", 1));
    }

    @Test
    public void ussdCodesAndNames() {
        assertEquals("*333#", PlanSms.ussd("jio"));
        assertEquals("*123#", PlanSms.ussd("airtel"));
        assertEquals("*199#", PlanSms.ussd("vi"));
        assertEquals("*123#", PlanSms.ussd("bsnl"));
        assertNull(PlanSms.ussd(null));
        assertEquals("vi", PlanSms.operatorOfName("Vodafone Idea"));
        assertEquals("jio", PlanSms.operatorOfName("Jio 4G"));
        assertNotNull(PlanSms.ago(10_000_000, 0, false));
    }
}
