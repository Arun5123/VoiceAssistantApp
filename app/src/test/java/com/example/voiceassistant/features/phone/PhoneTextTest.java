package com.example.voiceassistant.features.phone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.assist.FakeConversation;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class PhoneTextTest {
    private final FakeConversation c = new FakeConversation(null);

    @Test
    public void durations() {
        assertEquals("30 seconds", PhoneText.duration(c, 30));
        assertEquals("1 minute", PhoneText.duration(c, 60));
        assertEquals("10 minutes", PhoneText.duration(c, 600));
        assertEquals("1 minute 30 seconds", PhoneText.duration(c, 90));
        assertEquals("1 hour", PhoneText.duration(c, 3600));
    }

    @Test
    public void timeoutIsClamped() {
        assertEquals(15, PhoneText.clampTimeout(5));
        assertEquals(120, PhoneText.clampTimeout(120));
        assertEquals(1800, PhoneText.clampTimeout(3600));
    }

    @Test
    public void bytes() {
        assertEquals("less than 1 MB", PhoneText.bytes(c, 300_000));
        assertEquals("230 MB", PhoneText.bytes(c, 230L * 1024 * 1024));
        assertEquals("1.5 GB", PhoneText.bytes(c, 1536L * 1024 * 1024));
        assertEquals("2 GB", PhoneText.bytes(c, 2048L * 1024 * 1024));
        assertEquals("18 GB", PhoneText.bytes(c, 18L * 1024 * 1024 * 1024));
    }

    @Test
    public void volumeSteps() {
        assertEquals(15, PhoneText.targetStep(true, 100, 0, 15));
        assertEquals(6, PhoneText.targetStep(true, 40, 0, 15));
        assertEquals(1, PhoneText.targetStep(true, 0, 1, 7));
        assertEquals(15, PhoneText.targetStep(false, 20, 0, 15));
        assertEquals(5, PhoneText.targetStep(false, 5, 0, 15));
        assertEquals("maximum", PhoneText.volumeLevel(c, 15, 15));
        assertEquals("zero", PhoneText.volumeLevel(c, 0, 15));
        assertEquals("40 percent", PhoneText.volumeLevel(c, 6, 15));
    }

    @Test
    public void lists() {
        assertEquals("Uber", PhoneText.orList(c, Collections.singletonList("Uber")));
        assertEquals("Uber or Ola", PhoneText.orList(c, Arrays.asList("Uber", "Ola")));
        assertEquals("Uber, Ola or Rapido", PhoneText.orList(c, Arrays.asList("Uber", "Ola", "Rapido")));
    }

    @Test
    public void clipboardText() {
        assertEquals("hello world", PhoneText.clipForSpeech("  hello \n world ", 400));
        String cut = PhoneText.clipForSpeech("one two three four five six seven", 15);
        assertTrue(cut, cut.endsWith("…") && cut.length() <= 16);
    }

    @Test
    public void toggleSentences() {
        assertEquals("Location is already on.", PhoneText.already(c, PhoneCommand.Toggle.LOCATION, true));
        assertEquals("Yes, airplane mode is on.", PhoneText.status(c, PhoneCommand.Toggle.AIRPLANE, true));
        assertTrue(PhoneText.status(c, PhoneCommand.Toggle.HOTSPOT, null).contains("open hotspot settings"));
        String opened = PhoneText.opened(c, PhoneCommand.Toggle.HOTSPOT, true);
        assertTrue(opened, opened.contains("hotspot switch") && opened.contains("turn it on"));
        assertFalse(opened.toLowerCase().contains("sir"));
    }

    @Test
    public void appScores() {
        assertEquals(1f, PhoneApps.score("whatsapp", "WhatsApp"), 0.001);
        assertEquals(1f, PhoneApps.score("what's app", "WhatsApp"), 0.001);
        assertTrue(PhoneApps.score("candy crush", "Candy Crush Saga") >= 0.9f);
        assertTrue(PhoneApps.score("youtube", "Calculator") < 0.7f);
        assertEquals("Namma Yatri", PhoneApps.named(PhoneApps.CAB_APPS, "namma yatri")[0]);
        assertEquals(null, PhoneApps.named(PhoneApps.CAB_APPS, "swiggy"));
    }
}
