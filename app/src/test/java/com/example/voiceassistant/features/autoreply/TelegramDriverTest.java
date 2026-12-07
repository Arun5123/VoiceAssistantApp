package com.example.voiceassistant.features.autoreply;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class TelegramDriverTest {
    @Test
    public void numbers() {
        assertEquals("919876543210", TelegramDriver.internationalDigits("098765 43210", "91"));
        assertEquals("447700900123", TelegramDriver.internationalDigits("+44 7700 900123", "91"));
        assertEquals("919876543210", TelegramDriver.internationalDigits("98765-43210", "91"));
    }

    @Test
    public void confirmsTheRightChat() {
        assertTrue(TelegramDriver.titleMatches(Arrays.asList("ravi kumar", "last seen recently"), "Ravi Kumar"));
        assertTrue(TelegramDriver.titleMatches(Arrays.asList("ravi kumar", "online"), "Ravi"));
        assertFalse(TelegramDriver.titleMatches(Arrays.asList("chats", "priya", "ravi said he would call you tomorrow about it okay"), "Ravi"));
        assertFalse(TelegramDriver.titleMatches(Arrays.asList("telegram", "search"), "Amma"));
    }
}
