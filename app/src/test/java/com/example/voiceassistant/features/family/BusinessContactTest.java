package com.example.voiceassistant.features.family;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** "Who haven't I called lately" lists people, not banks or services saved as contacts. */
public class BusinessContactTest {
    @Test
    public void businessesAreLeftOut() {
        for (String s : new String[]{"The Karnataka Bank", "Apollo Hospital", "Airtel Customer Care", "Mani Travels", "SBI Credit Card"}) {
            assertTrue(s, CheckInLogic.isBusiness(s));
        }
        for (String s : new String[]{"Amma", "Jagan Bro", "Suhail Khan C1", "Ravi Kumar", "Appa"}) {
            assertFalse(s, CheckInLogic.isBusiness(s));
        }
    }
}
