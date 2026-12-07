package com.example.voiceassistant.features.phone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.assist.FakeConversation;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** The multi-turn parts: confirm before a change, pick an app, ask for a timeout. */
public class PhoneFlowsTest {

    @Test
    public void confirmRunsOnlyOnYes() {
        FakeConversation c = new FakeConversation(null);
        AtomicInteger ran = new AtomicInteger();
        PhoneFlows.confirm(c, true, "Uninstall Candy Crush?", ran::incrementAndGet);
        assertEquals("Uninstall Candy Crush?", c.last());
        assertTrue(c.user("yes"));
        assertEquals(1, ran.get());
    }

    @Test
    public void confirmNoLeavesIt() {
        FakeConversation c = new FakeConversation(null);
        AtomicInteger ran = new AtomicInteger();
        PhoneFlows.confirm(c, true, "Shall I set the alarm volume to zero?", ran::incrementAndGet);
        assertTrue(c.user("no"));
        assertEquals(0, ran.get());
        assertEquals("Okay, I've left it as it is.", c.last());
    }

    @Test
    public void unrelatedReplyRunsAsNewCommand() {
        FakeConversation c = new FakeConversation(null);
        AtomicInteger ran = new AtomicInteger();
        PhoneFlows.confirm(c, true, "Uninstall Candy Crush?", ran::incrementAndGet);
        assertFalse(c.user("what's the weather"));
        assertEquals(0, ran.get());
    }

    @Test
    public void confirmSkippedWhenNotNeeded() {
        FakeConversation c = new FakeConversation(null);
        AtomicInteger ran = new AtomicInteger();
        PhoneFlows.confirm(c, false, "unused", ran::incrementAndGet);
        assertEquals(1, ran.get());
        assertTrue(c.said.isEmpty());
    }

    @Test
    public void pickByNameOrPosition() {
        List<String> apps = Arrays.asList("Uber", "Ola", "Rapido");
        FakeConversation c = new FakeConversation(null);
        AtomicReference<String> got = new AtomicReference<>();
        PhoneFlows.pick(c, "Which one: Uber, Ola or Rapido?", apps, got::set);
        assertTrue(c.user("ola please"));
        assertEquals("Ola", got.get());

        PhoneFlows.pick(c, "Which one?", apps, got::set);
        assertTrue(c.user("the first one"));
        assertEquals("Uber", got.get());

        got.set(null);
        PhoneFlows.pick(c, "Which one?", apps, got::set);
        assertTrue(c.user("no"));
        assertNull(got.get());
        assertEquals("Okay, never mind.", c.last());

        PhoneFlows.pick(c, "Which one?", apps, got::set);
        assertFalse(c.user("set an alarm for 6 am"));
    }

    @Test
    public void matchHandlesMultiWordNames() {
        assertEquals("Namma Yatri", PhoneFlows.match("namma yatri", Arrays.asList("Uber", "Namma Yatri")));
        assertEquals("Namma Yatri", PhoneFlows.match("yatri", Arrays.asList("Uber", "Namma Yatri")));
        assertNull(PhoneFlows.match("hmm", Arrays.asList("Uber", "Ola")));
    }

    @Test
    public void askTimeoutUnderstandsAnswers() {
        FakeConversation c = new FakeConversation(null);
        AtomicInteger secs = new AtomicInteger(-1);
        PhoneFlows.askTimeout(c, secs::set);
        assertTrue(c.user("2 minutes"));
        assertEquals(120, secs.get());

        PhoneFlows.askTimeout(c, secs::set);
        assertTrue(c.user("five"));
        assertEquals(300, secs.get());

        PhoneFlows.askTimeout(c, secs::set);
        assertTrue(c.user("5 seconds"));
        assertEquals(15, secs.get()); // clamped

        secs.set(-1);
        PhoneFlows.askTimeout(c, secs::set);
        assertTrue(c.user("no"));
        assertEquals(-1, secs.get());

        PhoneFlows.askTimeout(c, secs::set);
        assertFalse(c.user("what's the time"));
    }
}
