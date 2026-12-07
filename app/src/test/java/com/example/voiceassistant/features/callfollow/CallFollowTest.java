package com.example.voiceassistant.features.callfollow;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.callfollow.CallFollowRules.Action;
import com.example.voiceassistant.features.callfollow.CallFollowRules.Choice;

import org.junit.Test;

import java.util.Map;

public class CallFollowTest {
    private static CallFollowRules.Input call(long seconds) {
        CallFollowRules.Input in = new CallFollowRules.Input();
        in.number = "+91 98765 43210";
        in.seconds = seconds;
        return in;
    }

    private static Action act(CallFollowRules.Input in) {
        return CallFollowRules.decide(in).action;
    }

    // ---- decision table

    @Test
    public void answeredUnknownAsksByVoice() {
        assertEquals(Action.ASK_VOICE, act(call(45)));
    }

    @Test
    public void missedUnknownNotifies() {
        assertEquals(Action.NOTIFY, act(call(0)));
    }

    @Test
    public void answeredWhileQuietNotifiesInsteadOfSpeaking() {
        CallFollowRules.Input in = call(45);
        in.quiet = true;
        assertEquals(Action.NOTIFY, act(in));
    }

    @Test
    public void knownContactNeverAsks() {
        CallFollowRules.Input in = call(45);
        in.name = "Ravi";
        assertEquals(Action.NONE, act(in));
        in.seconds = 0;
        assertEquals(Action.NONE, act(in));
    }

    @Test
    public void unreadableContactsAskNothing() {
        CallFollowRules.Input in = call(45);
        in.contactsChecked = false;
        assertEquals(Action.NONE, act(in));
    }

    @Test
    public void outgoingAndOffAndHiddenAndShortAskNothing() {
        CallFollowRules.Input in = call(45);
        in.incoming = false;
        assertEquals(Action.NONE, act(in));
        in = call(45);
        in.enabled = false;
        assertEquals(Action.NONE, act(in));
        in = call(45);
        in.number = "";
        assertEquals(Action.NONE, act(in));
        in.number = "121";
        assertEquals(Action.NONE, act(in));
    }

    @Test
    public void skipCooldownBlockedAndDeclinedAskNothing() {
        CallFollowRules.Input in = call(0);
        in.skipActive = true;
        assertEquals(Action.NONE, act(in));
        in = call(0);
        in.blocked = true;
        assertEquals(Action.NONE, act(in));
        in = call(0);
        in.declinedByJarvis = true;
        assertEquals(Action.NONE, act(in));
    }

    @Test
    public void callNotesMergeOnlyForTheVoiceQuestion() {
        CallFollowRules.Input in = call(60);
        in.notesWouldAsk = true;
        CallFollowRules.Decision d = CallFollowRules.decide(in);
        assertEquals(Action.ASK_VOICE, d.action);
        assertTrue(d.mergeNotes);
        in.seconds = 0;
        assertFalse(CallFollowRules.decide(in).mergeNotes);
        in = call(60);
        assertFalse(CallFollowRules.decide(in).mergeNotes);
    }

    @Test
    public void skipListHoldsSevenDays() {
        long now = 1_000_000L;
        Map<String, Long> m = NumberList.put(NumberList.decode(""), "9876543210", now + CallFollowRules.SKIP_MS, now);
        assertTrue(NumberList.active(m, "9876543210", now + CallFollowRules.SKIP_MS - 1));
        assertFalse(NumberList.active(m, "9876543210", now + CallFollowRules.SKIP_MS + 1));
        assertFalse(NumberList.active(m, "9123456789", now));
        Map<String, Long> round = NumberList.decode(NumberList.encode(m));
        assertEquals(m, round);
        assertEquals(1, NumberList.decode("garbage;=;x=y;9876543210=5").size());
    }

    @Test
    public void expiredEntriesAreDroppedOnPut() {
        Map<String, Long> m = NumberList.put(NumberList.decode(""), "1111111111", 10, 0);
        m = NumberList.put(m, "2222222222", 20, 15);
        assertFalse(m.containsKey("1111111111"));
        assertTrue(m.containsKey("2222222222"));
    }

    // ---- numbers

