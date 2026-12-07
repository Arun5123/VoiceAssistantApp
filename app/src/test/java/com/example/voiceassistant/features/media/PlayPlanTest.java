package com.example.voiceassistant.features.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.media.MediaCommands.App;

import org.junit.Test;

import java.util.Set;

public class PlayPlanTest {
    private static final Set<String> ALL = Set.of(PlayPlan.PKG_SPOTIFY, PlayPlan.PKG_YT_MUSIC, PlayPlan.PKG_YOUTUBE);
    private static final Set<String> YT_ONLY = Set.of(PlayPlan.PKG_YOUTUBE, PlayPlan.PKG_YT_MUSIC);

    @Test
    public void namedAppInstalled() {
        PlayPlan p = PlayPlan.choose(App.SPOTIFY, "anirudh songs", ALL);
        assertEquals(PlayPlan.Mode.PLAY_FROM_SEARCH, p.mode);
        assertEquals(PlayPlan.PKG_SPOTIFY, p.pkg);
        assertEquals("anirudh songs", p.query);
        assertFalse(p.fellBack);
    }

    @Test
    public void youtubeIsASearch() {
        PlayPlan p = PlayPlan.choose(App.YOUTUBE, "ilaiyaraaja", ALL);
        assertEquals(PlayPlan.Mode.YOUTUBE_SEARCH, p.mode);
        assertEquals(PlayPlan.PKG_YOUTUBE, p.pkg);
        assertEquals("ilaiyaraaja songs", p.query);
        assertEquals("https://www.youtube.com/results?search_query=ilaiyaraaja+songs", p.youtubeUrl());
    }

    @Test
    public void anyPrefersSpotifyThenYtMusicThenYoutube() {
        assertEquals(PlayPlan.PKG_SPOTIFY, PlayPlan.choose(App.ANY, "vijay songs", ALL).pkg);
        assertEquals(PlayPlan.PKG_YT_MUSIC, PlayPlan.choose(App.ANY, "vijay songs", YT_ONLY).pkg);
        PlayPlan p = PlayPlan.choose(App.ANY, "vijay songs", Set.of());
        assertEquals(PlayPlan.Mode.YOUTUBE_SEARCH, p.mode);
        assertNull(p.pkg);
    }

    @Test
    public void missingAppFallsBack() {
        PlayPlan p = PlayPlan.choose(App.SPOTIFY, "anirudh", YT_ONLY);
        assertTrue(p.fellBack);
        assertEquals(PlayPlan.PKG_YT_MUSIC, p.pkg);
        assertEquals("Spotify", p.requestedName);

        p = PlayPlan.choose(App.GAANA, "anirudh", Set.of(PlayPlan.PKG_YOUTUBE));
        assertTrue(p.fellBack);
        assertEquals(PlayPlan.Mode.YOUTUBE_SEARCH, p.mode);

        p = PlayPlan.choose(App.YOUTUBE_MUSIC, "anirudh", Set.of(PlayPlan.PKG_YOUTUBE));
        assertEquals(PlayPlan.Mode.YOUTUBE_SEARCH, p.mode);
        assertTrue(p.fellBack);
    }

    @Test
    public void emptyQuery() {
        assertEquals("tamil hit songs", PlayPlan.choose(App.YOUTUBE, "", ALL).query);
        assertEquals("", PlayPlan.choose(App.SPOTIFY, "", ALL).query);
    }
}
