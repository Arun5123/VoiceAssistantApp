package com.example.voiceassistant.features.media;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses music and radio commands. Pure Java so the phrasings can be unit-tested.
 *
 * Phrasings are deliberately narrow: "stop" alone belongs to the built-in "end the conversation"
 * command unless the radio is playing, and "play my voice note" / "play a quiz" belong to other
 * features.
 */
public final class MediaCommands {
    private MediaCommands() {}

    public enum Kind { PAUSE, RESUME, STOP, NEXT, PREVIOUS, NOW_PLAYING, PLAY_SEARCH, RADIO_PLAY }

    /** What a control command is aimed at: the radio, other music apps, or whatever is playing. */
    public enum Target { ANY, MUSIC, RADIO }

    /** Music apps the user can name. */
    public enum App { ANY, SPOTIFY, YOUTUBE_MUSIC, YOUTUBE, JIOSAAVN, GAANA }

    public static final class Parsed {
        public final Kind kind;
        public final Target target;
        /** Search text for PLAY_SEARCH / station request for RADIO_PLAY ("" = default). */
        public final String query;
        public final App app;
        /**
         * PLAY_SEARCH said with "play" plus a music word or an app name ("play ring ring song"): handled in
         * the early pass so the built-in call/alarm/message rules don't grab words from a song title.
         */
        public final boolean explicit;

        Parsed(Kind kind, Target target, String query, App app) {
            this(kind, target, query, app, false);
        }

        Parsed(Kind kind, Target target, String query, App app, boolean explicit) {
            this.kind = kind;
            this.target = target;
            this.query = query;
            this.app = app;
            this.explicit = explicit;
        }

        @Override
        public String toString() {
            return kind + "/" + target + "/" + app + "/'" + query + "'";
        }
    }

    // ---------------------------------------------------------------- patterns

    private static final String MUSIC_NOUN = "(?:music|song|songs|track|playback|audio|player|video|tune|songs playing|music player)";
    private static final String RADIO_NOUN = "(?:radio|fm|fm radio|station|radio station|radio channel)";
    private static final String DET = "(?:the |this |my |that |your )?";

    private static final Pattern NOW_PLAYING = Pattern.compile(
            "^(?:(?:what|which)(?: is|'s)? (?:song|track|music|tune)(?: is| am i)?(?: this| that| playing| on| currently playing"
                    + "| playing now| playing right now| this now| listening to| i'm listening to)?(?: now| right now)?"
            + "|what(?: is|'s) (?:this|that|the current|the) (?:song|track|music|tune)(?: playing| that's playing| that is playing| called| now)?"
            + "|what(?: is|'s)(?: currently)? playing(?: now| right now| on my phone| on the phone)?"
            + "|(?:what(?: is|'s) )?(?:the )?name of (?:this|that|the current|the) (?:song|track)"
            + "|who(?: is|'s) (?:singing|the singer of|the artist of) (?:this|that)(?: song| track)?"
            + "|who (?:sings|sang) (?:this|that)(?: song| track)?"
            + "|now playing|current song|currently playing|what am i listening to)$");

    private static final Pattern RADIO_OFF = Pattern.compile(
            "^(?:stop|end|close|quit|turn off|switch off|shut off|shut down|pause)(?: playing)? " + DET + RADIO_NOUN + "(?: now)?$"
            + "|^(?:turn|switch|shut) " + DET + RADIO_NOUN + " off$"
            + "|^" + RADIO_NOUN + " (?:off|stop)$");

    private static final Pattern MUSIC_OFF = Pattern.compile(
            "^(?:stop|halt|end|turn off|switch off|shut off)(?: playing)? " + DET + MUSIC_NOUN + "(?: now)?$"
            + "|^stop playing$|^stop the music playing$"
            + "|^(?:turn|switch) " + DET + "(?:music|song|songs) off$");

    private static final Pattern PAUSE = Pattern.compile(
            "^pause(?: playing)?(?: " + DET + MUSIC_NOUN + ")?(?: now)?$");

