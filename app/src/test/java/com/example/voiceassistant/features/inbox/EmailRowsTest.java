package com.example.voiceassistant.features.inbox;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class EmailRowsTest {
    @Test
    public void singleSender() {
        ListRow r = EmailRows.of("Ravi Kumar", "10:45 AM", "Trip plan", "Can you check the dates?");
        assertEquals("Ravi Kumar", r.title);
        assertEquals("Trip plan", r.subject);
        assertEquals("Can you check the dates?", r.preview);
        assertFalse(r.fromMe);
        assertFalse(r.group);
    }

    @Test
    public void meLastMeansOwnerWroteLast() {
        ListRow r = EmailRows.of("Ravi, me 3", "Nov 8", "Trip plan", "Sure, sending it");
        assertEquals("Ravi", r.title);
        assertTrue(r.fromMe);
        assertFalse(r.group);
    }

    @Test
    public void threadWithOthersIsGroup() {
        ListRow r = EmailRows.of("Ravi, Meena, Suresh", "Yesterday", "Offsite", "Agenda attached");
        assertEquals("Ravi", r.title);
        assertTrue(r.group);
    }

    @Test
    public void addressKept() {
        ListRow r = EmailRows.of("noreply@swiggy.in", "9:00 AM", "Treat yourself", "50% off");
        assertEquals("noreply@swiggy.in", r.address);
    }

    @Test
    public void draftsAndEmptyRowsSkipped() {
        assertNull(EmailRows.of("Draft", "9:00 AM", "Leave letter", ""));
        assertNull(EmailRows.of("", "", "", ""));
    }
}
