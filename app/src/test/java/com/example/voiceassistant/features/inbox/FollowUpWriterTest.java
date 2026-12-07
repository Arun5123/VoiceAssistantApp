package com.example.voiceassistant.features.inbox;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

public class FollowUpWriterTest {
    @Test
    public void worthIt() {
        assertTrue(FollowUpWriter.worthFollowingUp("Can you send the document by Friday?"));
        assertTrue(FollowUpWriter.worthFollowingUp("Let me know when you reach"));
        assertFalse(FollowUpWriter.worthFollowingUp("Ok thanks"));
        assertFalse(FollowUpWriter.worthFollowingUp(""));
        assertFalse(FollowUpWriter.worthFollowingUp(null));
    }

    @Test
    public void thing() {
        assertEquals("document", FollowUpWriter.thing("Can you send the document by Friday?"));
        assertEquals("photos", FollowUpWriter.thing("Please share the photos"));
        assertNull(FollowUpWriter.thing("Send it"));
        assertNull(FollowUpWriter.thing("How are you?"));
    }

    @Test
    public void suggestionsAreWarmAndNamed() {
        List<String> s = FollowUpWriter.suggest("Ravi Kumar", "Can you send the document by Friday?", false);
        assertEquals(3, s.size());
        assertEquals("Hi Ravi, just a gentle reminder about the document. Whenever you get a moment, thanks!", s.get(0));
        for (String r : s) assertTrue(r, r.contains("Ravi"));
    }

    @Test
    public void suggestionsWithoutThing() {
        List<String> s = FollowUpWriter.suggest("Meena", "Did you check?", false);
        assertTrue(s.size() >= 2 && s.size() <= 3);
        assertTrue(s.get(0).startsWith("Hey Meena"));
    }

    @Test
    public void tamil() {
        List<String> s = FollowUpWriter.suggest("Ravi", "Can you send the photos?", true);
        assertEquals(3, s.size());
        assertTrue(s.get(0).contains("Ravi"));
    }

    @Test
    public void firstNames() {
        assertEquals("Ravi", FollowUpWriter.firstName("Ravi Kumar"));
        assertEquals("Kumar", FollowUpWriter.firstName("Dr. Kumar"));
        assertEquals("Priya", FollowUpWriter.firstName("~ Priya"));
        assertEquals("there", FollowUpWriter.firstName("+91 98765 43210"));
    }
}