    private static final Pattern RADIO_ON_AGAIN = Pattern.compile(
            "^(?:resume|continue|unpause|restart) " + DET + RADIO_NOUN + "$"
            + "|^(?:turn|switch|put) " + DET + RADIO_NOUN + " back on$");

    private static final Pattern RESUME = Pattern.compile(
            "^(?:resume|unpause)(?: playing)?(?: " + DET + MUSIC_NOUN + ")?$"
            + "|^(?:continue|restart)(?: playing)? " + DET + MUSIC_NOUN + "$|^continue playing$"
            + "|^play(?: some| a| my| the| any)? (?:music|song|songs)$|^play$|^play it$"
            + "|^(?:start|turn on|switch on)(?: the| my| some)? music$|^start playing(?: music| songs)?$");

    private static final Pattern NEXT_STATION = Pattern.compile(
            "^(?:play |go to |switch to |tune to |tune in to )?(?:the )?(?:next|another|different|other)(?: radio)? (?:station|channel|fm)$"
            + "|^(?:change|switch)(?: the| this)?(?: radio)? (?:station|channel)$|^skip(?: this| the)? station$");

    private static final Pattern PREVIOUS_STATION = Pattern.compile(
            "^(?:play |go to |go back to )?(?:the )?previous(?: radio)? (?:station|channel)$");

    private static final Pattern NEXT = Pattern.compile(
            "^(?:play |go to |skip to )?(?:the )?next(?: song| track| one| music| video)?$"
            + "|^skip(?: this| the)?(?: song| track| one| video)?$"
            + "|^(?:change|switch)(?: the| this)? (?:song|track)$|^(?:play )?(?:another|a different) (?:song|track)$");

    private static final Pattern PREVIOUS = Pattern.compile(
            "^(?:play |go to |go back to )?(?:the )?previous(?: song| track| one| video)?$"
            + "|^(?:play )?(?:the )?last (?:song|track) again$|^(?:go )?back(?: a| one)? (?:song|track)$");

    private static final Pattern BARE_STOP = Pattern.compile(
            "^(?:stop|stop it|stop that|pause|pause it|turn it off|switch it off|enough|that's enough|shut up|be quiet)$");

    /** Verbs that start a play request; "put" only counts with a music word (Tamil "போடு" -> "put"). */
    private static final Pattern PLAY_VERB = Pattern.compile(
            "^(?:play(?: me)?|i want to listen to|i want to hear|let me hear|let me listen to|can i listen to"
            + "|listen to|put on|put|tune in to|tune into|tune to|turn on|switch on|start)\\s+(.+)$");

    private static final Pattern OPEN_APP_AND_PLAY = Pattern.compile(
            "^(?:open|launch|go to|on) (spotify|youtube music|yt music|youtube|you tube|jiosaavn|jio saavn|saavn|gaana)"
            + "(?: and)? (?:play|search for|search) (.+)$");

    private static final Pattern APP_SUFFIX = Pattern.compile(
            "^(.*?)\\s*(?:\\b(?:on|in|using|from|with|via|at)\\s+)?(spotify|youtube music|yt music|youtube|you tube|jiosaavn|jio saavn|saavn|gaana)(?: app)?$");

    private static final Pattern RADIO_WORD = Pattern.compile("\\b(?:radio|fm|station|radio station)\\b");
    private static final Pattern STATION_BRAND = Pattern.compile(
            "\\b(?:hello fm|suryan|sooriyan|mirchi|big fm|radio city|bbc world service|bbc radio|rainbow fm|vividh bharati|aahaa fm|akashvani|all india radio)\\b");
    private static final Pattern MUSIC_WORD = Pattern.compile(
            "\\b(?:song|songs|music|album|playlist|track|tracks|hits|melodies|melody|bgm|ringtone|video songs?)\\b");

    /** Things other features play: games, voice notes, alarms. */
    private static final Pattern NOT_MUSIC = Pattern.compile(
            "\\b(?:game|games|quiz|puzzle|puzzles|riddle|riddles|antakshari|voice note|voice notes|recording|recordings|recorded"
            + "|memo|memos|voice message|voice messages|alarm|rock paper|tic tac|chess|cricket|football|ludo|carrom"
            + "|with me|a trick|tricks|stopwatch|timer|focus|pomodoro|reminder|notes|note|my last|the last)\\b");

