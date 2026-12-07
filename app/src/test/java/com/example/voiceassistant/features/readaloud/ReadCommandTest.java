package com.example.voiceassistant.features.readaloud;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ReadCommandTest {

    private static ReadCommand parse(String c) {
        ReadCommand rc = ReadCommand.parse(c);
        assertNotNull(c, rc);
        return rc;
    }

    @Test
    public void lastMessageFromSomeone() {
        ReadCommand rc = parse("read my last whatsapp message from ravi");
        assertEquals(ReadCommand.Kind.LAST_FROM, rc.kind);
        assertEquals("ravi", rc.name);
        assertEquals("whatsapp", rc.app);
        rc = parse("read amma's last message");
        assertEquals("amma", rc.name);
        assertNull(rc.app);
        rc = parse("read the latest text from priya on telegram");
        assertEquals("priya", rc.name);
        assertEquals("telegram", rc.app);
        assertEquals("ravi kumar", parse("read the message from ravi kumar").name);
        assertEquals("amma", parse("what was amma's last message").name);
        assertEquals("ravi", parse("what was the last message from ravi").name);
        assertEquals("priya", parse("read me my latest message from priya please").name);
        assertEquals("family group", parse("read the last message from the family group").name);
    }

    @Test
    public void followUps() {
        assertEquals(ReadCommand.Kind.AGAIN, parse("read it again").kind);
        assertEquals(ReadCommand.Kind.AGAIN, parse("read that message again").kind);
        assertEquals(ReadCommand.Kind.READ_ALL, parse("read it all").kind);
        assertEquals(ReadCommand.Kind.READ_ALL, parse("read the whole thing").kind);
        assertEquals(ReadCommand.Kind.SUMMARISE, parse("summarise it").kind);
        assertEquals(ReadCommand.Kind.SUMMARISE, parse("summarize that email").kind);
        assertEquals(ReadCommand.Kind.SUMMARISE, parse("give me the gist").kind);
        assertEquals(ReadCommand.Kind.SUMMARISE, parse("in short").kind);
        ReadCommand that = parse("read that email");
        assertEquals(ReadCommand.Kind.THAT, that.kind);
        assertEquals(ReadCommand.Source.EMAIL, that.source);
        assertFalse(that.needsEarlier());
        assertEquals(ReadCommand.Source.MESSAGE, parse("read that message").source);
        assertTrue(parse("read it").needsEarlier());
        assertTrue(parse("summarise it").needsEarlier());
    }

    @Test
    public void leavesOtherReadersAlone() {
        for (String c : new String[]{"read my latest email", "any emails from ravi", "read my chat with ravi", "read this chat",
                "read my whatsapp chat with ravi", "read my messages", "read my notes", "summarise this page", "summarise this",
                "read the screen", "send a message to ravi", "read my messages from ravi", "analyse my whatsapp messages",
                "summarise my whatsapp messages", "read the news", "what did ravi say on whatsapp",
                "read the last message from it", "read the message from my inbox", "read this text", "read this"}) {
            assertNull(c, ReadCommand.parse(c));
        }
    }

    @Test
    public void lastMessageFromAnyone() {
        ReadCommand rc = parse("read my last whatsapp message");
        assertEquals(ReadCommand.Kind.LAST_FROM, rc.kind);
        assertNull(rc.name);
        assertEquals("whatsapp", rc.app);
        assertNull(parse("read the latest message").name);
        assertEquals("ravi", parse("read my last whatsapp message from ravi").name);
    }
}
