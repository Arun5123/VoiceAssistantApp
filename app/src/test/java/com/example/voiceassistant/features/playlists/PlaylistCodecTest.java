package com.example.voiceassistant.features.playlists;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.playlists.PlaylistModel.Group;
import com.example.voiceassistant.features.playlists.PlaylistModel.Song;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class PlaylistCodecTest {

    @Test
    public void roundTripKeepsNamesAndSongsInOrder() {
        List<Group> groups = new ArrayList<>();
        Group w = new Group("Workout");
        w.songs.add(new Song("content://media/1", "Kadhal\tKadhal", "Anirudh\nR"));
        w.songs.add(new Song("content://media/2", "Back\\slash", ""));
        groups.add(w);
        groups.add(new Group("Car"));
        List<Group> back = PlaylistCodec.decode(PlaylistCodec.encode(groups));
        assertEquals(2, back.size());
        assertEquals("Workout", back.get(0).name());
        assertEquals("Kadhal\tKadhal", back.get(0).songs().get(0).title);
        assertEquals("Anirudh\nR", back.get(0).songs().get(0).artist);
        assertEquals("Back\\slash", back.get(0).songs().get(1).title);
        assertEquals("content://media/2", back.get(0).songs().get(1).key);
        assertEquals("Car", back.get(1).name());
        assertTrue(back.get(1).songs().isEmpty());
    }

    @Test
    public void emptyAndNullDecodeToNoGroups() {
        assertTrue(PlaylistCodec.decode(null).isEmpty());
        assertTrue(PlaylistCodec.decode("").isEmpty());
        assertEquals("", PlaylistCodec.encode(Collections.<Group>emptyList()));
    }

    @Test
    public void damagedLinesAreSkippedNotFatal() {
        String raw = "S\tcontent://orphan\tT\tA\n"          // song before any group
                + "G\tGood\n"
                + "S\tcontent://ok\tTitle\tArtist\n"
                + "S\tshort\tonly two\n"                  // wrong field count
                + "G\t   \n"                              // blank group name
                + "S\tcontent://after-blank\tX\tY\n"      // belongs to no group
                + "junk line\n";
        List<Group> g = PlaylistCodec.decode(raw);
        assertEquals(1, g.size());
        assertEquals(1, g.get(0).songs().size());
        assertEquals("Title", g.get(0).songs().get(0).title);
    }
}
