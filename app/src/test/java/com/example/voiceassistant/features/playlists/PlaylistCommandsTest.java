package com.example.voiceassistant.features.playlists;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.music.MusicTrack;
import com.example.voiceassistant.features.playlists.PlaylistCommands.Kind;
import com.example.voiceassistant.features.playlists.PlaylistCommands.Plan;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class PlaylistCommandsTest {

    private static final List<String> NAMES = Arrays.asList("Workout", "Car", "Shopping");

    private static Plan plan(String s) {
        return PlaylistCommands.plan(s, NAMES);
    }

    private static void is(String cmd, Kind kind, String group) {
        Plan p = plan(cmd);
        assertTrue("no plan for: " + cmd, p != null);
        assertEquals(cmd, kind, p.kind);
        assertEquals(cmd, group, p.group);
    }

    @Test
    public void listGroups() {
        assertEquals(Kind.LIST, plan("list my groups").kind);
        assertEquals(Kind.LIST, plan("show my play groups").kind);
        assertEquals(Kind.LIST, plan("what groups do I have").kind);
    }

    @Test
    public void createNamesTheGroup() {
        Plan p = plan("create a group called Dance");
        assertEquals(Kind.CREATE, p.kind);
        assertEquals("Dance", p.group);
        assertEquals("Car", plan("make a new play group named Car").group);
        assertEquals("Dance", plan("make a playlist named Dance").group);
        assertNull(plan("create a group called"));
    }

    @Test
    public void playAndShuffleNeedAnExistingGroup() {
        is("play Workout", Kind.PLAY, "Workout");
        is("play my Workout group", Kind.PLAY, "Workout");
        is("play group Workout", Kind.PLAY, "Workout");
        is("play work out", Kind.PLAY, "Workout");
        is("shuffle Workout", Kind.SHUFFLE, "Workout");
        is("play my car songs", Kind.PLAY, "Car");
        assertNull(plan("play Holiday"));
        assertNull(plan("play a happy song"));
        assertNull(plan("play songs on youtube"));
        assertNull(plan("play my songs"));
        assertNull(plan("play the radio"));
    }

    @Test
    public void playSongFromGroup() {
        Plan p = plan("play Kadhal Kadhal from Workout");
        assertEquals(Kind.PLAY_FROM, p.kind);
        assertEquals("Workout", p.group);
        assertEquals("Kadhal Kadhal", p.song);
        assertEquals(Kind.PLAY, plan("play songs from workout").kind);
        assertNull(plan("play news from BBC"));
    }

    @Test
    public void showContents() {
        is("what's in Workout", Kind.SHOW, "Workout");
        is("whats in my car group", Kind.SHOW, "Car");
        is("show my workout playlist", Kind.SHOW, "Workout");
        assertNull(plan("what's in my fridge"));
    }

    @Test
    public void addCurrentSongAndNamedSong() {
        is("add this song to Workout", Kind.ADD_CURRENT, "Workout");
        is("add this to my workout", Kind.ADD_CURRENT, "Workout");
        Plan p = plan("add Kadhal to my workout group");
        assertEquals(Kind.ADD_SONG, p.kind);
        assertEquals("Workout", p.group);
        assertEquals("Kadhal", p.song);
    }

    @Test
    public void addToShoppingListIsNotAGroupCommand() {
        // "Shopping" is a group here, but "my shopping list" is the shopping feature's phrase.
        assertNull(plan("add milk to my shopping list"));
        assertNull(plan("add milk to the list"));
        assertNull(plan("add a reminder to call mum"));
    }

    @Test
    public void removeSongOrCurrent() {
        is("remove this song from Workout", Kind.REMOVE_CURRENT, "Workout");
        Plan p = plan("remove Kadhal from Workout");
        assertEquals(Kind.REMOVE_SONG, p.kind);
        assertEquals("Kadhal", p.song);
        assertNull(plan("remove milk from my shopping list"));
        assertNull(plan("remove this song from my notes"));
    }

    @Test
    public void renameAndDelete() {
        Plan r = plan("rename group Workout to Gym");
        assertEquals(Kind.RENAME, r.kind);
        assertEquals("Workout", r.group);
        assertEquals("Gym", r.to);
        Plan r2 = plan("rename my car group to Drive");
        assertEquals("Car", r2.group);
        assertEquals("Drive", r2.to);
        is("delete group Workout", Kind.DELETE, "Workout");
        is("delete my car group", Kind.DELETE, "Car");
        assertNull(plan("delete group Holiday"));
        assertNull(plan("delete the group"));
    }

    @Test
    public void unrelatedCommandsAreNotTaken() {
        assertNull(plan("what is the weather"));
        assertNull(plan("play the radio"));
        assertNull(plan(""));
        assertNull(plan(null));
    }

    @Test
    public void findSongPrefersExactTitleThenUniquePart() {
        List<MusicTrack> songs = Arrays.asList(
                new MusicTrack(1, "content://1", "Kadhal Kadhal", "Anirudh", "", "", "", 200_000),
                new MusicTrack(2, "content://2", "Mazhai", "Anirudh", "", "", "", 200_000));
        assertEquals(1, PlaylistCommands.findSong("kadhal kadhal", songs).id);
        assertEquals(1, PlaylistCommands.findSong("kadhal", songs).id);
        assertNull(PlaylistCommands.findSong("anirudh", songs));
        assertNull(PlaylistCommands.findSong("zzz", songs));
        assertNull(PlaylistCommands.findSong("", songs));
        assertEquals(1, PlaylistCommands.indexOf(songs, songs.get(1)));
        assertEquals(-1, PlaylistCommands.indexOf(Collections.<MusicTrack>emptyList(), songs.get(0)));
    }
}
