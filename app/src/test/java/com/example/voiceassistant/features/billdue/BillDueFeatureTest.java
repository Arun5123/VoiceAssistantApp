package com.example.voiceassistant.features.billdue;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.sms.SmsFeature;

import org.junit.Test;

/** Which phrases are ours, and that plain "any bills due" stays with the SMS feature. */
public class BillDueFeatureTest {
    private final BillDueFeature f = new BillDueFeature();

    @Test
    public void takesItsPhrases() {
        assertEquals(BillAnswers.Ask.WEEK, BillDueFeature.kind("any bills due this week"));
        assertEquals(BillAnswers.Ask.WEEK, BillDueFeature.kind("what bills do i have to pay this week"));
        assertEquals(BillAnswers.Ask.SOON, BillDueFeature.kind("any bill due tomorrow"));
        assertEquals(BillAnswers.Ask.SOON, BillDueFeature.kind("is any bill due today"));
        assertEquals(BillAnswers.Ask.ONE, BillDueFeature.kind("when is my credit card bill due"));
        assertEquals(BillAnswers.Ask.ONE, BillDueFeature.kind("when's my electricity bill due"));
        assertEquals(BillAnswers.Ask.ONE, BillDueFeature.kind("when do i have to pay my airtel bill"));
        assertEquals(BillAnswers.Ask.ONE, BillDueFeature.kind("what is my credit card due date"));
        assertEquals(BillAnswers.Ask.ONE, BillDueFeature.kind("is my credit card bill due this week"));
        assertEquals(BillAnswers.Ask.WEEK, BillDueFeature.kind("bill due dates"));
        assertTrue(f.matches("stop bill alerts"));
        assertTrue(f.matches("turn on bill due reminders"));
        assertTrue(f.overridesBuiltIns());
    }

    @Test
    public void leavesOtherPhrasesAlone() {
        for (String s : new String[]{"any bills due", "my bills", "pending bills", "when is my bill due",
                "how much did i spend on bills this week", "what is the due date", "remind me to pay the bill tomorrow",
                "what's the weather tomorrow", "pay the electricity bill", "bill alerts", "call ravi"}) {
            assertNull(s, BillDueFeature.kind(s));
            assertFalse(s, f.matches(s));
        }
        assertTrue("SMS feature still answers 'any bills due'", new SmsFeature().matches("any bills due"));
    }
}
