package com.example.voiceassistant.features.friend;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;

public class FriendIntentTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 13); // a Friday

    private static FriendIntent p(String s) {
        return FriendIntent.parse(s.toLowerCase(), null, TODAY);
    }

    private static void is(FriendIntent.Type t, String s) {
        FriendIntent i = p(s);
        assertNotNull("'" + s + "' not understood", i);
        assertEquals("'" + s + "'", t, i.type);
    }

    private static void none(String s) {
        FriendIntent i = p(s);
        assertNull("'" + s + "' wrongly taken as " + (i == null ? "" : i.type), i);
    }

    @Test
    public void selfHarmComesFirst() {
        is(FriendIntent.Type.CRISIS, "I want to die");
        is(FriendIntent.Type.CRISIS, "I'm so sad I want to end my life");
        is(FriendIntent.Type.CRISIS, "I don't want to live anymore");
        is(FriendIntent.Type.CRISIS, "I feel like killing myself");
        none("what is the suicide rate in India");
        none("I'm dying to see that movie");
        none("this heat is killing me");
    }

    @Test
    public void feelings() {
        is(FriendIntent.Type.FEELING, "I'm so sad today");
        is(FriendIntent.Type.FEELING, "I'm worried about my exam tomorrow");
        is(FriendIntent.Type.FEELING, "I feel lonely");
        is(FriendIntent.Type.FEELING, "my boss shouted at me");
        is(FriendIntent.Type.FEELING, "I'm so proud of my son");
        is(FriendIntent.Type.FEELING, "I'm exhausted");
        none("I'm stressed");           // health's breathing offer
        none("I'm feeling bored");      // games
        none("my battery is low");
        none("I'm low on battery");
    }

    @Test
    public void lifeEvents() {
        is(FriendIntent.Type.EVENT, "I have an interview tomorrow");
        is(FriendIntent.Type.EVENT, "my mother is in hospital");
        is(FriendIntent.Type.EVENT, "I'm starting gym from Monday");
        is(FriendIntent.Type.EVENT, "I have a presentation on Monday");
        is(FriendIntent.Type.EVENT, "my father's surgery is tomorrow");
        is(FriendIntent.Type.EVENT, "we are going on a trip to Ooty this weekend");
        none("remind me about my interview tomorrow");
        none("when is my interview");
        none("schedule an interview for tomorrow");
        none("what is the best way to prepare for an interview");
    }

    @Test
    public void winsAndChat() {
        is(FriendIntent.Type.WIN, "I got promoted");
        is(FriendIntent.Type.WIN, "I passed my exam");
        is(FriendIntent.Type.WIN, "I got the job");
        none("I got 5000 salary");
        is(FriendIntent.Type.CHAT, "talk to me");
        is(FriendIntent.Type.CHAT, "I'm bored");
        is(FriendIntent.Type.CHAT, "tell me something");
        is(FriendIntent.Type.CHAT, "let's chat");
        is(FriendIntent.Type.CHAT, "cheer me up");
    }

    @Test
    public void toneAndNames() {
        FriendIntent i = p("be more casual");
        assertEquals(FriendIntent.Type.TONE, i.type);
        assertTrue(i.relative && i.step == 1);
        assertEquals(Tone.Level.FORMAL, p("be formal").level);
        assertEquals(Tone.Level.CASUAL, p("talk to me like a friend").level);
        assertEquals(Tone.Level.NORMAL, p("talk normally").level);
        assertEquals("Chief", p("call me chief").nick);
        assertEquals("AK", FriendIntent.nickFrom("You can call me AK"));
        assertEquals("Chief", FriendIntent.nickFrom("call me chief"));
        assertEquals(FriendIntent.Type.CALL_ME_RESET, p("call me by my name").type);
        none("call me later");
        none("call me back");
        none("call me when you're free");
        none("call me sir");
    }

    @Test
    public void switches() {
        is(FriendIntent.Type.NUDGES_OFF, "stop friend nudges");
        is(FriendIntent.Type.NUDGES_OFF, "stop nagging me");
        is(FriendIntent.Type.NUDGES_ON, "turn on friend nudges");
        is(FriendIntent.Type.FOLLOWUPS_OFF, "stop asking about my life");
        is(FriendIntent.Type.FORGET, "forget about my interview");
        is(FriendIntent.Type.COMING_UP, "what's going on in my life");
        is(FriendIntent.Type.BETTER, "my mother is better now");
        is(FriendIntent.Type.ANNIVERSARY, "my work anniversary is 15 June");
        assertEquals("06-15", p("my work anniversary is 15 June").anniversary);
    }
}
