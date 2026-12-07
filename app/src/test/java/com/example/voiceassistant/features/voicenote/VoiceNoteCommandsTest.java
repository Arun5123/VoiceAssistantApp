package com.example.voiceassistant.features.voicenote;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class VoiceNoteCommandsTest {

    private static String p(String s) {
        VoiceNoteCommands.Parsed parsed = VoiceNoteCommands.parse(s);
        return parsed == null ? null : parsed.toString();
    }

    @Test
    public void occasionNotes() {
        assertEquals("arun|BIRTHDAY|whatsapp|null|null", p("send a birthday wish voice note to arun on whatsapp"));
        assertEquals("amma|GOOD_NIGHT|telegram|null|null", p("send amma a good-night voice message on telegram"));
        assertEquals("amma|GOOD_NIGHT|telegram|null|null", p("send amma a good night voice message on telegram"));
        assertEquals("priya|ANNIVERSARY|null|true|null", p("send priya an anniversary voice message in tamil"));
        assertEquals("ravi|CONGRATS|null|null|null", p("send a congratulations voice note to ravi"));
    }

    @Test
    public void ownWords() {
        assertEquals("ravi|null|null|null|i'll be late", p("send ravi a voice note in your voice saying i'll be late"));
        assertEquals("ravi|null|whatsapp|null|null", p("send ravi a voice message in your voice on whatsapp"));
    }

    @Test
    public void noName() {
        assertEquals("null|BIRTHDAY|null|null|null", p("send a birthday voice note"));
    }

    @Test
    public void leavesRecordedVoiceToMessaging() {
        assertNull(p("send a voice message to ravi")); // the user records their own voice
        assertNull(p("record a voice note for ravi"));
        assertNull(p("play my voice notes"));
        assertNull(p("send ravi a birthday wish")); // a text wish
        assertNull(p("what is a voice note"));
    }
}
