package com.example.voiceassistant.features.playlists;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.music.MusicTrack;
import com.example.voiceassistant.features.playlists.PlaylistModel.Group;
import com.example.voiceassistant.features.playlists.PlaylistModel.Song;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

public class PlaylistModelTest {

    private static MusicTrack track(long id, String title, String artist) {
        return new MusicTrack(id, "content://media/external/audio/media/" + id, title, artist, "", "", "Music/", 200_000);
    }

    private static Song song(MusicTrack t) {
        return Song.of(t);
    }

    @Test
    public void createRefusesBlankAndDuplicateNames() {
        List<Group> g = new ArrayList<>();
        assertTrue(PlaylistModel.create(g, "Workout"));
        assertFalse(PlaylistModel.create(g, "workout"));
        assertFalse(PlaylistModel.create(g, "Work out"));
        assertFalse(PlaylistModel.create(g, "   "));
        assertFalse(PlaylistModel.create(g, "..."));
        assertEquals(Collections.singletonList("Workout"), PlaylistModel.names(g));
    }

    @Test
    public void cleanNameTrimsAndKeepsCase() {
        assertEquals("Car Songs", PlaylistModel.cleanName("  \"Car   Songs\" . "));
        assertEquals("", PlaylistModel.cleanName(" ' "));
    }

    @Test
    public void renameKeepsOrderAndRefusesClash() {
        List<Group> g = new ArrayList<>();
        PlaylistModel.create(g, "A");
        PlaylistModel.create(g, "B");
        assertTrue(PlaylistModel.rename(g, "a", "Alpha"));
        assertEquals(Arrays.asList("Alpha", "B"), PlaylistModel.names(g));
        assertFalse(PlaylistModel.rename(g, "Alpha", "b"));
        assertFalse(PlaylistModel.rename(g, "Missing", "C"));
        assertTrue(PlaylistModel.rename(g, "Alpha", "ALPHA"));
    }

    @Test
    public void deleteRemovesOnlyThatGroup() {
        List<Group> g = new ArrayList<>();
        PlaylistModel.create(g, "A");
        PlaylistModel.create(g, "B");
        assertTrue(PlaylistModel.delete(g, "a"));
        assertFalse(PlaylistModel.delete(g, "a"));
        assertEquals(Collections.singletonList("B"), PlaylistModel.names(g));
    }

    @Test
    public void addSkipsDuplicatesAndCreatesMissingGroup() {
        List<Group> g = new ArrayList<>();
        MusicTrack a = track(1, "Kadhal", "X");
        MusicTrack b = track(2, "Mazhai", "Y");
        assertEquals(2, PlaylistModel.add(g, "Rain", Arrays.asList(song(a), song(b))));
        assertEquals(0, PlaylistModel.add(g, "rain", Arrays.asList(song(a))));
        assertEquals(1, PlaylistModel.songs(g, "Rain").size() == 2 ? 1 : 0);
        assertEquals(0, PlaylistModel.add(g, "", Arrays.asList(song(a))));
    }

    @Test
    public void addKeepsOrderAndSkipsRepeatInsideOneCall() {
        List<Group> g = new ArrayList<>();
        MusicTrack a = track(1, "A", "x");
        MusicTrack b = track(2, "B", "x");
        assertEquals(2, PlaylistModel.add(g, "G", Arrays.asList(song(b), song(a), song(b))));
        List<Song> s = PlaylistModel.songs(g, "G");
        assertEquals("content://media/external/audio/media/2", s.get(0).key);
        assertEquals("content://media/external/audio/media/1", s.get(1).key);
    }

    @Test
    public void removeByKey() {
        List<Group> g = new ArrayList<>();
        MusicTrack a = track(1, "A", "x");
        MusicTrack b = track(2, "B", "x");
        PlaylistModel.add(g, "G", Arrays.asList(song(a), song(b)));
        HashSet<String> keys = new HashSet<>(Collections.singletonList(a.key()));
        assertEquals(1, PlaylistModel.remove(g, "G", keys));
        assertEquals(1, PlaylistModel.songs(g, "G").size());
        assertEquals(0, PlaylistModel.remove(g, "Nope", keys));
    }

    @Test
    public void moveReorders() {
        List<Group> g = new ArrayList<>();
        MusicTrack a = track(1, "A", "x");
        MusicTrack b = track(2, "B", "x");
        MusicTrack c = track(3, "C", "x");
        PlaylistModel.add(g, "G", Arrays.asList(song(a), song(b), song(c)));
        assertTrue(PlaylistModel.move(g, "G", 2, 0));
        List<Song> s = PlaylistModel.songs(g, "G");
        assertEquals("C", s.get(0).title);
        assertEquals("A", s.get(1).title);
        assertFalse(PlaylistModel.move(g, "G", 0, 3));
        assertFalse(PlaylistModel.move(g, "G", -1, 0));
        assertFalse(PlaylistModel.move(g, "Nope", 0, 1));
    }

    @Test
    public void relinkByKeyThenByTitleAndArtist() {
        MusicTrack old = track(7, "Kadhal Kadhal", "Anirudh");
        Song stored = song(old);
        MusicTrack rescanned = track(90, "Kadhal Kadhal", "Anirudh");
        List<MusicTrack> library = Arrays.asList(track(3, "Other", "Z"), rescanned);
        assertEquals(rescanned, PlaylistModel.relink(stored, library));
        assertEquals(rescanned, PlaylistModel.relink(new Song("content://gone/1", "kadhal kadhal", "anirudh"), library));
    }

    @Test
    public void relinkSkipsGoneSongsAndAmbiguousMatches() {
        Song gone = new Song("content://x/1", "Missing", "Nobody");
        assertNull(PlaylistModel.relink(gone, Collections.singletonList(track(1, "Other", "Z"))));
        List<MusicTrack> twins = Arrays.asList(track(1, "Same", "Artist"), track(2, "Same", "Artist"));
        assertNull(PlaylistModel.relink(new Song("content://x/9", "Same", "Artist"), twins));
        assertNull(PlaylistModel.relink(new Song("content://x/8", "Unknown song", ""), Collections.singletonList(track(1, "Unknown song", ""))));
    }

    @Test
    public void playableKeepsOrderSkipsGoneAndDuplicates() {
        MusicTrack a = track(1, "A", "x");
        MusicTrack b = track(2, "B", "x");
        List<Group> g = new ArrayList<>();
        PlaylistModel.add(g, "G", Arrays.asList(song(b), song(a)));
        Song gone = new Song("content://x/404", "Gone", "x");
        g.get(0).songs.add(gone);
        // The phone now has A and B under new URIs (rescan), so both relink by title and artist.
        List<MusicTrack> library = Arrays.asList(track(20, "A", "x"), track(21, "B", "x"));
        List<MusicTrack> out = PlaylistModel.playable(g, "G", library);
        assertEquals(2, out.size());
        assertEquals("B", out.get(0).title);
        assertEquals("A", out.get(1).title);
    }
}
