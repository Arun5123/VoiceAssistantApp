package com.example.voiceassistant.features.music;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses the music-library commands. Pure Java so the phrasing can be unit-tested.
 *
 * Controls ("pause", "next", "what song is this") parse only while Jarvis's own player is running,
 * so they never take the media feature's controls for other apps. Radio, news, podcasts, games and
 * other apps' music are not parsed here at all.
 */
public final class MusicCommands {
    private MusicCommands() {}

    public enum Kind {
        /** "play a happy song", "play some sad songs": a mood from the phone's songs. */
        PLAY_MOOD,
        /** "play kadhal kadhal", "play songs by Anirudh": a title or artist, else a music search. */
        PLAY_TRACK,
        /** "play Kadhal Kadhal on YouTube", "search YouTube Music for X": a search in that app. */
        PLAY_YOUTUBE,
        /** "play song", "play songs", "play music", "play my songs": shuffle every song on the phone. */
        PLAY_ALL,
        /** "tag this song as happy", "this is a sad song": sets the mood the user chose. */
        TAG,
        NOW_PLAYING, PAUSE, RESUME, STOP, NEXT, PREVIOUS
    }

    public static final class Parsed {
        public final Kind kind;
        /** Mood key for PLAY_MOOD and TAG; "" otherwise. */
        public final String mood;
        /** Text to find: the title, artist or search words; for TAG the title ("" = the song playing). */
        public final String query;
        /** "songs by X". */
        public final boolean byArtist;
        /** PLAY_YOUTUBE: YouTube Music instead of YouTube. */
        public final boolean youtubeMusic;
        /** A song/music word was said, so a search without a local match is a song search. */
        public final boolean musicWord;

        Parsed(Kind kind, String mood, String query, boolean byArtist, boolean youtubeMusic, boolean musicWord) {
            this.kind = kind;
            this.mood = mood == null ? "" : mood;
            this.query = query == null ? "" : query;
            this.byArtist = byArtist;
            this.youtubeMusic = youtubeMusic;
            this.musicWord = musicWord;
        }

        @Override
        public String toString() {
            return kind + "/" + mood + "/'" + query + "'" + (byArtist ? "/by" : "") + (youtubeMusic ? "/ytmusic" : "");
        }
    }

    // ---------------------------------------------------------------- patterns

    private static final Pattern NOW_PLAYING = Pattern.compile(
            "^what(?:'s| is) (?:this |that |the current |playing )?(?:song|track|tune|music)(?: playing| called| that's playing| now| right now)?$"
            + "|^what(?:'s| is)(?: currently| now)? playing(?: now| right now)?$"
            + "|^which (?:song|track) (?:is this|is playing|is this one|is on|is it)(?: now| right now)?$"
            + "|^what (?:song|track) is (?:this|that|playing)$"
            + "|^(?:now playing|current song|current track|what am i listening to|name of (?:this|the|that) (?:song|track))$");

    private static final Pattern PAUSE = Pattern.compile(
            "^pause(?: the| this| my| it)?(?: music| song| track| playing| the song| this song| the music)?(?: now)?$");

    private static final Pattern RESUME = Pattern.compile(
            "^(?:resume|continue|unpause|play)(?: the| this| my| it)?(?: music| song| track| playing| it| again| the song| this song| the music)?$");

    private static final Pattern STOP = Pattern.compile(
            "^(?:stop|halt|end|turn off|switch off)(?: the| this| my| it)?(?: music| song| track| playing| it| the song| this song| the music| music playing)?$");

    private static final Pattern NEXT = Pattern.compile(
            "^(?:next|skip|skip (?:this|it|the song|this song|song|track)|next (?:song|track|one)|play (?:the )?next(?: song| track| one)?|play another(?: song| track)?)$");

    private static final Pattern PREVIOUS = Pattern.compile(
            "^(?:previous|prev|previous (?:song|track|one)|go back(?: a)? (?:song|track)|play (?:the )?previous(?: song| track)?)$");

    private static final String TAG_TARGET = "(?:this|that|it|this song|this one|that song|this track|the song|the current song|the current track|the song playing)";

    private static final Pattern TAG_CURRENT = Pattern.compile(
            "^(?:tag|mark|label) " + TAG_TARGET + "(?: song| track| one)? (?:as|under|to) (.+)$");

    private static final Pattern TAG_IS_A = Pattern.compile("^(?:this|that) (?:song|track|one) is (?:a |an )?(.+)$");

    private static final Pattern TAG_IS_A_SONG = Pattern.compile("^(?:this|that|it) is (?:a |an )?(.+?) (?:song|track|one)$");

    private static final Pattern TAG_TITLE = Pattern.compile("^(?:tag|mark|label) (.+?) (?:as|under|to) (.+)$");

