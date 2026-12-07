package com.example.voiceassistant.features.safety;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.safety.SmsCommandParser.Command;

import org.junit.Test;

public class SmsCommandParserTest {
    private static final String CODE = "Tiger42x";

    @Test public void locateAndRing() {
        assertEquals(Command.LOCATE, SmsCommandParser.parse("Tiger42x locate", CODE, true));
        assertEquals(Command.RING, SmsCommandParser.parse("Tiger42x ring", CODE, true));
    }

    @Test public void forgivesCaseAndWhitespace() {
        assertEquals(Command.LOCATE, SmsCommandParser.parse("  tiger42X   Locate \n", CODE, true));
        assertEquals(Command.RING, SmsCommandParser.parse("TIGER42X RING", CODE, true));
    }

    @Test public void wrongCodeIgnored() {
        assertEquals(Command.NONE, SmsCommandParser.parse("Tiger42 locate", CODE, true));
        assertEquals(Command.NONE, SmsCommandParser.parse("Tiger42xx ring", CODE, true));
        assertEquals(Command.NONE, SmsCommandParser.parse("locate", CODE, true));
    }

    @Test public void extraWordsOrOtherCommandsIgnored() {
        assertEquals(Command.NONE, SmsCommandParser.parse("Tiger42x locate please", CODE, true));
        assertEquals(Command.NONE, SmsCommandParser.parse("hi Tiger42x locate", CODE, true));
        assertEquals(Command.NONE, SmsCommandParser.parse("Tiger42x wipe", CODE, true));
        assertEquals(Command.NONE, SmsCommandParser.parse("Tiger42x locate.", CODE, true));
        assertEquals(Command.NONE, SmsCommandParser.parse("", CODE, true));
        assertEquals(Command.NONE, SmsCommandParser.parse(null, CODE, true));
    }

    @Test public void disabledOrBadCodeNeverMatches() {
        assertEquals(Command.NONE, SmsCommandParser.parse("Tiger42x locate", CODE, false));
        assertEquals(Command.NONE, SmsCommandParser.parse("abc locate", "abc", true));
        assertEquals(Command.NONE, SmsCommandParser.parse(" locate", "", true));
        assertEquals(Command.NONE, SmsCommandParser.parse("locate locate", null, true));
    }

    @Test public void codeValidation() {
        assertTrue(SmsCommandParser.isValidCode("abc123"));
        assertTrue(SmsCommandParser.isValidCode(" abc123 "));
        assertFalse(SmsCommandParser.isValidCode("abc12"));
        assertFalse(SmsCommandParser.isValidCode("abc 1234"));
        assertFalse(SmsCommandParser.isValidCode(null));
    }

    @Test public void commandShapeIgnoresTheCode() {
        assertTrue(SmsCommandParser.looksLikeCommand("Tiger42x locate"));
        assertTrue(SmsCommandParser.looksLikeCommand("WrongCode RING"));
        assertTrue(SmsCommandParser.looksLikeCommand("  abcdef   ring "));
        // A first word shorter than any valid code can never be right, so it is not a guess worth counting.
        assertFalse(SmsCommandParser.looksLikeCommand("pls ring"));
        assertFalse(SmsCommandParser.looksLikeCommand("abcde locate"));
        assertFalse(SmsCommandParser.looksLikeCommand("Tiger42x locate please"));
        assertFalse(SmsCommandParser.looksLikeCommand("Tiger42x wipe"));
        assertFalse(SmsCommandParser.looksLikeCommand("locate"));
        assertFalse(SmsCommandParser.looksLikeCommand(null));
    }
}
