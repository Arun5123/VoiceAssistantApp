package com.example.voiceassistant.features.irremote;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class IrCommandTest {

    private static IrCommand p(String s) {
        return IrCommand.parse(s);
    }

    @Test
    public void tvPower() {
        for (String s : new String[]{"turn off the tv", "switch on the TV", "turn the tv off", "tv off", "power off the television",
                "please turn off my tv"}) {
            IrCommand c = p(s);
            assertEquals(s, IrCommand.Kind.TV, c.kind);
            assertEquals(s, IrCodes.Key.POWER, c.key);
        }
        assertFalse(p("turn off the tv").on);
        assertTrue(p("switch on the tv").on);
    }

    @Test
    public void tvVolumeWithCounts() {
        assertEquals(IrCodes.Key.VOLUME_UP, p("tv volume up").key);
        assertEquals(IrCodes.Key.VOLUME_DOWN, p("turn the tv down").key);
        assertEquals(IrCodes.Key.VOLUME_UP, p("turn up the tv volume").key);
        assertEquals(IrCodes.Key.VOLUME_DOWN, p("reduce the tv volume").key);
        assertEquals(IrCodes.Key.VOLUME_UP, p("volume up on the tv").key);
        assertEquals(IrCodes.Key.VOLUME_UP, p("increase the volume on the tv").key);
        assertEquals(5, p("volume up on the tv by 5").count);
        assertEquals(3, p("turn the tv down by three").count);
        assertEquals(4, p("tv volume up 4 times").count);
        assertEquals(10, p("tv volume up by 50").count);
        assertEquals(1, p("tv volume up").count);
    }

    @Test
    public void tvMuteAndChannels() {
        assertEquals(IrCodes.Key.MUTE, p("mute the tv").key);
        assertEquals(IrCodes.Key.MUTE, p("unmute the TV").key);
        assertEquals(IrCodes.Key.CHANNEL_UP, p("tv channel up").key);
        assertEquals(IrCodes.Key.CHANNEL_DOWN, p("channel down on the tv").key);
        assertEquals(IrCodes.Key.CHANNEL_UP, p("next channel on the tv").key);
        assertEquals(IrCodes.Key.CHANNEL_DOWN, p("previous channel on the tv").key);
        assertEquals(IrCodes.Key.CHANNEL_UP, p("change the channel on the tv").key);
    }

    @Test
    public void ac() {
        IrCommand off = p("turn off the ac");
        assertEquals(IrCommand.Kind.AC, off.kind);
        assertFalse(off.on);
        IrCommand on = p("switch on the air conditioner");
        assertTrue(on.on);
        assertEquals(0, on.temp);
        assertEquals(24, p("turn on the ac at 24 degrees").temp);
        assertEquals(22, p("set the ac to 22").temp);
        assertEquals(0, p("turn on the ac at 45").temp);
        assertTrue(p("ac on").on);
    }

    @Test
    public void brandsAndCapability() {
        IrCommand b = p("my tv is a samsung");
        assertEquals(IrCommand.Kind.TV_BRAND, b.kind);
        assertEquals("samsung", b.brand);
        assertEquals(IrCommand.Kind.AC_BRAND, p("my ac is lg").kind);
        assertEquals(IrCommand.Kind.AC_BRAND, p("my AC is L G").kind);
        assertEquals(IrCommand.Kind.TV_BRAND, p("set my tv brand to sony").kind);
        assertEquals(IrCommand.Kind.NONE, p("my tv is broken").kind);
        assertEquals(IrCommand.Kind.NONE, p("my tv is on").kind);
        assertEquals(IrCommand.Kind.CAPABILITY, p("does my phone have an ir blaster").kind);
        assertEquals(IrCommand.Kind.CAPABILITY, p("can you control my tv").kind);
        assertEquals(IrCommand.Kind.CAPABILITY, p("use my phone as a tv remote").kind);
        assertEquals(IrCodes.Brand.SAMSUNG, IrCommand.tvBrand("samsung"));
        assertEquals(IrCodes.Brand.LG, IrCommand.tvBrand("l g"));
        assertNull(IrCommand.tvBrand("onida"));
        assertTrue(IrCommand.acSupported("lg"));
        assertFalse(IrCommand.acSupported("voltas"));
    }

    @Test
    public void leavesOtherCommandsAlone() {
        for (String s : new String[]{"volume up", "turn up the volume", "mute", "turn off the wifi", "turn off the torch",
                "what's on tv tonight", "cast my screen to the tv", "turn off", "next channel", "my account is locked",
                "pay the ac bill", "who is on tv", "turn on bluetooth", "tv shows to watch", "turn off notifications"}) {
            assertEquals(s, IrCommand.Kind.NONE, p(s).kind);
        }
    }

    @Test
    public void brandWordFromReplies() {
        assertEquals("samsung", IrRemoteFeature.brandWord("it's a Samsung"));
        assertEquals("lg", IrRemoteFeature.brandWord("L G"));
        assertEquals("sony", IrRemoteFeature.brandWord("Sony TV"));
        assertEquals("voltas", IrRemoteFeature.brandWord("voltas"));
        assertNull(IrRemoteFeature.brandWord("yes"));
        assertNull(IrRemoteFeature.brandWord("what is the time now"));
    }
}