    @Test
    public void numberKeysAndSpeech() {
        assertEquals("9876543210", CallFollowRules.key("+91 98765 43210"));
        assertEquals("9876543210", CallFollowRules.key("098765 43210"));
        assertEquals("98765 43210", CallFollowRules.spoken("+919876543210"));
        assertTrue(CallFollowRules.localSpamLook("140 1234 567"));
        assertFalse(CallFollowRules.localSpamLook("9876543210"));
    }

    // ---- the owner's answer

    @Test
    public void choicesAreParsed() {
        assertEquals(Choice.SAVE, CallFollowRules.parseChoice("save it"));
        assertEquals(Choice.SAVE, CallFollowRules.parseChoice("Save"));
        assertEquals(Choice.SAVE, CallFollowRules.parseChoice("yes save it"));
        assertEquals(Choice.BLOCK, CallFollowRules.parseChoice("block it"));
        assertEquals(Choice.BLOCK, CallFollowRules.parseChoice("it's spam"));
        assertEquals(Choice.SKIP, CallFollowRules.parseChoice("skip"));
        assertEquals(Choice.SKIP, CallFollowRules.parseChoice("not now"));
        assertEquals(Choice.SKIP, CallFollowRules.parseChoice("வேண்டாம்"));
        assertEquals(Choice.UNKNOWN, CallFollowRules.parseChoice("what time is it"));
        assertEquals(Choice.UNKNOWN, CallFollowRules.parseChoice("call amma"));
        assertEquals(Choice.UNKNOWN, CallFollowRules.parseChoice(""));
    }

    @Test
    public void namesAreCleaned() {
        assertEquals("Ravi", CallFollowRules.cleanName("ravi"));
        assertEquals("Ravi From Bank", CallFollowRules.cleanName("it's Ravi from bank"));
        assertEquals("Suresh", CallFollowRules.cleanName("his name is suresh"));
        assertEquals("", CallFollowRules.cleanName("never mind"));
        assertEquals("", CallFollowRules.cleanName("i don't know"));
        assertEquals("", CallFollowRules.cleanName("one two three four five six seven"));
        assertEquals("", CallFollowRules.cleanName(""));
    }

    // ---- lines

    @Test
    public void questionWordsAndSpamNote() {
        assertEquals("That was 98765 43210. Save it, block it, or skip?", CallFollowRules.question("9876543210", false, false));
        assertTrue(CallFollowRules.question("9876543210", true, false).contains("looks like spam"));
        assertTrue(CallFollowRules.missedText("9876543210", false, false, false).startsWith("Missed call from 98765 43210"));
        assertTrue(CallFollowRules.missedText("9876543210", false, false, false).endsWith("save, block or skip?"));
    }

    @Test
    public void blockLineIsHonestAboutWhichList() {
        String yes = CallFollowRules.blocked(true, false);
        String no = CallFollowRules.blocked(false, false);
        assertTrue(yes.contains("Jarvis's own block list"));
        assertTrue(yes.contains("separate"));
        assertTrue(no.contains("still ring"));
        assertTrue(no.contains("call screening"));
    }

    @Test
    public void quietModeParsing() {
        assertTrue(CallFollowRules.commsModeOn("mode\tdriving\nuntil\t2000", 1000));
        assertFalse(CallFollowRules.commsModeOn("mode\tdriving\nuntil\t2000", 3000));
        assertFalse(CallFollowRules.commsModeOn("", 1));
    }

    // ---- the switch phrases

    @Test
    public void switchPhrases() {
        assertEquals(-1, CallFollowFeature.parse("turn off unknown caller questions"));
        assertEquals(-1, CallFollowFeature.parse("stop asking me about unknown numbers"));
        assertEquals(1, CallFollowFeature.parse("turn on unknown caller questions"));
        assertEquals(1, CallFollowFeature.parse("start asking me about unknown callers"));
    }

    @Test
    public void switchPhrasesMustNotTrigger() {
        assertEquals(0, CallFollowFeature.parse("stop asking after calls"));
        assertEquals(0, CallFollowFeature.parse("who called me"));
        assertEquals(0, CallFollowFeature.parse("block this number"));
        assertEquals(0, CallFollowFeature.parse("turn on call screening"));
        assertEquals(0, CallFollowFeature.parse("that was spam"));
        assertEquals(0, CallFollowFeature.parse("call the unknown number"));
        assertEquals(0, CallFollowFeature.parse(null));
    }
}
