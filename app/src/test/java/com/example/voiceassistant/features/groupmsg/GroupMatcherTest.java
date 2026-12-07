package com.example.voiceassistant.features.groupmsg;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class GroupMatcherTest {
    private static final String WA = GroupCommand.WHATSAPP;
    private static final String TG = GroupCommand.TELEGRAM;

    private static final List<GroupMatcher.Group> KNOWN = Arrays.asList(
            new GroupMatcher.Group("Kutty Family ❤️", WA, 300),
            new GroupMatcher.Group("Office Team Alpha", WA, 200),
            new GroupMatcher.Group("Cricket Gang", TG, 100),
            new GroupMatcher.Group("College Friends 2010", WA, 50),
            new GroupMatcher.Group("School Friends", WA, 40));

    private static GroupMatcher.Result match(String spoken, String app, Map<String, String> aliases) {
        return GroupMatcher.match(spoken, app, aliases, KNOWN);
    }

    @Test
    public void savedAliasWinsAndKeepsTheApp() {
        Map<String, String> aliases = new HashMap<>();
        aliases.put("family", "Kutty Family");
        GroupMatcher.Result r = match("family", "", aliases);
        assertTrue(r.found());
        assertTrue(r.viaAlias);
        assertEquals("Kutty Family ❤️", r.best.title);
        assertEquals(WA, r.best.app);
    }

    @Test
    public void aliasToAGroupNeverSeenStillResolves() {
        Map<String, String> aliases = new HashMap<>();
        aliases.put("temple", "Temple Committee");
        GroupMatcher.Result r = match("temple", "", aliases);
        assertTrue(r.found());
        assertEquals("Temple Committee", r.best.title);
        assertEquals("", r.best.app);
    }

    @Test
    public void wordInTitleFindsTheGroup() {
        assertEquals("Kutty Family ❤️", match("family", "", null).best.title);
        assertEquals("Office Team Alpha", match("office", "", null).best.title);
        assertEquals("Cricket Gang", match("cricket", "", null).best.title);
    }

    @Test
    public void exactTitleIgnoringEmojiAndCase() {
        assertEquals("Kutty Family ❤️", match("kutty family", "", null).best.title);
    }

    @Test
    public void nearSpellingFromSpeech() {
        assertEquals("Kutty Family ❤️", match("kuty family", "", null).best.title);
    }

    @Test
    public void sharedWordAsksWhichOne() {
        GroupMatcher.Result r = match("friends", "", null);
        assertFalse(r.found());
        assertTrue(r.ambiguous());
        assertEquals(2, r.choices.size());
    }

    @Test
    public void moreWordsNarrowItDown() {
        assertEquals("School Friends", match("school friends", "", null).best.title);
        assertEquals("College Friends 2010", match("college friends", "", null).best.title);
    }

    @Test
    public void appFilterLeavesOtherAppsOut() {
        assertFalse(match("cricket", WA, null).found());
        assertTrue(match("cricket", TG, null).found());
    }

    @Test
    public void unknownGroupFindsNothing() {
        GroupMatcher.Result r = match("temple", "", null);
        assertFalse(r.found());
        assertFalse(r.ambiguous());
    }

    @Test
    public void sameTitleInTwoAppsIsAskedAbout() {
        List<GroupMatcher.Group> known = Arrays.asList(new GroupMatcher.Group("Family", WA, 1), new GroupMatcher.Group("Family", TG, 2));
        GroupMatcher.Result any = GroupMatcher.match("family", "", null, known);
        // exact title: the newest wins rather than a question
        assertTrue(any.found());
        assertEquals(TG, any.best.app);
        assertEquals(WA, GroupMatcher.match("family", WA, null, known).best.app);
    }

    @Test
    public void newestSightingOfTheSameGroupIsUsed() {
        List<GroupMatcher.Group> known = Arrays.asList(new GroupMatcher.Group("Office Team", WA, 1), new GroupMatcher.Group("Office Team", WA, 9));
        assertEquals(9, GroupMatcher.match("office", "", null, known).best.lastSeen);
    }

    @Test
    public void norm() {
        assertEquals("kutty family", GroupMatcher.norm("Kutty Family ❤️"));
        assertEquals("office", GroupMatcher.norm("Office Group"));
        assertEquals("r and d", GroupMatcher.norm("R&D"));
        assertEquals("café", GroupMatcher.norm("Café").replace("é", "é").replace("cafe", "café"));
        assertEquals("", GroupMatcher.norm(null));
    }

    @Test
    public void groupFromNotificationTitles() {
        assertEquals("Family", GroupMatcher.groupFromTitle("Family: Ravi"));
        assertEquals("Family", GroupMatcher.groupFromTitle("Ravi @ Family"));
        assertEquals("Family", GroupMatcher.groupFromTitle("Family (3 messages): Ravi"));
        assertNull(GroupMatcher.groupFromTitle("Ravi"));
    }

    @Test
    public void pickFromChoices() {
        List<GroupMatcher.Group> choices = Arrays.asList(new GroupMatcher.Group("College Friends 2010", WA, 1),
                new GroupMatcher.Group("School Friends", WA, 2));
        assertEquals("School Friends", GroupMsgFeature.pick("the second one", choices).title);
        assertEquals("College Friends 2010", GroupMsgFeature.pick("college", choices).title);
        assertEquals("School Friends", GroupMsgFeature.pick("school friends", choices).title);
        assertNull(GroupMsgFeature.pick("what's the weather", choices));
        List<GroupMatcher.Group> apps = Arrays.asList(new GroupMatcher.Group("Family", WA, 1), new GroupMatcher.Group("Family", TG, 2));
        assertEquals(TG, GroupMsgFeature.pick("on telegram", apps).app);
    }

    @Test
    public void emptyInputs() {
        assertFalse(GroupMatcher.match("", "", null, KNOWN).found());
        assertFalse(GroupMatcher.match("family", "", null, Collections.emptyList()).found());
    }
}
