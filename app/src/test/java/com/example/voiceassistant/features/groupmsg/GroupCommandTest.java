package com.example.voiceassistant.features.groupmsg;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GroupCommandTest {

    private static GroupCommand send(String command, String group, String text, String app) {
        GroupCommand c = GroupCommand.parse(command);
        assertNotNull(command, c);
        assertEquals(command, GroupCommand.Kind.SEND, c.kind);
        assertEquals(command, group, c.group);
        assertEquals(command, text, c.text);
        assertEquals(command, app, c.app);
        return c;
    }

    @Test
    public void sendPhrases() {
        send("tell the family group i'll be late", "family", "i'll be late", "");
        send("message the office group that the meeting is moved to 4", "office", "the meeting is moved to 4", "");
        send("let the cricket group know i can't make it today", "cricket", "i can't make it today", "");
        send("text my college friends group saying happy new year", "college friends", "happy new year", "");
        send("send i'm on my way to the family group", "family", "i'm on my way", "");
        send("post in the school group on telegram that tomorrow is a holiday", "school", "tomorrow is a holiday", GroupCommand.TELEGRAM);
        send("tell the family group on whatsapp to wait for me", "family", "to wait for me", GroupCommand.WHATSAPP);
        send("please tell the group kutty family that dinner is ready", "kutty family", "dinner is ready", "");
        send("send a message to the office group saying i'm running 10 minutes late", "office", "i'm running 10 minutes late", "");
    }

    @Test
    public void aliasPhrases() {
        GroupCommand a = GroupCommand.parse("family group means kutty family");
        assertEquals(GroupCommand.Kind.ALIAS, a.kind);
        assertEquals("family", a.group);
        assertEquals("kutty family", a.text);
        GroupCommand b = GroupCommand.parse("save team alpha as the office group");
        assertEquals(GroupCommand.Kind.ALIAS, b.kind);
        assertEquals("office", b.group);
        assertEquals("team alpha", b.text);
        GroupCommand c = GroupCommand.parse("the office group is called team alpha");
        assertEquals(GroupCommand.Kind.ALIAS, c.kind);
        assertEquals("team alpha", c.text);
        GroupCommand d = GroupCommand.parse("when i say family group i mean kutty family");
        assertEquals("kutty family", d.text);
    }

    @Test
    public void forgetAndList() {
        assertEquals(GroupCommand.Kind.FORGET, GroupCommand.parse("forget the family group").kind);
        assertEquals(GroupCommand.Kind.LIST, GroupCommand.parse("which groups do you know").kind);
        assertEquals(GroupCommand.Kind.LIST, GroupCommand.parse("list my whatsapp groups").kind);
    }

    @Test
    public void leavesOtherCommandsAlone() {
        assertNull(GroupCommand.parse("tell ravi i'll be late"));
        assertNull(GroupCommand.parse("message amma that i reached"));
        assertNull(GroupCommand.parse("send a voice message to the family group"));
        assertNull(GroupCommand.parse("send the photo to the family group"));
        assertNull(GroupCommand.parse("analyse my whatsapp group messages"));
        assertNull(GroupCommand.parse("what did the family group say"));
        assertNull(GroupCommand.parse("read the family group chat"));
        assertNull(GroupCommand.parse("what is a group of crows called"));
    }

    @Test
    public void composeIsNaturalNotRobotic() {
        assertEquals("I'll be late.", GroupText.compose("i will be late", "family"));
        assertEquals("Please wait for me.", GroupText.compose("to wait for me", "family"));
        String office = GroupText.compose("the meeting is moved to 4", "office");
        assertTrue(office, office.startsWith("The meeting is moved to 4"));
        assertFalse(office, office.toLowerCase().contains("just to let you know"));
        assertTrue(GroupText.isWork("office team alpha"));
        assertFalse(GroupText.isWork("kutty family"));
    }
}
