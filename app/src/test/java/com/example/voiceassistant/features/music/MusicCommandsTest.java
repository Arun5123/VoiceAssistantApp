package com.example.voiceassistant.features.music;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.music.MusicCommands.Kind;
import com.example.voiceassistant.features.music.MusicCommands.Parsed;

import org.junit.Test;

public class MusicCommandsTest {

    private static Parsed play(String s) {
        return MusicCommands.parse(s, false);
    }

    @Test
    public void moodRequests() {
        Parsed p = play("play a happy song");
        assertEquals(Kind.PLAY_MOOD, p.kind);
        assertEquals("happy", p.mood);
        assertEquals(Kind.PLAY_MOOD, play("play some sad songs").kind);
        assertEquals("sad", play("play some sad songs").mood);
        assertEquals("energetic", play("play my workout songs").mood);
        assertEquals("party", play("play kuthu songs").mood);
        assertEquals("happy", play("play happy").mood);
    }

    @Test
    public void titleAndArtistRequests() {
        Parsed title = play("play kadhal kadhal");
        assertEquals(Kind.PLAY_TRACK, title.kind);
        assertEquals("kadhal kadhal", title.query);
        assertFalse(title.musicWord);

        Parsed ring = play("play the song ring ring");
        assertEquals(Kind.PLAY_TRACK, ring.kind);
        assertEquals("ring ring", ring.query);
        assertFalse(ring.byArtist);

        Parsed byArtist = play("play songs by Anirudh");
        assertEquals(Kind.PLAY_TRACK, byArtist.kind);
        assertEquals("anirudh", byArtist.query);
        assertTrue(byArtist.byArtist);

        Parsed artistSongs = play("play anirudh songs");
        assertEquals("anirudh", artistSongs.query);
        assertTrue(artistSongs.musicWord);
    }

    @Test
    public void happyBirthdayIsATitleNotAMood() {
        Parsed p = play("play happy birthday");
        assertEquals(Kind.PLAY_TRACK, p.kind);
        assertEquals("happy birthday", p.query);
    }

    @Test
    public void youtubeRequests() {
        Parsed a = play("play kadhal kadhal on youtube");
        assertEquals(Kind.PLAY_YOUTUBE, a.kind);
        assertEquals("kadhal kadhal", a.query);
        assertFalse(a.youtubeMusic);

        Parsed b = play("play ilaiyaraaja on youtube music");
        assertEquals(Kind.PLAY_YOUTUBE, b.kind);
        assertTrue(b.youtubeMusic);
        assertEquals("ilaiyaraaja", b.query);

        Parsed c = play("search youtube for anirudh songs");
        assertEquals(Kind.PLAY_YOUTUBE, c.kind);
        assertEquals("anirudh songs", c.query);
        assertTrue(c.musicWord);

        Parsed d = play("open youtube and play kaathu vaakula");
        assertEquals(Kind.PLAY_YOUTUBE, d.kind);
        assertEquals("kaathu vaakula", d.query);

        Parsed e = play("search youtube music for sad songs");
        assertEquals(Kind.PLAY_YOUTUBE, e.kind);
        assertTrue(e.youtubeMusic);
    }

    @Test
    public void controlsOnlyWhileOwnPlayerRuns() {
        assertNull(MusicCommands.parse("pause", false));
        assertNull(MusicCommands.parse("next song", false));
        assertNull(MusicCommands.parse("what song is this", false));
        assertEquals(Kind.PAUSE, MusicCommands.parse("pause", true).kind);
        assertEquals(Kind.PAUSE, MusicCommands.parse("pause the music", true).kind);
        assertEquals(Kind.STOP, MusicCommands.parse("stop the music", true).kind);
        assertEquals(Kind.STOP, MusicCommands.parse("stop", true).kind);
        assertEquals(Kind.RESUME, MusicCommands.parse("resume", true).kind);
        assertEquals(Kind.RESUME, MusicCommands.parse("play", true).kind);
        assertEquals(Kind.NEXT, MusicCommands.parse("next song", true).kind);
        assertEquals(Kind.NEXT, MusicCommands.parse("skip", true).kind);
        assertEquals(Kind.PREVIOUS, MusicCommands.parse("previous song", true).kind);
        assertEquals(Kind.NOW_PLAYING, MusicCommands.parse("what song is this", true).kind);
        assertEquals(Kind.NOW_PLAYING, MusicCommands.parse("what's playing now", true).kind);
    }

    @Test
    public void tagRequests() {
        Parsed a = MusicCommands.parse("tag this song as happy", true);
        assertEquals(Kind.TAG, a.kind);
        assertEquals("happy", a.mood);
        assertEquals("", a.query);

        Parsed b = MusicCommands.parse("this is a sad song", true);
        assertEquals(Kind.TAG, b.kind);
        assertEquals("sad", b.mood);

        Parsed c = MusicCommands.parse("this song is romantic", true);
        assertEquals("romantic", c.mood);

        Parsed d = MusicCommands.parse("tag kadhal kadhal as romantic", false);
        assertEquals(Kind.TAG, d.kind);
        assertEquals("kadhal kadhal", d.query);
        assertEquals("romantic", d.mood);

        // Without playing music, "this is a sad song" is not ours.
        assertNull(MusicCommands.parse("this is a sad song", false));
        assertNull(MusicCommands.parse("this is a happy birthday song", true));
    }

    @Test
    public void mustNotTakeOtherFeaturesPhrases() {
        assertNull(play("play tamil fm"));
        assertNull(play("play radio mirchi"));
        assertNull(play("play the news"));
        assertNull(play("play a podcast"));
        assertNull(play("play a quiz"));
        assertNull(play("play chess"));
        assertNull(play("play my voice note"));
        assertNull(play("play anirudh songs on spotify"));
        assertNull(play("play anirudh on jiosaavn"));
        assertNull(play("play"));
        assertEquals(Kind.PLAY_ALL, play("play some songs").kind); // owner 2026-12-01: bare play shuffles phone songs
        assertNull(play("listen to me"));
        assertNull(play("put on the light"));
        assertNull(MusicCommands.parse("stop the radio", true));
        assertNull(MusicCommands.parse("stop the stopwatch", true));
    }

    @Test
    public void politePrefixesAreDropped() {
        Parsed p = play("hey jarvis please play some sad songs now");
        assertEquals(Kind.PLAY_MOOD, p.kind);
        assertEquals("sad", p.mood);
    }

    @Test
    public void barePlaySongShufflesThePhone() {
        for (String s : new String[] {"play song", "play songs", "play music", "play some music", "play my songs",
                "play a song", "play some songs from my phone", "play local songs", "play all my songs", "play songs please"}) {
            Parsed p = play(s);
            assertTrue(s, p != null && p.kind == Kind.PLAY_ALL);
        }
        assertEquals(Kind.PLAY_MOOD, play("play happy songs").kind);
        assertEquals(Kind.PLAY_TRACK, play("play songs by Anirudh").kind);
        assertNull(play("play music on spotify"));
        assertEquals(Kind.RESUME, MusicCommands.parse("play music", true).kind);
    }
}
