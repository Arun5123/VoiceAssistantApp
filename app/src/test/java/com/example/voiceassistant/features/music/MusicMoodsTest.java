package com.example.voiceassistant.features.music;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MusicMoodsTest {

    private static MusicTrack song(long id, String title, String genre, String folder) {
        return new MusicTrack(id, "content://media/external/audio/media/" + id, title, "Artist", "Album", genre, folder, 200_000);
    }

    @Test
    public void spokenMoodFromPlainWords() {
        assertEquals(MusicMoods.HAPPY, MusicMoods.spokenMood("happy"));
        assertEquals(MusicMoods.SAD, MusicMoods.spokenMood("sad"));
        assertEquals(MusicMoods.CALM, MusicMoods.spokenMood("relaxing"));
        assertEquals(MusicMoods.ENERGETIC, MusicMoods.spokenMood("workout"));
        assertEquals(MusicMoods.ROMANTIC, MusicMoods.spokenMood("melody"));
        assertEquals(MusicMoods.DEVOTIONAL, MusicMoods.spokenMood("bakthi"));
        assertEquals(MusicMoods.FOCUS, MusicMoods.spokenMood("study"));
        assertEquals(MusicMoods.PARTY, MusicMoods.spokenMood("kuthu"));
    }

    @Test
    public void spokenMoodIgnoresFillersAndMultiWordMoods() {
        assertEquals(MusicMoods.SAD, MusicMoods.spokenMood("some sad songs"));
        assertEquals(MusicMoods.ENERGETIC, MusicMoods.spokenMood("my workout songs"));
        assertEquals(MusicMoods.HAPPY, MusicMoods.spokenMood("feel good"));
        assertEquals(MusicMoods.DEVOTIONAL, MusicMoods.spokenMood("tamil bakthi"));
    }

    @Test
    public void spokenMoodRejectsSongTitlesAndMixedMoods() {
        assertNull(MusicMoods.spokenMood("happy birthday"));
        assertNull(MusicMoods.spokenMood("anirudh"));
        assertNull(MusicMoods.spokenMood("happy sad"));
        assertNull(MusicMoods.spokenMood("tamil songs"));
        assertNull(MusicMoods.spokenMood(""));
        assertNull(MusicMoods.spokenMood(null));
    }

    @Test
    public void userTagWinsOverKeywords() {
        MusicTrack t = song(1, "Happy Happy", "Pop", "Music/Party");
        Map<String, String> tags = new HashMap<>();
        tags.put(t.key(), MusicMoods.SAD);
        assertEquals(MusicMoods.HAPPY, MusicMoods.classify(t, Collections.<String, String>emptyMap()));
        assertEquals(MusicMoods.SAD, MusicMoods.classify(t, tags));
    }

    @Test
    public void keywordsFromGenreFolderTitleAndAlbum() {
        assertEquals(MusicMoods.DEVOTIONAL, MusicMoods.classify(song(2, "Song", "Devotional", ""), null));
        assertEquals(MusicMoods.ENERGETIC, MusicMoods.classify(song(3, "Song", "", "Music/Workout"), null));
        assertEquals(MusicMoods.PARTY, MusicMoods.classify(song(4, "Kuthu Kuthu", "", ""), null));
        assertEquals(MusicMoods.ROMANTIC, MusicMoods.classify(song(5, "Kadhal Varam", "", ""), null));
        assertEquals(MusicMoods.CALM, MusicMoods.classify(song(6, "Night", "Lo-Fi", ""), null));
    }

    @Test
    public void noKeywordMeansNoMood() {
        assertNull(MusicMoods.classify(song(7, "Zebra", "", "Music"), null));
        assertNull(MusicMoods.classify(null, null));
    }

    @Test
    public void tiesGoToTheEarlierMood() {
        // "sad" is listed before "romantic" in ALL, and both keywords appear once.
        MusicTrack t = song(8, "Sad Love", "", "");
        assertEquals(MusicMoods.SAD, MusicMoods.classify(t, null));
    }

    @Test
    public void tracksForFiltersByMoodAndSkipsRingtones() {
        MusicTrack romantic = song(9, "Kadhal Paadal", "Romantic", "Music");
        MusicTrack ringtone = new MusicTrack(10, "content://x/10", "Kadhal Ring", "A", "", "Romantic", "Ringtones", 5_000);
        MusicTrack other = song(11, "Party Time", "", "");
        List<MusicTrack> found = MusicMoods.tracksFor(
                java.util.Arrays.asList(romantic, ringtone, other), null, MusicMoods.ROMANTIC);
        assertEquals(1, found.size());
        assertTrue(found.contains(romantic));
    }

    @Test
    public void labelsInEnglishAndTamil() {
        assertEquals("happy", MusicMoods.label(MusicMoods.HAPPY, false));
        assertFalse(MusicMoods.label(MusicMoods.PARTY, true).isEmpty());
        assertEquals("", MusicMoods.label(null, false));
    }
}