    private static final String YT_APP = "(youtube music|yt music|youtube|you tube)";

    /** "play X on YouTube", "search X on YouTube Music". */
    private static final Pattern YT_ON = Pattern.compile(
            "^(?:play|put on|listen to|search|search for|find|look up|watch) (.+?) (?:on|in|using|from|at|via) " + YT_APP + "$");

    /** "search YouTube for X", "search YouTube Music X". */
    private static final Pattern YT_SEARCH = Pattern.compile(
            "^(?:search|search for|find|look up|look for|watch) " + YT_APP + " (?:for )?(.+)$");

    /** "open YouTube and play X". */
    private static final Pattern YT_OPEN = Pattern.compile(
            "^(?:open|launch|go to) " + YT_APP + " (?:and |then )?(?:play|search for|search|find) (.+)$");

    private static final Pattern PLAY_VERB = Pattern.compile(
            "^(play me|play|listen to me|i want to listen to|i want to hear|let me hear|let me listen to|can i listen to|listen to|put on|tune in to)\\s+(.+)$");

    private static final Pattern SONGS_BY = Pattern.compile("^(?:songs?|tracks?|music|hits|melodies) by (.+)$");

    /** Song-ish words a request may carry. Melody words stay in the query because they are also moods. */
    static final Pattern MUSIC_WORD = Pattern.compile(
            "\\b(?:songs?|music|tracks?|playlists?|hits|bgm|albums?|tunes?|jukebox|melody|melodies)\\b");

    /** What may be left of "play (some/my/local) song(s) (from my phone)" once the music word is gone: play everything. */
    private static final Pattern ALL_LOCAL = Pattern.compile(
            "^(?:(?:any|all|all of|all the|some|my|the|a|few|a few|local|offline|downloaded|saved|stored|random|shuffled?)\\s*)*"
            + "(?:(?:from|on|in) (?:my |the )?(?:phone|mobile|device|storage|songs folder))?(?:\\s*(?:please|for me|now))?$");

    private static final Pattern STRIP_MUSIC_WORD = Pattern.compile(
            "\\b(?:songs?|music|tracks?|playlists?|hits|bgm|albums?|tunes?|jukebox)\\b");

    private static final Pattern LEADING_DETERMINER = Pattern.compile(
            "^(?:me|some|a few|a|an|any|the|my|your|this|that|all|few|new|old)(?:\\s+|$)");

    /** Other things that have their own features: radio, news, podcasts, games, notes, timers. */
    private static final Pattern NOT_MINE = Pattern.compile(
            "\\b(?:radio|fm|station|stations|news|headlines?|podcasts?|audiobooks?|stories|story|jokes?|quiz|quizzes"
            + "|games?|riddles?|kural|thirukkural|poems?|voice notes?|voice messages?|recordings?|alarms?|timers?"
            + "|stopwatch|reminders?|chess|cricket|ludo|carrom|antakshari|tic tac toe|rock paper scissors|trivia"
            + "|wordle|hangman|bingo|twenty questions|weather|facts?)\\b");

    /** Named apps other than YouTube: the media feature opens those. */
    private static final Pattern OTHER_APP = Pattern.compile(
            "\\b(?:spotify|jiosaavn|jio saavn|saavn|gaana|apple music|amazon music|wynk|hungama)\\b");

    // ---------------------------------------------------------------- parsing

    /**
     * @param command English, lower-case command (punctuation may remain; it is cleaned here)
     * @param playing whether Jarvis's own music is playing or paused
     * @return the parsed command, or null when this is not a music-library command
     */
    public static Parsed parse(String command, boolean playing) {
        String s = clean(command);
        if (s.isEmpty()) return null;
        if (playing) {
            Parsed control = control(s);
            if (control != null) return control;
        }
        Parsed tag = tag(s, playing);
        if (tag != null) return tag;
        Parsed yt = youtube(s);
        if (yt != null) return yt;
        return play(s);
    }

    private static Parsed control(String s) {
        if (NOW_PLAYING.matcher(s).matches()) return of(Kind.NOW_PLAYING);
        if (PAUSE.matcher(s).matches()) return of(Kind.PAUSE);
        if (STOP.matcher(s).matches()) return of(Kind.STOP);
        if (RESUME.matcher(s).matches()) return of(Kind.RESUME);
        if (NEXT.matcher(s).matches()) return of(Kind.NEXT);
        if (PREVIOUS.matcher(s).matches()) return of(Kind.PREVIOUS);
        return null;
    }

