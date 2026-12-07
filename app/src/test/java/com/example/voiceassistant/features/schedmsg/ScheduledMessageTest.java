package com.example.voiceassistant.features.schedmsg;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class ScheduledMessageTest {
    private static ScheduledMessage msg(long id, String person, long at) {
        ScheduledMessage m = new ScheduledMessage();
        m.id = id;
        m.person = person;
        m.number = "+91 98765 43210";
        m.app = "whatsapp";
        m.text = "Hi\twith tab\nand line";
        m.at = at;
        return m;
    }

    @Test
    public void roundTrip() {
        List<ScheduledMessage> all = new ArrayList<>();
        all.add(msg(1, "Ravi Kumar", 5000));
        all.get(0).waits = 2;
        all.get(0).toldWaiting = true;
        List<ScheduledMessage> back = ScheduledMessage.decode(ScheduledMessage.encode(all));
        assertEquals(1, back.size());
        ScheduledMessage m = back.get(0);
        assertEquals("Ravi Kumar", m.person);
        assertEquals("Hi with tab\nand line", m.text);
        assertEquals(2, m.waits);
        assertTrue(m.toldWaiting);
        assertEquals("com.whatsapp", m.packageName());
    }

    @Test
    public void dueNextAndPeople() {
        List<ScheduledMessage> all = new ArrayList<>();
        all.add(msg(1, "Ravi Kumar", 10_000));
        all.add(msg(2, "Amma", 500_000));
        assertEquals(1, ScheduledMessage.due(all, 0).size());
        assertEquals(10_000, ScheduledMessage.next(all));
        assertEquals(1, ScheduledMessage.forPerson(all, "ravi").size());
        assertEquals(1, ScheduledMessage.forPerson(all, "Amma").size());
        assertFalse(all.get(0).isFor("rav"));
        assertEquals(3, ScheduledMessage.newId(all, 1) == 3 ? 3 : -1);
        assertEquals(-1, ScheduledMessage.next(new ArrayList<>()));
    }

    @Test
    public void listWords() {
        List<ScheduledMessage> all = new ArrayList<>();
        assertEquals("You don't have any scheduled messages.", SchedMsgText.list(all, false, at -> "x"));
        all.add(msg(1, "Ravi", 1));
        all.get(0).text = "Hi";
        assertEquals("One message is scheduled, to Ravi on Friday at 10 AM on WhatsApp: \"Hi\".",
                SchedMsgText.list(all, false, at -> "on Friday at 10 AM"));
    }
}
