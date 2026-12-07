package com.example.voiceassistant.features.triggers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

public class TriggerCommandTest {

    private static final List<String[]> NONE = Collections.emptyList();

    private static TriggerCommand p(String s) {
        return TriggerCommand.parse(s, NONE);
    }

    private static TriggerCommand p(String s, Collection<String[]> reminders) {
        return TriggerCommand.parse(s, reminders);
    }

    @Test
    public void bluetoothReminders() {
        TriggerCommand a = p("Remind me to buy milk when I connect to the car Bluetooth");
        assertEquals(TriggerCommand.Kind.BT_ADD, a.kind);
        assertEquals("buy milk", a.task);
        assertEquals("car", a.device);
        assertTrue(a.connect);
        assertEquals(DeviceKind.CAR, DeviceKind.spoken(a.device));

        TriggerCommand b = p("when I connect to my earbuds remind me to call Amma");
        assertEquals(TriggerCommand.Kind.BT_ADD, b.kind);
        assertEquals("call amma", b.task);
        assertEquals("earbuds", b.device);

        TriggerCommand d = p("remind me to lock the car when I disconnect from the car");
        assertEquals(TriggerCommand.Kind.BT_ADD, d.kind);
        assertFalse(d.connect);
        assertEquals("lock the car", d.task);

        TriggerCommand e = p("when my earbuds connect remind me to play the podcast");
        assertEquals(TriggerCommand.Kind.BT_ADD, e.kind);
        assertEquals("earbuds", e.device);
        assertEquals("play the podcast", e.task);

        TriggerCommand f = p("remind me to stretch when I get in the car");
        assertEquals("car", f.device);
        assertTrue(f.connect);
        TriggerCommand g = p("remind me to take the bag when I get out of the car");
        assertEquals("car", g.device);
        assertFalse(g.connect);

        TriggerCommand h = p("remind me to charge them when I take off my earbuds");
        assertEquals(TriggerCommand.Kind.BT_ADD, h.kind);
        assertFalse(h.connect);
        assertEquals("charge them", h.task);

        TriggerCommand i = p("remind me to check the battery when I connect to JBL Flip");
        assertEquals("jbl flip", i.device);
        assertNull(DeviceKind.spoken(i.device));

        TriggerCommand j = p("remind me when I connect to the car's bluetooth");
        assertEquals(TriggerCommand.Kind.BT_ADD, j.kind);
        assertEquals("", j.task);
        assertEquals("car", j.device);
    }

    @Test
    public void leaveHereIsRecognised() {
        TriggerCommand t = p("remind me to take my umbrella when I leave here");
        assertEquals(TriggerCommand.Kind.LEAVE_HERE, t.kind);
        assertEquals("take my umbrella", t.task);
        assertFalse(t.connect);
        assertTrue(p("remind me to water the plants when I come back here").connect);
    }

    @Test
    public void placeRemindersAreLeftToGeo() {
        for (String s : new String[]{"remind me to buy milk when I leave the office", "remind me to buy milk when I reach home",
                "remind me to call amma when I get to amma's house", "what are my place reminders", "cancel the milk reminder",
                "remind me to call ravi at 5 pm", "remind me to pay the internet bill when I connect to the internet",
                "remind me when I connect with ravi", "set a reminder for tomorrow"}) {
            assertEquals(s, TriggerCommand.Kind.NONE, p(s).kind);
        }
    }

    @Test
    public void listAndCancel() {
        assertEquals(TriggerCommand.Kind.LIST_ALL, p("what reminders do I have for places").kind);
        assertEquals(TriggerCommand.Kind.LIST_ALL, p("show my place and bluetooth reminders").kind);
        assertEquals(TriggerCommand.Kind.LIST_BT, p("what are my bluetooth reminders").kind);
        assertEquals(TriggerCommand.Kind.LIST_BT, p("any car reminders").kind);
        assertEquals(TriggerCommand.Kind.CANCEL_ALL, p("delete all bluetooth reminders").kind);
        List<String[]> mine = Arrays.asList(new String[]{"buy milk", "the car"}, new String[]{"call amma", "your earbuds"});
        TriggerCommand c = p("cancel the milk reminder", mine);
        assertEquals(TriggerCommand.Kind.CANCEL, c.kind);
        assertEquals("milk", c.text);
        assertEquals(TriggerCommand.Kind.CANCEL, p("remove the earbuds reminder", mine).kind);
        assertEquals(TriggerCommand.Kind.NONE, p("cancel the dentist reminder", mine).kind);
    }

    @Test
    public void devices() {
        for (String s : new String[]{"which bluetooth devices do I have", "list my paired devices", "what devices are paired",
                "what's connected to bluetooth", "show my bluetooth devices", "which devices are paired with my phone"}) {
            assertEquals(s, TriggerCommand.Kind.DEVICES, p(s).kind);
        }
        assertTrue(p("what is connected to bluetooth").connect);
        assertFalse(p("list my paired devices").connect);
        for (String s : new String[]{"turn on bluetooth", "open bluetooth settings", "connect to my earbuds", "what is bluetooth",
                "turn off bluetooth", "bluetooth"}) {
            assertEquals(s, TriggerCommand.Kind.NONE, p(s).kind);
        }
    }

    @Test
    public void carMode() {
        assertEquals(TriggerCommand.Kind.CAR_SET, p("this is my car bluetooth").kind);
        assertNull(p("this is my car bluetooth").device);
        assertEquals(TriggerCommand.Kind.CAR_SET, p("this is my car's Bluetooth").kind);
        TriggerCommand named = p("my car bluetooth is MH Car Kit");
        assertEquals(TriggerCommand.Kind.CAR_SET, named.kind);
        assertEquals("mh car kit", named.device);
        assertEquals("jbl flip", p("set JBL Flip as my car").device);
        TriggerCommand on = p("when I connect to my car bluetooth, start driving mode");
        assertEquals(TriggerCommand.Kind.CAR_AUTO_ON, on.kind);
        assertEquals("my car", on.device);
        assertEquals(TriggerCommand.Kind.CAR_AUTO_ON, p("start driving mode automatically when I connect to Swift").kind);
        assertEquals(TriggerCommand.Kind.CAR_AUTO_ON, p("turn on auto driving mode").kind);
        assertEquals(TriggerCommand.Kind.CAR_AUTO_OFF, p("turn off auto driving mode").kind);
        assertEquals(TriggerCommand.Kind.CAR_AUTO_OFF, p("forget my car bluetooth").kind);
        assertEquals(TriggerCommand.Kind.CAR_AUTO_OFF, p("don't start driving mode automatically").kind);
        assertEquals(TriggerCommand.Kind.CAR_STATUS, p("what is my car bluetooth").kind);
        for (String s : new String[]{"turn on driving mode", "I'm driving", "driving mode off", "this is my car", "this is my office",
                "who messaged me while I was driving", "is driving mode on"}) {
            assertEquals(s, TriggerCommand.Kind.NONE, p(s).kind);
        }
    }
}