    /** Turn-on targets that aren't music at all ("turn on the torch", "start a timer"). */
    private static final Pattern NOT_PLAYABLE = Pattern.compile(
            "\\b(?:torch|flashlight|light|wifi|wi-fi|bluetooth|data|hotspot|location|gps|mode|stopwatch|timer|session|camera|recording)\\b");

    /** Things people "want to hear" that other features answer: news, jokes, stories, the weather. */
    private static final Pattern NOT_SONG = Pattern.compile(
            "\\b(?:news|headlines|joke|jokes|story|stories|poem|poems|proverb|proverbs|kural|thirukkural|weather"
            + "|forecast|your voice|my voice|a fact|facts|quote|quotes|horoscope|score|scores)\\b");

    /** "listen to me", "let me hear that": not a song request. */
    private static final Pattern PRONOUN_ONLY = Pattern.compile(
            "^(?:me|this|that|it|him|her|them|us|you|this one|that one|carefully|again)$");

    private static final Pattern FILLER_QUERY = Pattern.compile(
            "^(?:some|a|any|the|my)?\\s*(?:music|song|songs|something|anything|a song|some songs|good music|nice music|nice songs|good songs)?$");

    // ---------------------------------------------------------------- parsing

    /**
     * @param c           English, lower-case, punctuation-stripped command
     * @param radioActive whether the in-app radio is playing (or tuning in): then "stop", "pause" and
     *                    "next" alone mean the radio
     * @return the parsed command, or null when it isn't a media command
     */
    public static Parsed parse(String c, boolean radioActive) {
        if (c == null) return null;
        String s = clean(c);
        if (s.isEmpty()) return null;

        if (NOW_PLAYING.matcher(s).matches()) return of(Kind.NOW_PLAYING, Target.ANY);

        if (RADIO_OFF.matcher(s).matches()) {
            return of(s.startsWith("pause") ? Kind.PAUSE : Kind.STOP, Target.RADIO);
        }
        if (radioActive && BARE_STOP.matcher(s).matches()) {
            return of(s.startsWith("pause") ? Kind.PAUSE : Kind.STOP, Target.RADIO);
        }
        if (MUSIC_OFF.matcher(s).matches()) return of(Kind.STOP, Target.ANY);
        if (PAUSE.matcher(s).matches()) return of(Kind.PAUSE, Target.ANY);
        if (RADIO_ON_AGAIN.matcher(s).matches()) return new Parsed(Kind.RADIO_PLAY, Target.RADIO, "", App.ANY);
        if (NEXT_STATION.matcher(s).matches()) return of(Kind.NEXT, Target.RADIO);
        if (PREVIOUS_STATION.matcher(s).matches()) return of(Kind.PREVIOUS, Target.RADIO);
        if (NEXT.matcher(s).matches()) return of(Kind.NEXT, Target.ANY);
        if (PREVIOUS.matcher(s).matches()) return of(Kind.PREVIOUS, Target.ANY);
        if (RESUME.matcher(s).matches()) return of(Kind.RESUME, Target.ANY);

        Matcher open = OPEN_APP_AND_PLAY.matcher(s);
        if (open.matches()) {
            String query = cleanQuery(open.group(2));
            if (NOT_MUSIC.matcher(query).find() || PRONOUN_ONLY.matcher(query).matches()) return null;
            return new Parsed(Kind.PLAY_SEARCH, Target.MUSIC, isFiller(query) ? "" : query, app(open.group(1)), true);
        }

        // Bare station names: "radio", "tamil fm", "radio mirchi", "hello fm".
        if (wordCount(s) <= 4 && !PLAY_VERB.matcher(s).matches() && (s.equals("radio") || s.equals("fm") || s.endsWith(" fm") || s.endsWith(" radio")
                || s.startsWith("radio ")) && !s.matches("^(?:what|who|how|why|when|where|is|are|does|do|can|which)\\b.*")) {
            return new Parsed(Kind.RADIO_PLAY, Target.RADIO, s, App.ANY);
        }

        Matcher play = PLAY_VERB.matcher(s);
        if (!play.matches()) return null;
        String verb = s.substring(0, play.start(1)).trim();
        String rest = play.group(1).trim();
        if (NOT_MUSIC.matcher(rest).find()) return null;

        boolean radio = RADIO_WORD.matcher(rest).find() || STATION_BRAND.matcher(rest).find();
        boolean looseVerb = verb.equals("put") || verb.equals("put on") || verb.equals("turn on")
                || verb.equals("switch on") || verb.equals("start") || verb.startsWith("tune");
        if (radio) {
            if (NOT_PLAYABLE.matcher(rest).find()) return null;
            return new Parsed(Kind.RADIO_PLAY, Target.RADIO, rest, App.ANY);
        }
        if (verb.startsWith("tune")) return null;
        if (NOT_SONG.matcher(rest).find() && !MUSIC_WORD.matcher(rest).find()) return null;

        App app = App.ANY;
        String query = rest;
        Matcher suffix = APP_SUFFIX.matcher(rest);
        if (suffix.matches()) {
            app = app(suffix.group(2));
            query = suffix.group(1);
        }
        // "put on the light", "start the stopwatch": these verbs only mean music with a music word or app.
        if (looseVerb && app == App.ANY && !MUSIC_WORD.matcher(query).find()) return null;
        if (NOT_PLAYABLE.matcher(query).find() && !MUSIC_WORD.matcher(query).find()) return null;
        query = cleanQuery(query);
        if (PRONOUN_ONLY.matcher(query).matches()) return null;
        boolean explicit = verb.startsWith("play") && (app != App.ANY || MUSIC_WORD.matcher(query).find());
        if (isFiller(query)) {
            return app == App.ANY ? of(Kind.RESUME, Target.ANY) : new Parsed(Kind.PLAY_SEARCH, Target.MUSIC, "", app, true);
        }
        return new Parsed(Kind.PLAY_SEARCH, Target.MUSIC, query, app, explicit);
    }