    private static Parsed tag(String s, boolean playing) {
        Matcher m = TAG_CURRENT.matcher(s);
        if (m.matches()) {
            String mood = MusicMoods.spokenMood(m.group(1));
            if (mood == null || !playing) return null;
            return new Parsed(Kind.TAG, mood, "", false, false, false);
        }
        m = TAG_IS_A.matcher(s);
        if (m.matches()) {
            String mood = MusicMoods.spokenMood(m.group(1));
            if (mood == null || !playing) return null;
            return new Parsed(Kind.TAG, mood, "", false, false, false);
        }
        m = TAG_IS_A_SONG.matcher(s);
        if (m.matches()) {
            String mood = MusicMoods.spokenMood(m.group(1));
            if (mood == null || !playing) return null;
            return new Parsed(Kind.TAG, mood, "", false, false, false);
        }
        m = TAG_TITLE.matcher(s);
        if (m.matches()) {
            String title = stripDeterminers(STRIP_MUSIC_WORD.matcher(m.group(1)).replaceAll(" ").replaceAll("\\s+", " ").trim());
            String mood = MusicMoods.spokenMood(m.group(2));
            if (mood == null || title.isEmpty() || title.matches("^(?:this|that|it)\\b.*")) return null;
            return new Parsed(Kind.TAG, mood, title, false, false, false);
        }
        return null;
    }

    private static Parsed youtube(String s) {
        Matcher m = YT_ON.matcher(s);
        if (m.matches()) return youtube(m.group(1), m.group(2));
        m = YT_SEARCH.matcher(s);
        if (m.matches()) return youtube(m.group(2), m.group(1));
        m = YT_OPEN.matcher(s);
        if (m.matches()) return youtube(m.group(2), m.group(1));
        return null;
    }

    private static Parsed youtube(String rawQuery, String app) {
        if (NOT_MINE.matcher(rawQuery).find()) return null;
        String query = stripDeterminers(rawQuery.replaceAll("\\s+(?:please|for me)$", "").trim());
        if (query.isEmpty()) return null;
        boolean ytMusic = app.contains("music");
        return new Parsed(Kind.PLAY_YOUTUBE, "", query, false, ytMusic, MUSIC_WORD.matcher(query).find());
    }

    private static Parsed play(String s) {
        Matcher m = PLAY_VERB.matcher(s);
        if (!m.matches()) return null;
        String verb = m.group(1);
        String rest = m.group(2).trim();
        if (NOT_MINE.matcher(rest).find() || OTHER_APP.matcher(rest).find()) return null;
        boolean byArtist = false;
        Matcher by = SONGS_BY.matcher(rest);
        if (by.matches()) {
            byArtist = true;
            rest = by.group(1).trim();
        }
        boolean musicWord = byArtist || MUSIC_WORD.matcher(rest).find();
        String core = stripDeterminers(STRIP_MUSIC_WORD.matcher(rest).replaceAll(" ").replaceAll("\\s+", " ").trim());
        if (musicWord && !byArtist && ALL_LOCAL.matcher(core).matches()) {
            return new Parsed(Kind.PLAY_ALL, "", "", false, false, true);
        }
        if (core.isEmpty()) return null;
        String mood = MusicMoods.spokenMood(core);
        boolean oneWord = !core.contains(" ");
        if (mood != null && (musicWord || oneWord)) return new Parsed(Kind.PLAY_MOOD, mood, core, false, false, musicWord);
        if (verb.equals("put on") && !musicWord) return null;
        return new Parsed(Kind.PLAY_TRACK, "", core, byArtist, false, musicWord);
    }

    private static Parsed of(Kind kind) {
        return new Parsed(kind, "", "", false, false, false);
    }

    private static String stripDeterminers(String text) {
        String s = text.trim();
        Matcher m = LEADING_DETERMINER.matcher(s);
        while (m.find() && m.start() == 0) {
            s = s.substring(m.end()).trim();
            m = LEADING_DETERMINER.matcher(s);
        }
        return s.replaceAll("\\s+", " ").trim();
    }

    /**
     * Lower case, punctuation removed (apostrophes kept for "what's"), polite words and a trailing
     * "now" dropped. "Jarvis" at the start is dropped too.
     */
    static String clean(String command) {
        if (command == null) return "";
        String s = command.toLowerCase(Locale.ROOT).replace('’', '\'');
        s = s.replaceAll("[^\\p{L}\\p{M}\\p{Nd}' ]+", " ").replaceAll("\\s+", " ").trim();
        s = s.replaceAll("^(?:hey |ok |okay )?jarvis\\s+", "")
                .replaceAll("^(?:please|kindly|can you|could you|would you|will you|can u|could u)\\s+", "")
                .replaceAll("\\s+(?:please|for me|jarvis)$", "")
                .replaceAll("\\s+(?:right now|now)$", "");
        return s.trim();
    }
}
