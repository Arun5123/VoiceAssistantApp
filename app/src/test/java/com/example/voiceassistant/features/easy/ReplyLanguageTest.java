package com.example.voiceassistant.features.easy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.easy.ReplyLanguage.Source;
import com.example.voiceassistant.features.easy.ReplyLanguage.State;

import org.junit.Test;

/** Batch 17 (P16b): Tamil replies by default in simple mode, without overriding the owner's own choice. */
public class ReplyLanguageTest {
    private static State st(boolean tamil, Source s, boolean before) {
        return new State(tamil, s, before);
    }

    @Test
    public void simpleModeTurnsTamilOnAndOffPutsEnglishBack() {
        State on = ReplyLanguage.simpleOn(st(false, Source.NONE, false));
        assertTrue(on.tamil);
        assertEquals(Source.SIMPLE, on.source);
        assertFalse(on.tamilBefore);
        State off = ReplyLanguage.simpleOff(on);
        assertFalse(off.tamil);
        assertEquals(Source.NONE, off.source);
    }

    @Test
    public void theOwnersEnglishIsNeverOverridden() {
        State owner = st(false, Source.OWNER, false);
        assertSame(owner, ReplyLanguage.simpleOn(owner));
        assertSame(owner, ReplyLanguage.simpleOff(owner));
    }

    @Test
    public void alreadyTamilStaysTamilAfterSimpleModeOff() {
        State byDefault = st(true, Source.NONE, true);
        State on = ReplyLanguage.simpleOn(byDefault);
        assertSame(byDefault, on);
        assertTrue(ReplyLanguage.simpleOff(on).tamil);
        State owner = st(true, Source.OWNER, true);
        assertTrue(ReplyLanguage.simpleOff(ReplyLanguage.simpleOn(owner)).tamil);
    }

    @Test
    public void replyInEnglishInsideSimpleModeWinsAndIsRemembered() {
        State on = ReplyLanguage.simpleOn(st(false, Source.NONE, false));
        State english = ReplyLanguage.owner(on, false, true);
        assertFalse(english.tamil);
        assertEquals(Source.OWNER, english.source);
        assertFalse(ReplyLanguage.simpleOff(english).tamil);
        // and the next time simple mode goes on, his English stays
        assertFalse(ReplyLanguage.simpleOn(ReplyLanguage.simpleOff(english)).tamil);
        // a real change from the Settings screen counts as his choice too
        assertEquals(Source.OWNER, ReplyLanguage.owner(on, false, false).source);
    }

    @Test
    public void spokenTamilInsideSimpleModeIsKeptAfterOff() {
        State on = ReplyLanguage.simpleOn(st(false, Source.NONE, false));
        State tamil = ReplyLanguage.owner(on, true, true);
        assertEquals(Source.OWNER, tamil.source);
        assertTrue(ReplyLanguage.simpleOff(tamil).tamil);
    }

    @Test
    public void savingSettingsUnchangedDoesNotLockInSimpleModesTamil() {
        State on = ReplyLanguage.simpleOn(st(false, Source.NONE, false));
        State saved = ReplyLanguage.owner(on, true, false);
        assertSame(on, saved);
        assertFalse(ReplyLanguage.simpleOff(saved).tamil);
        // and an unchanged English save does not make English "his choice"
        State plain = st(false, Source.NONE, false);
        assertSame(plain, ReplyLanguage.owner(plain, false, false));
        assertTrue(ReplyLanguage.simpleOn(plain).tamil);
    }

    @Test
    public void sourceKeysRoundTrip() {
        for (Source s : Source.values()) assertEquals(s, Source.of(s.key()));
        assertEquals(Source.NONE, Source.of(null));
        assertEquals(Source.NONE, Source.of("junk"));
    }

    @Test
    public void slowerSpeedAndItsRestore() {
        assertEquals(0.8f, ReplyLanguage.slowerRate(1.0f), 0.0001f);
        assertEquals(0.8f, ReplyLanguage.slowerRate(1.3f), 0.0001f);
        assertTrue(ReplyLanguage.slowerRate(0.8f) < 0);
        assertTrue(ReplyLanguage.slowerRate(0.6f) < 0);
        assertEquals(1.3f, ReplyLanguage.restoreRate(true, 0.8f, 1.3f), 0.0001f);
        assertEquals(1.0f, ReplyLanguage.restoreRate(true, 0.8f, 0f), 0.0001f);
        // not slowed by simple mode, or the owner changed the speed since: leave it
        assertTrue(ReplyLanguage.restoreRate(false, 0.8f, 1.0f) < 0);
        assertTrue(ReplyLanguage.restoreRate(true, 0.95f, 1.0f) < 0);
    }

    @Test
    public void simpleOnWordsHaveTamilAndAreShort() {
        State simple = st(true, Source.SIMPLE, false);
        Say s = EasyFeature.simpleOnSay(simple, true);
        assertTrue(s.ta.contains("தமிழில்"));
        assertTrue(s.ta.contains("reply in English"));
        assertTrue(s.ta.endsWith("?"));
        Say owner = EasyFeature.simpleOnSay(st(false, Source.OWNER, false), false);
        assertTrue(owner.en.contains("reply in Tamil"));
        assertFalse(owner.en.endsWith("?"));
        for (String sentence : s.ta.split("[.?]")) assertTrue(sentence, sentence.trim().split("\\s+").length <= 10);
    }
}