    private static Parsed of(Kind kind, Target target) {
        return new Parsed(kind, target, "", App.ANY);
    }

    static String clean(String c) {
        String s = " " + c.toLowerCase(java.util.Locale.ROOT).trim() + " ";
        s = s.replaceAll("\\bf\\s?\\.?\\s?m\\b\\.?", "fm")
                .replace(" f.m ", " fm ")
                .replaceAll("\\s+", " ");
        s = s.trim()
                .replaceAll("^(?:hey |ok |okay )?jarvis\\s+", "")
                .replaceAll("^(?:please|kindly|can you|could you|would you|will you)\\s+", "")
                .replaceAll("^(?:please)\\s+", "")
                .replaceAll("\\s+(?:please|for me|jarvis|now please)$", "")
                .replaceAll("\\s+(?:please|for me)$", "");
        return s.trim();
    }

    /** "some anirudh songs" -> "anirudh songs"; "song kaavaalaa" -> "kaavaalaa". */
    static String cleanQuery(String q) {
        String s = q.trim().replaceAll("\\s+", " ");
        s = s.replaceAll("^(?:me |some |a few |a |any |the )+", "");
        s = s.replaceAll("^(?:song|the song|track|the track)\\s+(?=\\S)", "");
        s = s.replaceAll("\\s+(?:now|right now|please|for me)$", "");
        return s.trim();
    }

    static boolean isFiller(String q) {
        return q.isEmpty() || FILLER_QUERY.matcher(q).matches();
    }

    static App app(String name) {
        switch (name) {
            case "spotify": return App.SPOTIFY;
            case "youtube music":
            case "yt music": return App.YOUTUBE_MUSIC;
            case "youtube":
            case "you tube": return App.YOUTUBE;
            case "jiosaavn":
            case "jio saavn":
            case "saavn": return App.JIOSAAVN;
            case "gaana": return App.GAANA;
            default: return App.ANY;
        }
    }

    private static int wordCount(String s) {
        return s.isEmpty() ? 0 : s.split("\\s+").length;
    }
}
