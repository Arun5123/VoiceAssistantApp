package com.example.voiceassistant.features.easy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.friend.Phone;
import com.example.voiceassistant.utils.ConfigManager;

import org.junit.Test;

/** Batch 17 (P16b): simple mode on the in-memory phone: Tamil and a slower voice on, and back off again. */
public class SimpleModeDefaultsTest {
    @Test
    public void speakSimplyTurnsOnTamilAndSlowerAndOffPutsThemBack() {
        Phone p = new Phone();
        assertFalse(ConfigManager.isTamilReplies(p.ctx));
        p.say("speak simply");
        assertTrue(ConfigManager.isTamilReplies(p.ctx));
        assertEquals(0.8f, ConfigManager.getTtsRate(p.ctx), 0.001f);
        assertTrue(p.conv.last(), p.conv.last().contains("தமிழில்"));
        p.say("yes");
        assertEquals(0.8f, ConfigManager.getTtsRate(p.ctx), 0.001f);
        p.say("turn off simple mode");
        assertFalse(ConfigManager.isTamilReplies(p.ctx));
        assertEquals(1.0f, ConfigManager.getTtsRate(p.ctx), 0.001f);
        assertTrue(p.conv.last(), p.conv.last().contains("normal way"));
    }

    @Test
    public void keepItSimpleFromPersonaDoesTheSame() {
        Phone p = new Phone();
        p.say("keep it simple");
        p.say("no");
        assertTrue(ConfigManager.isTamilReplies(p.ctx));
        assertEquals(0.8f, ConfigManager.getTtsRate(p.ctx), 0.001f);
        p.say("stop speaking simply");
        assertFalse(ConfigManager.isTamilReplies(p.ctx));
        assertEquals(1.0f, ConfigManager.getTtsRate(p.ctx), 0.001f);
    }

    @Test
    public void noToTheSpeedPutsTheOldSpeedBack() {
        Phone p = new Phone();
        ConfigManager.setTtsRate(p.ctx, 1.2f);
        p.say("speak simply");
        p.say("no");
        assertEquals(1.2f, ConfigManager.getTtsRate(p.ctx), 0.001f);
        assertTrue(ConfigManager.isTamilReplies(p.ctx));
    }

    @Test
    public void theOwnersSpokenEnglishIsKept() {
        Phone p = new Phone();
        ConfigManager.chooseTamilReplies(p.ctx, false);
        p.say("speak simply");
        assertFalse(ConfigManager.isTamilReplies(p.ctx));
        assertTrue(p.conv.last(), p.conv.last().contains("reply in Tamil"));
    }

    @Test
    public void replyInEnglishInsideSimpleModeWinsAndStays() {
        Phone p = new Phone();
        p.say("speak simply");
        p.say("yes");
        ConfigManager.setTamilReplies(p.ctx, false); // what SpeechProcessor does for "reply in English" today
        assertFalse(ConfigManager.isTamilReplies(p.ctx));
        p.say("turn off simple mode");
        p.say("speak simply");
        assertFalse("his English is remembered", ConfigManager.isTamilReplies(p.ctx));
    }

    @Test
    public void ownerSpeedChangeInsideSimpleModeIsNotUndone() {
        Phone p = new Phone();
        p.say("speak simply");
        p.say("yes");
        ConfigManager.setTtsRate(p.ctx, 0.95f); // "speak faster"
        p.say("turn off simple mode");
        assertEquals(0.95f, ConfigManager.getTtsRate(p.ctx), 0.001f);
    }

    @Test
    public void settingsSaveWithTheSameTamilDoesNotLockItIn() {
        Phone p = new Phone();
        p.say("speak simply");
        p.say("yes");
        ConfigManager.setTamilReplies(p.ctx, true); // Settings "Save" writes every field
        p.say("turn off simple mode");
        assertFalse(ConfigManager.isTamilReplies(p.ctx));
    }
}
