package com.example.voiceassistant.features.music;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.music.MusicCommands.Kind;
import com.example.voiceassistant.features.music.MusicCommands.Parsed;
import com.example.voiceassistant.features.music.MusicPlan.Mode;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class MusicPlanTest {

    private static final MusicTrack KADHAL = new MusicTrack(1, "content://media/external/audio/media/1",
            "Kadhal Kadhal", "Anirudh Ravichander", "Album A", "Romantic", "Music/Tamil", 200_000);
    private static final MusicTrack HAPPY_DAYS = new MusicTrack(2, "content://media/external/audio/media/2",
            "Happy Days", "Yuvan Shankar Raja", "Album B", "Pop", "Music/Happy", 180_000);
    private static final MusicTrack KUTHU = new MusicTrack(3, "content://media/external/audio/media/3",
            "Kuthu Mass", "Anirudh", "Album C", "", "Music/Party", 210_000);
    private static final MusicTrack RINGTONE = new MusicTrack(4, "content://media/external/audio/media/4",
            "Kadhal Ringtone", "X", "", "Romantic", "Ringtones", 4_000);
    private static final List<MusicTrack> LIB = Arrays.asList(KADHAL, HAPPY_DAYS, KUTHU, RINGTONE);

    private static Parsed parse(String s) {
        return MusicCommands.parse(s, false);
    }

    private static Map<String, String> none() {
        return Collections.emptyMap();
    }

    @Test
    public void moodFromPhoneSongs() {
        MusicPlan plan = MusicPlan.decide(parse("play some romantic songs"), LIB, none());
        assertEquals(Mode.LOCAL_MOOD, plan.mode);
        assertEquals(Arrays.asList(KADHAL), plan.tracks);
    }

    @Test
    public void userTagsAddSongsToAMood() {
        Map<String, String> tags = new HashMap<>();
        tags.put(HAPPY_DAYS.key(), "romantic");
        MusicPlan plan = MusicPlan.decide(parse("play romantic songs"), LIB, tags);
        assertEquals(Mode.LOCAL_MOOD, plan.mode);
        assertTrue(plan.tracks.contains(HAPPY_DAYS));
        assertTrue(plan.tracks.contains(KADHAL));
        assertFalse(plan.tracks.contains(RINGTONE));
    }

    @Test
    public void moodWithNoLocalSongFallsBackToYouTube() {
        MusicPlan plan = MusicPlan.decide(parse("play devotional songs"), LIB, none());
        assertEquals(Mode.YOUTUBE, plan.mode);
        assertTrue(plan.fallback);
        assertEquals("devotional songs", plan.youtubeQuery);
        assertEquals("https://www.youtube.com/results?search_query=devotional+songs", plan.url());
    }

    @Test
    public void exactTitleBeatsEverything() {
        MusicPlan plan = MusicPlan.decide(parse("play kadhal kadhal"), LIB, none());
        assertEquals(Mode.LOCAL_TITLE, plan.mode);
        assertEquals(Arrays.asList(KADHAL), plan.tracks);
    }

    @Test
    public void artistNameFindsTheirSongs() {
        MusicPlan plan = MusicPlan.decide(parse("play songs by anirudh"), LIB, none());
        assertEquals(Mode.LOCAL_ARTIST, plan.mode);
        assertEquals(Arrays.asList(KADHAL, KUTHU), plan.tracks);
    }

    @Test
    public void looseTitleMatchNeedsEnoughWords() {
        MusicPlan loose = MusicPlan.decide(parse("play happy"), LIB, none());
        assertEquals(Mode.LOCAL_MOOD, loose.mode);
        MusicPlan partial = MusicPlan.decide(parse("play kuthu mass song"), LIB, none());
        assertEquals(Mode.LOCAL_TITLE, partial.mode);
        assertEquals(Arrays.asList(KUTHU), partial.tracks);
    }

    @Test
    public void unknownSongWithMusicWordGoesToYouTube() {
        MusicPlan plan = MusicPlan.decide(parse("play ilaiyaraaja songs"), LIB, none());
        assertEquals(Mode.YOUTUBE, plan.mode);
        assertTrue(plan.fallback);
        assertEquals("ilaiyaraaja songs", plan.youtubeQuery);
    }

    @Test
    public void unknownBareNameIsLeftToTheMediaFeature() {
        assertEquals(Mode.DEFER, MusicPlan.decide(parse("play zebra crossing"), LIB, none()).mode);
        assertEquals(Mode.DEFER, MusicPlan.decide(parse("play happy birthday"), LIB, none()).mode);
        assertEquals(Mode.DEFER, MusicPlan.decide(null, LIB, none()).mode);
    }

    @Test
    public void explicitYouTubeIsNeverLocal() {
        MusicPlan plan = MusicPlan.decide(parse("play kadhal kadhal on youtube music"), LIB, none());
        assertEquals(Mode.YOUTUBE, plan.mode);
        assertFalse(plan.fallback);
        assertTrue(plan.youtubeMusic);
        assertEquals("https://music.youtube.com/search?q=kadhal+kadhal+songs", plan.url());
    }

    @Test
    public void emptyLibraryStillPlansYouTube() {
        MusicPlan plan = MusicPlan.decide(parse("play sad songs"), Collections.<MusicTrack>emptyList(), none());
        assertEquals(Mode.YOUTUBE, plan.mode);
        assertNull(MusicPlan.findTitle(Collections.<MusicTrack>emptyList(), "kadhal"));
    }

    @Test
    public void queueKeepsTitleOrderAndShufflesMoods() {
        MusicPlan title = MusicPlan.decide(parse("play kadhal kadhal"), LIB, none());
        assertEquals(Arrays.asList(KADHAL), MusicPlan.queue(title, new Random(1)));

        List<MusicTrack> many = new ArrayList<>();
        for (int i = 0; i < 400; i++) {
            many.add(new MusicTrack(100 + i, "content://m/" + i, "Party " + i, "A", "", "Party", "Music", 200_000));
        }
        MusicPlan mood = MusicPlan.decide(parse("play party songs"), many, none());
        List<MusicTrack> q1 = MusicPlan.queue(mood, new Random(7));
        List<MusicTrack> q2 = MusicPlan.queue(mood, new Random(7));
        assertEquals(300, q1.size());
        assertEquals(q1, q2);
    }

    @Test
    public void findTitleExactThenLoose() {
        assertEquals(KADHAL, MusicPlan.findTitle(LIB, "kadhal kadhal"));
        assertEquals(KUTHU, MusicPlan.findTitle(LIB, "kuthu mass"));
        assertNull(MusicPlan.findTitle(LIB, "nothing like this"));
    }

    @Test
    public void youtubeQueryAndUrlEncoding() {
        assertEquals("tamil hit songs", MusicPlan.youtubeQuery(""));
        assertEquals("sad songs", MusicPlan.youtubeQuery("sad"));
        assertEquals("anirudh songs", MusicPlan.youtubeQuery("anirudh songs"));
        assertEquals("https://www.youtube.com/results?search_query=a+%26+b+songs",
                MusicPlan.youtubeUrl("a & b songs", false));
    }

    @Test
    public void youtubeRequestKindIsPreserved() {
        Parsed p = parse("play x on youtube");
        assertEquals(Kind.PLAY_YOUTUBE, p.kind);
        assertEquals(Mode.YOUTUBE, MusicPlan.decide(p, LIB, none()).mode);
    }
}
