package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** BUG-31: no reply addresses the user as "sir". */
public class SirGuardTest {
    @Test
    public void theAddressFormGoes() {
        assertEquals("This month you received 5,000 rupees.", SirGuard.strip("Sir, This month you received 5,000 rupees."));
        assertEquals("This month you spent 400 rupees.", SirGuard.strip("Sir, this month you spent 400 rupees."));
        assertEquals("Okay.", SirGuard.strip("Okay, sir."));
        assertEquals("Okay.", SirGuard.strip("Okay, Sir."));
        assertEquals("Sorry, I couldn't find it.", SirGuard.strip("Sorry sir, I couldn't find it."));
        assertEquals("Anything else?", SirGuard.strip("Anything else, sir?"));
        assertEquals("you have 3 alarms.", SirGuard.strip("sir you have 3 alarms."));
        assertEquals("Done. your balance is 40 rupees.", SirGuard.strip("Done. Sir, your balance is 40 rupees."));
        assertEquals("இன்று செலவு 400 ரூபாய்.", SirGuard.strip("சார், இன்று செலவு 400 ரூபாய்."));
    }

    @Test
    public void otherWordsAndQuotedTextAreUntouched() {
        for (String s : new String[]{"Sirius is the brightest star.", "Sir Isaac Newton discovered gravity.", "Who was Sir Isaac Newton?",
                "He was knighted as Sir Ravi Kumar.", "The siren was loud.", "Messy desire", "Here is your message: \"thanks, sir\". Shall I send it?",
                "I will send \"Sir, the file is ready\" to Ravi."}) {
            assertEquals(s, SirGuard.strip(s));
        }
        assertNull(SirGuard.strip(null));
        assertEquals("", SirGuard.strip(""));
    }
}
