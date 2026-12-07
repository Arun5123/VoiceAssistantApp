package com.example.voiceassistant.features.media;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Decides how to play a song request: through a music app's "play from search" intent, or a YouTube
 * search. Pure Java so the choice can be unit-tested; {@link MediaFeature} turns it into an Intent.
 */
public final class PlayPlan {
    public static final String PKG_SPOTIFY = "com.spotify.music";
    public static final String PKG_YT_MUSIC = "com.google.android.apps.youtube.music";
    public static final String PKG_YOUTUBE = "com.google.android.youtube";
    public static final String PKG_JIOSAAVN = "com.jio.media.jiobeats";
    public static final String PKG_GAANA = "com.gaana";

    public enum Mode {
        /** MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH aimed at {@link #pkg}: the app starts playing. */
        PLAY_FROM_SEARCH,
        /** A YouTube results page (opens in the YouTube app when installed, else the browser). */
        YOUTUBE_SEARCH
    }

    public final Mode mode;
    /** Target package, or null for the browser. */
    public final String pkg;
    /** App name to speak ("Spotify"). */
    public final String appName;
    /** What is searched; "" means "just play something". */
    public final String query;
    /** True when the user named an app that isn't installed, so we fell back. */
    public final boolean fellBack;
    /** The app the user asked for, for the apology when {@link #fellBack}. */
    public final String requestedName;

    private PlayPlan(Mode mode, String pkg, String appName, String query, boolean fellBack, String requestedName) {
        this.mode = mode;
        this.pkg = pkg;
        this.appName = appName;
        this.query = query;
        this.fellBack = fellBack;
        this.requestedName = requestedName;
    }

    private static final Pattern MUSIC_WORD = Pattern.compile(
            "\\b(?:song|songs|music|album|playlist|track|tracks|hits|melodies|melody|bgm|jukebox|video|videos)\\b");

    /**
     * @param app       app the user named (ANY = pick the best installed one)
     * @param query     cleaned search text ("anirudh songs"), may be ""
     * @param installed packages that are installed (only the ones above matter)
     */
    public static PlayPlan choose(MediaCommands.App app, String query, Set<String> installed) {
        String q = query == null ? "" : query.trim();
        String wanted = pkgFor(app);
        if (wanted != null) {
            if (app == MediaCommands.App.YOUTUBE) {
                return youtube(q, installed, false, "YouTube");
            }
            if (installed.contains(wanted)) {
                return new PlayPlan(Mode.PLAY_FROM_SEARCH, wanted, nameFor(app), q, false, nameFor(app));
            }
            // Asked for an app that isn't installed: YouTube Music, then a YouTube search.
            if (installed.contains(PKG_YT_MUSIC) && app != MediaCommands.App.YOUTUBE_MUSIC) {
                return new PlayPlan(Mode.PLAY_FROM_SEARCH, PKG_YT_MUSIC, "YouTube Music", q, true, nameFor(app));
            }
            return youtube(q, installed, true, nameFor(app));
        }
        if (installed.contains(PKG_SPOTIFY)) {
            return new PlayPlan(Mode.PLAY_FROM_SEARCH, PKG_SPOTIFY, "Spotify", q, false, "Spotify");
        }
        if (installed.contains(PKG_YT_MUSIC)) {
            return new PlayPlan(Mode.PLAY_FROM_SEARCH, PKG_YT_MUSIC, "YouTube Music", q, false, "YouTube Music");
        }
        return youtube(q, installed, false, "YouTube");
    }

    private static PlayPlan youtube(String q, Set<String> installed, boolean fellBack, String requested) {
        String pkg = installed.contains(PKG_YOUTUBE) ? PKG_YOUTUBE : null;
        return new PlayPlan(Mode.YOUTUBE_SEARCH, pkg, "YouTube", youtubeQuery(q), fellBack, requested);
    }

    /** "ilaiyaraaja" -> "ilaiyaraaja songs", so YouTube shows music rather than interviews. */
    static String youtubeQuery(String q) {
        if (q.isEmpty()) return "tamil hit songs";
        return MUSIC_WORD.matcher(q).find() ? q : q + " songs";
    }

    /** The results page for {@link Mode#YOUTUBE_SEARCH}. */
    public String youtubeUrl() {
        return "https://www.youtube.com/results?search_query=" + RadioQuery.enc(query).replace("%20", "+");
    }

    static String pkgFor(MediaCommands.App app) {
        switch (app) {
            case SPOTIFY: return PKG_SPOTIFY;
            case YOUTUBE_MUSIC: return PKG_YT_MUSIC;
            case YOUTUBE: return PKG_YOUTUBE;
            case JIOSAAVN: return PKG_JIOSAAVN;
            case GAANA: return PKG_GAANA;
            default: return null;
        }
    }

    static String nameFor(MediaCommands.App app) {
        switch (app) {
            case SPOTIFY: return "Spotify";
            case YOUTUBE_MUSIC: return "YouTube Music";
            case YOUTUBE: return "YouTube";
            case JIOSAAVN: return "JioSaavn";
            case GAANA: return "Gaana";
            default: return "your music app";
        }
    }

    /** Title-cases the query for the spoken reply: "anirudh songs" -> "Anirudh songs". */
    public static String spokenQuery(String q) {
        if (q == null || q.isEmpty()) return "";
        return Character.toUpperCase(q.charAt(0)) + q.substring(1).toLowerCase(Locale.ROOT);
    }
}
