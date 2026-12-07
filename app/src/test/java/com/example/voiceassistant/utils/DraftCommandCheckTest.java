package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.ConversationRig;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * BUG-B14-1: while a reply was being dictated, "answer everyone after 20 seconds" / "is call answering on" became the reply.
 * Confirm.commandOrDraft asks "Did you mean the command ..., or is that your reply?" for a feature's own command; plain
 * replies stay replies. The question is a claim, so the router's gate (ConversationRig) still clears it for stop and the time.
 */
public class DraftCommandCheckTest {
    private ConversationRig rig;
    private final List<String> drafts = new ArrayList<>();

    @Before
    public void setUp() {
        ConversationState.get().resetForTests(null);
        rig = new ConversationRig(null);
    }

    private boolean check(String words) {
        return Confirm.commandOrDraft(rig, words, words, drafts::add);
    }

    @Test
    public void featureCommandsLookLikeCommands() {
        for (String w : new String[]{"answer everyone after 20 seconds", "is call answering on", "turn off call answering",
                "play some music"}) {
            assertTrue(w, Confirm.looksLikeCommand(w));
        }
    }

    @Test
    public void realRepliesStayReplies() {
        for (String w : new String[]{"tell him I'm on the way", "ok see you at 5", "I'll call you later", "sorry I can't make it tonight",
                "yes I'll be there by 8", "on my way", "running late", "call me when you reach", "happy birthday da", "good morning",
                "good night", "thank you so much", "where are you", "i will reach home by 7", "did you eat", "busy now", "", null}) {
            assertFalse(w, Confirm.looksLikeCommand(w));
            assertFalse(w, check(w));
        }
        assertTrue(drafts.isEmpty());
    }

    @Test
    public void commandAsksAndReplyKeepsTheDraft() {
        assertTrue(check("answer everyone after 20 seconds"));
        assertTrue(rig.last(), rig.last().startsWith("Did you mean the command \"answer everyone after 20 seconds\", or is that your reply?"));
        assertEquals("owner", rig.user("reply"));
        assertEquals(List.of("answer everyone after 20 seconds"), drafts);
    }

    @Test
    public void aNoIsTheReplyAndNotTheCommandIsTheReply() {
        assertTrue(check("is call answering on"));
        assertEquals("owner", rig.user("no"));
        assertTrue(check("is call answering on"));
        assertEquals("owner", rig.user("not the command"));
        assertEquals(2, drafts.size());
    }

    @Test
    public void commandLeavesTheReplyAndNeverDrafts() {
        assertTrue(check("is call answering on"));
        assertEquals("owner", rig.user("command"));
        assertTrue(rig.said.toString(), rig.said.contains("Okay, leaving the reply."));
        assertTrue(drafts.isEmpty());
    }

    @Test
    public void stopTheTimeAndARepeatedCommandClearTheQuestion() {
        assertTrue(check("is call answering on"));
        assertEquals("released:STOP", rig.user("stop"));
        assertEquals("Okay, no reply.", rig.last());
        assertTrue(check("is call answering on"));
        assertEquals("released:RELEASE", rig.user("what time is it"));
        assertTrue(check("is call answering on"));
        assertEquals("said again: routed as the command", "released:RELEASE", rig.user("is call answering on"));
        assertTrue(drafts.isEmpty());
    }

    @Test
    public void somethingElseIsANewCommandAndTheDraftIsDropped() {
        assertTrue(check("is call answering on"));
        assertEquals("passed", rig.user("what is the weather like in chennai today"));
        assertTrue(drafts.isEmpty());
    }
}
