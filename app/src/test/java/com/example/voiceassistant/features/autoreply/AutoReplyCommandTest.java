package com.example.voiceassistant.features.autoreply;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.util.Arrays;

import org.junit.Test;

public class AutoReplyCommandTest {
    private static AutoReplyCommand p(String s) {
        return AutoReplyCommand.parse(s);
    }

    @Test
    public void startWithPeopleWhileDriving() {
        AutoReplyCommand c = p("auto reply to amma and ravi while i'm driving");
        assertNotNull(c);
        assertEquals(AutoReplyCommand.Kind.START, c.kind);
        assertEquals(Arrays.asList("amma", "ravi"), c.people);
        assertEquals("driving", c.state);
        assertEquals("", c.until);
    }

    @Test
    public void busyForTwoHoursReplyToFamily() {
        AutoReplyCommand c = p("i'm busy for 2 hours, reply to my family");
        assertNotNull(c);
        assertEquals(AutoReplyCommand.Kind.START, c.kind);
        assertEquals(Arrays.asList("my family"), c.people);
        assertEquals("busy", c.state);
        assertEquals("2 hours", c.until);
        c = p("I'm busy for 2 hours reply to my family");
        assertNotNull(c);
        assertEquals("2 hours", c.until);
    }

    @Test
    public void otherStartPhrasings() {
        AutoReplyCommand c = p("turn on auto reply for ravi until 6 pm");
        assertEquals(AutoReplyCommand.Kind.START, c.kind);
        assertEquals(Arrays.asList("ravi"), c.people);
        assertEquals("6 pm", c.until);
        c = p("reply to amma automatically while i'm in a meeting");
        assertEquals("meeting", c.state);
        assertEquals(Arrays.asList("amma"), c.people);
        c = p("auto reply to amma, appa and priya while i am driving for the next hour");
        assertEquals(Arrays.asList("amma", "appa", "priya"), c.people);
        assertEquals("hour", c.until);
        c = p("turn on auto reply");
        assertEquals(AutoReplyCommand.Kind.START, c.kind);
        assertEquals(0, c.people.size());
        c = p("i'm driving so reply to amma");
        assertEquals("driving", c.state);
    }

    @Test
    public void leavesOtherCommandsAlone() {
        assertNull(p("i'm driving"));
        assertNull(p("i'm busy until 4 pm"));
        assertNull(p("reply to ravi"));
        assertNull(p("reply to this message"));
        assertNull(p("i'm busy reply to the email"));
        assertNull(p("what is an auto reply"));
        assertNull(p("send a message to ravi"));
    }

    @Test
    public void stopStatusAndSettings() {
        assertEquals(AutoReplyCommand.Kind.STOP, p("stop auto reply").kind);
        assertEquals(AutoReplyCommand.Kind.STOP, p("turn off auto-reply").kind);
        assertEquals(AutoReplyCommand.Kind.STATUS, p("who did you reply to?").kind);
        assertEquals(AutoReplyCommand.Kind.STATUS, p("who got an auto reply").kind);
        assertEquals(AutoReplyCommand.Kind.STATUS, p("is auto reply on").kind);
        AutoReplyCommand t = p("change the auto reply message to i'm on the road will call you soon");
        assertEquals(AutoReplyCommand.Kind.SET_TEXT, t.kind);
        assertEquals("i'm on the road will call you soon", t.text);
        assertEquals("", p("change my auto reply message").text);
        assertEquals(AutoReplyCommand.Kind.TAMIL, p("auto reply in tamil").kind);
        assertEquals(AutoReplyCommand.Kind.LIST_SHOW, p("who is on my auto reply list").kind);
        AutoReplyCommand add = p("add priya to auto reply");
        assertEquals(AutoReplyCommand.Kind.LIST_ADD, add.kind);
        assertEquals(Arrays.asList("priya"), add.people);
        assertEquals(AutoReplyCommand.Kind.LIST_REMOVE, p("remove ravi from the auto reply list").kind);
        AutoReplyCommand g = p("set my family to amma, appa and priya");
        assertEquals(AutoReplyCommand.Kind.GROUP_SET, g.kind);
        assertEquals("family", g.text);
        assertEquals(3, g.people.size());
    }

    @Test
    public void groupNames() {
        assertEquals("family", AutoReplyFeature.groupName("my family"));
        assertEquals("friends", AutoReplyFeature.groupName("my friends"));
        assertNull(AutoReplyFeature.groupName("amma"));
    }
}
