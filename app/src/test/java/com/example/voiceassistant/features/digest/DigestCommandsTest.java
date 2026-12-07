package com.example.voiceassistant.features.digest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DigestCommandsTest {
    private static DigestCommands.Type type(String s) {
        DigestCommands.Command c = DigestCommands.parse(s);
        return c == null ? null : c.type;
    }

    @Test
    public void setWithTime() {
        DigestCommands.Command c = DigestCommands.parse("give me a daily digest at 8 am");
        assertEquals(DigestCommands.Type.SET, c.type);
        assertEquals(8, c.hour);
        assertEquals(0, c.minute);
        assertEquals(DigestCommands.Type.SET, type("set my digest for 7:30 am"));
        assertEquals(DigestCommands.Type.SET, type("send me a digest every day at 9 pm"));
        assertEquals(DigestCommands.Type.SET, type("change my digest time to 9 am"));
        assertEquals(DigestCommands.Type.SET, type("move my digest to 6 pm"));
        assertEquals(DigestCommands.Type.SET, type("daily digest at 8"));
        assertEquals(21, DigestCommands.parse("move my digest to 9 pm").hour);
    }

    @Test
    public void changeWithoutTime() {
        DigestCommands.Command c = DigestCommands.parse("change my digest time");
        assertEquals(DigestCommands.Type.CHANGE, c.type);
        assertFalse(c.hasTime());
        assertEquals(DigestCommands.Type.CHANGE, type("turn on the daily digest"));
    }

    @Test
    public void offNowStatus() {
        assertEquals(DigestCommands.Type.OFF, type("stop the digest"));
        assertEquals(DigestCommands.Type.OFF, type("turn off my daily digest"));
        assertEquals(DigestCommands.Type.OFF, type("cancel the daily digest"));
        assertEquals(DigestCommands.Type.OFF, type("daily digest off"));
        assertEquals(DigestCommands.Type.NOW, type("digest now"));
        assertEquals(DigestCommands.Type.NOW, type("give me my digest"));
        assertEquals(DigestCommands.Type.NOW, type("read my daily digest"));
        assertEquals(DigestCommands.Type.NOW, type("what's my digest"));
        assertEquals(DigestCommands.Type.STATUS, type("when is my digest"));
        assertEquals(DigestCommands.Type.STATUS, type("what time is my daily digest"));
    }

    @Test
    public void leavesOtherDigestsAlone() {
        assertNull(type("give me a digest of my whatsapp messages"));
        assertNull(type("whatsapp digest"));
        assertNull(type("email digest"));
        assertNull(type("news digest"));
        assertNull(type("how long does it take to digest food"));
        assertNull(type("brief me"));
        assertNull(type("what did i miss"));
        assertTrue(type("jarvis digest now") != null);
    }
}
