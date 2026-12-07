package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TanglishTest {
    @Test
    public void spotsTanglishOnly() {
        assertTrue(Tanglish.looksTanglish("amma ku call pannu"));
        assertTrue(Tanglish.looksTanglish("naalaikku weather enna"));
        assertFalse(Tanglish.looksTanglish("call amma"));
        assertFalse(Tanglish.looksTanglish("what is the weather tomorrow"));
        assertFalse(Tanglish.looksTanglish("play la la land"));
    }

    @Test
    public void turnsItIntoCommands() {
        assertEquals("call amma", Tanglish.toEnglish("amma ku call pannu"));
        assertEquals("call ravi", Tanglish.toEnglish("ravikku call pannu"));
        assertEquals("what is the weather tomorrow", Tanglish.toEnglish("naalaikku weather enna"));
        assertEquals("send a message to ravi", Tanglish.toEnglish("ravi ku message anuppu"));
        assertEquals("play anirudh song", Tanglish.toEnglish("anirudh paattu podu"));
        assertEquals("open whatsapp", Tanglish.toEnglish("whatsapp open pannu"));
    }
}
