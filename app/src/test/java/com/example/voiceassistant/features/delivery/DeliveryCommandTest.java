package com.example.voiceassistant.features.delivery;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Which phrases belong to delivery tracking, and which must stay with the features that own them. */
public class DeliveryCommandTest {
    private static DeliveryCommand.Kind kind(String s) {
        DeliveryCommand c = DeliveryCommand.parse(s);
        return c == null ? null : c.kind;
    }

    @Test
    public void todayPhrases() {
        assertEquals(DeliveryCommand.Kind.TODAY, kind("any deliveries today"));
        assertEquals(DeliveryCommand.Kind.TODAY, kind("what's being delivered today"));
        assertEquals(DeliveryCommand.Kind.TODAY, kind("is anything being delivered today"));
        assertEquals(DeliveryCommand.Kind.TODAY, kind("was anything delivered today"));
        assertEquals(DeliveryCommand.Kind.TODAY, kind("what's coming today"));
        assertEquals(DeliveryCommand.Kind.TODAY, kind("is my order coming today"));
        assertEquals(DeliveryCommand.Kind.TODAY, kind("any delivery today"));
    }

    @Test
    public void trackPhrases() {
        assertEquals(DeliveryCommand.Kind.TRACK, kind("where is my order"));
        assertEquals(DeliveryCommand.Kind.TRACK, kind("where's my order"));
        assertEquals(DeliveryCommand.Kind.TRACK, kind("track my order"));
        assertEquals(DeliveryCommand.Kind.TRACK, kind("any deliveries"));
        assertEquals(DeliveryCommand.Kind.TRACK, kind("my orders"));
        assertEquals(DeliveryCommand.Kind.TRACK, kind("order status"));
        assertEquals(DeliveryCommand.Kind.TRACK, kind("is my order delivered"));
        assertEquals(DeliveryCommand.Kind.TRACK, kind("when will my order come"));
        assertEquals(DeliveryCommand.Kind.TRACK, kind("show my packages"));
    }

    @Test
    public void trackWithTheCourierNamed() {
        DeliveryCommand c = DeliveryCommand.parse("track my Flipkart order");
        assertEquals(DeliveryCommand.Kind.TRACK, c.kind);
        assertEquals("flipkart", c.app);
        assertEquals("blue dart", DeliveryCommand.parse("where is my blue dart parcel").app);
        assertEquals("", DeliveryCommand.parse("where is my order").app);
    }

    @Test
    public void headsUpOnWithAndWithoutATime() {
        DeliveryCommand a = DeliveryCommand.parse("delivery heads up at 7 am");
        assertEquals(DeliveryCommand.Kind.HEADS_UP_ON, a.kind);
        assertEquals(7, a.hour);
        assertEquals(0, a.minute);
        DeliveryCommand b = DeliveryCommand.parse("alert me about deliveries every morning");
        assertEquals(DeliveryCommand.Kind.HEADS_UP_ON, b.kind);
        assertEquals(8, b.hour);
        DeliveryCommand c = DeliveryCommand.parse("delivery alert at 7:30 pm");
        assertEquals(19, c.hour);
        assertEquals(30, c.minute);
        assertEquals(0, DeliveryCommand.parse("delivery heads up at 12 am").hour);
    }

    @Test
    public void headsUpOff() {
        assertEquals(DeliveryCommand.Kind.HEADS_UP_OFF, kind("turn off delivery alerts"));
        assertEquals(DeliveryCommand.Kind.HEADS_UP_OFF, kind("stop the delivery reminders"));
    }

    @Test
    public void notDeliveryPhrases() {
        assertNull(kind("order biryani from swiggy"));
        assertNull(kind("where is my phone"));
        assertNull(kind("track my steps"));
        assertNull(kind("track my flight"));
        assertNull(kind("track my expenses today"));
        assertNull(kind("what's the delivery fee"));
        assertNull(kind("what is the delivery charge on amazon"));
        assertNull(kind("my delivery address"));
        assertNull(kind("any bills due"));
        assertNull(kind("any spam messages today"));
        assertNull(kind("remind me to collect my parcel"));
        assertNull(kind("turn on companion mode"));
        assertNull(kind("what did I miss"));
        assertNull(kind(""));
        assertNull(kind(null));
    }
}
