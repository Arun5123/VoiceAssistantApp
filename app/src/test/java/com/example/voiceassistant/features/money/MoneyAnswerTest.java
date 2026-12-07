package com.example.voiceassistant.features.money;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Answers to "How much was it?" vs a new command that happens to contain a number. */
public class MoneyAnswerTest {
    @Test
    public void amounts() {
        assertEquals(250, MoneyFeature.amountAnswer("250").value, 0.001);
        assertEquals(250, MoneyFeature.amountAnswer("it was 250 rupees").value, 0.001);
        assertEquals(200, MoneyFeature.amountAnswer("two hundred").value, 0.001);
        assertEquals(1500, MoneyFeature.amountAnswer("i think it came to about 1500 rupees in total").value, 0.001);
    }

    @Test
    public void newCommandsAreNotAmounts() {
        // Used to record a 5-rupee expense.
        assertNull(MoneyFeature.amountAnswer("remind me to call amma at 5 pm"));
        assertNull(MoneyFeature.amountAnswer("set a timer for 10 minutes"));
        assertNull(MoneyFeature.amountAnswer("what is the weather for the next 3 days"));
        assertNull(MoneyFeature.amountAnswer(null));
    }
}
