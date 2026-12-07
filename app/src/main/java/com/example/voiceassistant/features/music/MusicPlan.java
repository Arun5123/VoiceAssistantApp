package com.example.voiceassistant.features.music;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Decides where a play request goes: a song or mood from the phone, a YouTube / YouTube Music search,
 * or nowhere (the media feature handles it). Pure Java so the choice can be unit-tested.
 */
public final class MusicPlan {
    public enum Mode {
        /** Songs on the phone with the mood. */
        LOCAL_MOOD,
        /** A song on the phone with that title. */
        LOCAL_TITLE,
        /** Songs on the phone by that artist. */
        LOCAL_ARTIST,
        /** Every song on the phone, shuffled ("play song"); tracks may be empty: the feature explains why. */
        LOCAL_ALL,
        /** Open a YouTube or YouTube Music search. */
        YOUTUBE,
        /** Not a music-library request: leave it to the other features. */
        DEFER
    }

    private static final int MAX_QUEUE = 300;

    public final Mode mode;
    /** The mood for LOCAL_MOOD, else "". */
    public final String mood;
    /** What was searched or matched, as spoken ("kadhal kadhal", "sad songs"). */
    public final String query;
    /** Songs to play, in library order for titles and artists; shuffled by {@link #queue}. */
    public final List<MusicTrack> tracks;
    /** YOUTUBE: the search text sent to YouTube. */
    public final String youtubeQuery;
    /** YOUTUBE: YouTube Music instead of YouTube. */
    public final boolean youtubeMusic;
    /** YOUTUBE chosen because nothing matched on the phone, not because the user named YouTube. */
    public final boolean fallback;

    private MusicPlan(Mode mode, String mood, String query, List<MusicTrack> tracks, String youtubeQuery,
                      boolean youtubeMusic, boolean fallback) {
        this.mode = mode;
        this.mood = mood == null ? "" : mood;
        this.query = query == null ? "" : query;
        this.tracks = tracks == null ? Collections.<MusicTrack>emptyList() : tracks;
        this.youtubeQuery = youtubeQuery == null ? "" : youtubeQuery;
        this.youtubeMusic = youtubeMusic;
        this.fallback = fallback;
    }

    private static MusicPlan defer() {
        return new MusicPlan(Mode.DEFER, "", "", null, "", false, false);
    }

    /** The URL of the search results page for {@code search}. */
    public String url() {
        return youtubeUrl(youtubeQuery, youtubeMusic);
    }

    /**
     * @param p       the parsed request
     * @param library the phone's songs (may be empty)
     * @param tags    the user's mood tags by song key (may be empty)
     */
    public static MusicPlan decide(MusicCommands.Parsed p, List<MusicTrack> library, Map<String, String> tags) {
        if (p == null) return defer();
        List<MusicTrack> lib = library == null ? Collections.<MusicTrack>emptyList() : library;
        switch (p.kind) {
            case PLAY_MOOD: {
                String named = MusicMatch.norm(p.query);
                List<MusicTrack> exact = MusicMatch.titleExact(lib, named);
                if (!exact.isEmpty()) return new MusicPlan(Mode.LOCAL_TITLE, "", p.query, exact, null, false, false);
                List<MusicTrack> mood = MusicMoods.tracksFor(lib, tags, p.mood);
                if (!mood.isEmpty()) return new MusicPlan(Mode.LOCAL_MOOD, p.mood, p.mood, mood, null, false, false);
                String search = youtubeQuery(p.query);
                return new MusicPlan(Mode.YOUTUBE, "", p.query, null, search, false, true);
            }
            case PLAY_TRACK: {
                String q = MusicMatch.norm(p.query);
                if (q.isEmpty()) return defer();
                List<MusicTrack> titles = MusicMatch.titleExact(lib, q);
                if (!titles.isEmpty()) return new MusicPlan(Mode.LOCAL_TITLE, "", p.query, titles, null, false, false);
                List<MusicTrack> artists = MusicMatch.byArtist(lib, q);
                if (!artists.isEmpty()) return new MusicPlan(Mode.LOCAL_ARTIST, "", p.query, artists, null, false, false);
                List<MusicTrack> loose = MusicMatch.titleContains(lib, q);
                if (!loose.isEmpty()) return new MusicPlan(Mode.LOCAL_TITLE, "", p.query, loose, null, false, false);
                if (p.musicWord || p.byArtist) {
                    return new MusicPlan(Mode.YOUTUBE, "", p.query, null, youtubeQuery(p.query), false, true);
                }
                return defer();
            }
            case PLAY_ALL:
                return new MusicPlan(Mode.LOCAL_ALL, "", "", lib, null, false, false);
            case PLAY_YOUTUBE:
                return new MusicPlan(Mode.YOUTUBE, "", p.query, null, youtubeQuery(p.query), p.youtubeMusic, false);
            default:
                return defer();
        }
    }

    /**
     * The songs to play, in order. Titles keep their order; moods and artists are shuffled (with
     * {@code random}, so tests can fix the order). Capped at {@value #MAX_QUEUE}.
     */
    public static List<MusicTrack> queue(MusicPlan plan, Random random) {
        List<MusicTrack> out = new ArrayList<>(plan.tracks);
        if (plan.mode != Mode.LOCAL_TITLE) Collections.shuffle(out, random == null ? new Random() : random);
        if (out.size() > MAX_QUEUE) return new ArrayList<>(out.subList(0, MAX_QUEUE));
        return out;
    }

    /** The search text for YouTube: "songs" is added unless the words already say music. */
    public static String youtubeQuery(String q) {
        String s = q == null ? "" : q.trim();
        if (s.isEmpty()) return "tamil hit songs";
        return MusicCommands.MUSIC_WORD.matcher(s).find() ? s : s + " songs";
    }

    /** The results page: music.youtube.com for YouTube Music, else www.youtube.com. */
    public static String youtubeUrl(String search, boolean youtubeMusic) {
        String enc;
        try {
            enc = URLEncoder.encode(search == null ? "" : search, StandardCharsets.UTF_8.name());
        } catch (java.io.UnsupportedEncodingException e) {
            enc = "";
        }
        return youtubeMusic
                ? "https://music.youtube.com/search?q=" + enc
                : "https://www.youtube.com/results?search_query=" + enc;
    }

    /** The song named by a request: exact title first, then a title that contains the words. */
    public static MusicTrack findTitle(List<MusicTrack> library, String query) {
        String q = MusicMatch.norm(query);
        if (q.isEmpty() || library == null) return null;
        List<MusicTrack> exact = MusicMatch.titleExact(library, q);
        if (!exact.isEmpty()) return exact.get(0);
        List<MusicTrack> loose = MusicMatch.titleContains(library, q);
        return loose.isEmpty() ? null : loose.get(0);
    }
}
