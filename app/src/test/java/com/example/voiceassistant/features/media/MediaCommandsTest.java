package com.example.voiceassistant.features.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import com.example.voiceassistant.features.media.MediaCommands.App;
import com.example.voiceassistant.features.media.MediaCommands.Kind;
import com.example.voiceassistant.features.media.MediaCommands.Parsed;
import com.example.voiceassistant.features.media.MediaCommands.Target;

import org.junit.Test;

public class MediaCommandsTest {

    private static Parsed p(String s) {
        return MediaCommands.parse(s, false);
    }

    private static void kind(String s, Kind k, Target t) {
        Parsed r = p(s);
        assertNotNull(s, r);
        assertEquals(s, k, r.kind);
        assertEquals(s, t, r.target);
    }

    @Test
    public void controls() {
        kind("pause the music", Kind.PAUSE, Target.ANY);
        kind("pause", Kind.PAUSE, Target.ANY);
        kind("play music", Kind.RESUME, Target.ANY);
        kind("resume music", Kind.RESUME, Target.ANY);
        kind("next song", Kind.NEXT, Target.ANY);
        kind("skip this song", Kind.NEXT, Target.ANY);
        kind("previous song", Kind.PREVIOUS, Target.ANY);
        kind("stop the music", Kind.STOP, Target.ANY);
        kind("start the music", Kind.RESUME, Target.ANY);
    }

    @Test
    public void radioControls() {
        kind("stop the radio", Kind.STOP, Target.RADIO);
        kind("turn off the fm", Kind.STOP, Target.RADIO);
        kind("pause the radio", Kind.PAUSE, Target.RADIO);
        kind("next station", Kind.NEXT, Target.RADIO);
        kind("change the station", Kind.NEXT, Target.RADIO);
        kind("previous station", Kind.PREVIOUS, Target.RADIO);
        Parsed r = p("resume the radio");
        assertEquals(Kind.RADIO_PLAY, r.kind);
        assertEquals("", r.query);
    }

    @Test
    public void bareStopOnlyMeansRadioWhilePlaying() {
        assertNull(p("stop"));
        assertNull(p("stop it"));
        Parsed r = MediaCommands.parse("stop", true);
        assertEquals(Kind.STOP, r.kind);
        assertEquals(Target.RADIO, r.target);
    }

    @Test
    public void nowPlaying() {
        kind("what song is this", Kind.NOW_PLAYING, Target.ANY);
        kind("what's playing", Kind.NOW_PLAYING, Target.ANY);
        kind("what song is playing", Kind.NOW_PLAYING, Target.ANY);
        kind("who sings this song", Kind.NOW_PLAYING, Target.ANY);
        kind("what is the name of this song", Kind.NOW_PLAYING, Target.ANY);
    }

    @Test
    public void playSearch() {
        Parsed r = p("play anirudh songs on spotify");
        assertEquals(Kind.PLAY_SEARCH, r.kind);
        assertEquals(App.SPOTIFY, r.app);
        assertEquals("anirudh songs", r.query);

        r = p("play ilaiyaraaja on youtube");
        assertEquals(App.YOUTUBE, r.app);
        assertEquals("ilaiyaraaja", r.query);

        r = p("play vijay songs");
        assertEquals(App.ANY, r.app);
        assertEquals("vijay songs", r.query);

        r = p("play some ar rahman songs on youtube music");
        assertEquals(App.YOUTUBE_MUSIC, r.app);
        assertEquals("ar rahman songs", r.query);

        r = p("open spotify and play kaavaalaa");
        assertEquals(App.SPOTIFY, r.app);
        assertEquals("kaavaalaa", r.query);

        r = p("put anirudh song");
        assertEquals(Kind.PLAY_SEARCH, r.kind);
    }

    @Test
    public void radioPlay() {
        Parsed r = p("play tamil fm");
        assertEquals(Kind.RADIO_PLAY, r.kind);
        assertEquals("tamil fm", r.query);
        assertEquals(Kind.RADIO_PLAY, p("play radio mirchi").kind);
        assertEquals(Kind.RADIO_PLAY, p("play hello fm").kind);
        assertEquals(Kind.RADIO_PLAY, p("play bbc world service").kind);
        assertEquals(Kind.RADIO_PLAY, p("turn on the radio").kind);
        assertEquals(Kind.RADIO_PLAY, p("tamil fm").kind);
    }

    @Test
    public void leavesOtherCommandsAlone() {
        assertNull(p("play a game"));
        assertNull(p("play my voice note"));
        assertNull(p("play a quiz with me"));
        assertNull(p("turn on the torch"));
        assertNull(p("turn on wifi"));
        assertNull(p("start a stopwatch"));
        assertNull(p("stop the stopwatch"));
        assertNull(p("start the timer"));
        assertNull(p("what is the weather"));
        assertNull(p("who is the singer of kaavaalaa"));
        assertNull(p("what is fm radio"));
        assertNull(p("open whatsapp"));
        assertNull(p("start focus mode"));
    }

    @Test
    public void controlSplit() {
        assertEquals(true, MediaFeature.isControl(p("stop the radio")));
        assertEquals(true, MediaFeature.isControl(p("resume the radio")));
        assertEquals(false, MediaFeature.isControl(p("play tamil fm")));
        assertEquals(false, MediaFeature.isControl(p("play ilaiyaraaja")));
        // "play" + a music word or app goes early so song titles can't trigger call/alarm built-ins.
        assertEquals(true, MediaFeature.isControl(p("play vijay songs")));
        assertEquals(true, MediaFeature.isControl(p("play ring ring song")));
        assertEquals(true, MediaFeature.isControl(p("play kaavaalaa on spotify")));
        assertEquals(false, MediaFeature.isControl(p("listen to anirudh songs")));
    }

    @Test
    public void notSongRequests() {
        assertNull(p("listen to me"));
        assertNull(p("let me hear that"));
        assertNull(p("i want to hear the news"));
        assertNull(p("i want to hear a story"));
        assertNull(p("listen to the weather forecast"));
        kind("i want to listen to anirudh", Kind.PLAY_SEARCH, Target.MUSIC);
        kind("play tamil news radio", Kind.RADIO_PLAY, Target.RADIO);
    }
}
