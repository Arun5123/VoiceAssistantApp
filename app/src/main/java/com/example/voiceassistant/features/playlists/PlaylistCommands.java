package com.example.voiceassistant.features.playlists;

import com.example.voiceassistant.features.music.MusicTrack;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure voice grammar for play groups. {@link #plan} says what a spoken command asks for, or null when it is not
 * a group command. A command about a group only counts when the group exists (or, for "create", when it is
 * named), so "play a happy song", "add milk to my shopping list" and radio or YouTube requests are never taken.
 */
public final class PlaylistCommands {
    private PlaylistCommands() {
    }

    public enum Kind {
        LIST, CREATE, RENAME, DELETE, ADD_CURRENT, ADD_SONG, REMOVE_CURRENT, REMOVE_SONG, PLAY, SHUFFLE, PLAY_FROM, SHOW
    }

    /** What was asked. {@code group} is the stored group name (or the new name for CREATE); {@code to} the new name; {@code song} the spoken song. */
    public static final class Plan {
        public final Kind kind;
        public final String group;
        public final String to;
        public final String song;

        Plan(Kind kind, String group, String to, String song) {
            this.kind = kind;
            this.group = group == null ? "" : group;
            this.to = to == null ? "" : to;
            this.song = song == null ? "" : song;
        }
    }

    private static final String GROUP_WORD = "(?:play )?(?:group|playlist)s?";
    private static final String THIS_SONG = "(?:this|it|this song|the song|current song|the current song|the song playing|this one|that)";
    private static final Set<String> GENERIC_SONG = new HashSet<>(Arrays.asList(
            "songs", "song", "music", "tracks", "track", "something", "anything", "all", "all songs", "my songs", "some songs"));

    private static final Pattern LIST = Pattern.compile("(?i)" + 
            "(?:(?:list|show|tell me) (?:me )?(?:all )?(?:my )?(?:play )?(?:groups|playlists)"
            + "|(?:what|which) (?:play )?(?:groups|playlists) (?:do i have|have i got|are there))");
    private static final Pattern CREATE = Pattern.compile("(?i)" + 
            "(?:create|make|new|start|add) (?:a |an |one |another )?(?:new )?" + GROUP_WORD + " (?:called |named |that is called |as )?(.+)");
    private static final Pattern RENAME_A = Pattern.compile("(?i)" + "rename (?:the |my )?" + GROUP_WORD + " (.+?) to (.+)");
    private static final Pattern RENAME_B = Pattern.compile("(?i)" + "rename (?:the |my )?(.+?) " + GROUP_WORD + " to (.+)");
    private static final Pattern DELETE_A = Pattern.compile("(?i)" + "(?:delete|remove|drop|erase) (?:the |my )?" + GROUP_WORD + " (.+)");
    private static final Pattern DELETE_B = Pattern.compile("(?i)" + "(?:delete|remove|drop|erase) (?:the |my )?(.+?) " + GROUP_WORD);
    private static final Pattern REMOVE_CURRENT = Pattern.compile("(?i)" + "remove " + THIS_SONG + " (?:from|out of) (?:the |my )?(.+)");
    private static final Pattern REMOVE_SONG = Pattern.compile("(?i)" + "remove (.+?) (?:from|out of) (?:the |my )?(.+)");
    private static final Pattern ADD_CURRENT = Pattern.compile("(?i)" + "add " + THIS_SONG + " (?:to|into) (?:the |my )?(.+)");
    private static final Pattern ADD_SONG = Pattern.compile("(?i)" + "add (.+?) (?:to|into) (?:the |my )?(.+)");
    private static final Pattern PLAY_FROM = Pattern.compile("(?i)" + "(?:play|start|put on) (.+?) from (?:the |my )?(.+)");
    private static final Pattern SHUFFLE = Pattern.compile("(?i)" + "shuffle (.+)");
    private static final Pattern PLAY = Pattern.compile("(?i)" + "(?:play|start|put on) (.+)");
    private static final Pattern SHOW_A = Pattern.compile("(?i)" + "(?:whats|what is|what are|show|list|show me) (?:in|inside) (?:the |my )?(.+)");
    private static final Pattern SHOW_B = Pattern.compile("(?i)" + "(?:show|list|open) (?:me )?(?:the |my )?(.+?) " + GROUP_WORD);

    /**
     * The plan for a spoken command, or null. {@code names} are the stored group names; they decide which
     * commands are group commands at all.
     */
    public static Plan plan(String command, List<String> names) {
        String s = PlaylistNames.spaced(command);
        if (s.isEmpty()) return null;
        if (LIST.matcher(s).matches()) return new Plan(Kind.LIST, "", "", "");
        Matcher m;
        m = match(CREATE, s);
        if (m != null) {
            String name = PlaylistModel.cleanName(m.group(1));
            boolean bare = name.equalsIgnoreCase("called") || name.equalsIgnoreCase("named");
            return name.isEmpty() || bare ? null : new Plan(Kind.CREATE, name, "", "");
        }
        m = match(RENAME_A, s);
        if (m == null) m = match(RENAME_B, s);
        if (m != null) {
            String from = PlaylistNames.find(m.group(1), names);
            String to = PlaylistModel.cleanName(m.group(2));
            return from == null || to.isEmpty() ? null : new Plan(Kind.RENAME, from, to, "");
        }
        m = match(DELETE_A, s);
        if (m == null) m = match(DELETE_B, s);
        if (m != null) {
            String g = PlaylistNames.find(m.group(1), names);
            return g == null ? null : new Plan(Kind.DELETE, g, "", "");
        }
        m = match(REMOVE_CURRENT, s);
        if (m != null) {
            String g = PlaylistNames.find(m.group(1), names);
            return g == null ? null : new Plan(Kind.REMOVE_CURRENT, g, "", "");
        }
        m = match(REMOVE_SONG, s);
        if (m != null) {
            String g = PlaylistNames.find(m.group(2), names);
            return g == null || m.group(1).isEmpty() ? null : new Plan(Kind.REMOVE_SONG, g, "", m.group(1));
        }
        m = match(ADD_CURRENT, s);
        if (m != null) {
            String g = PlaylistNames.find(m.group(1), names);
            return g == null ? null : new Plan(Kind.ADD_CURRENT, g, "", "");
        }
        m = match(ADD_SONG, s);
        if (m != null) {
            String g = PlaylistNames.find(m.group(2), names);
            return g == null || m.group(1).isEmpty() ? null : new Plan(Kind.ADD_SONG, g, "", m.group(1));
        }
        m = match(PLAY_FROM, s);
        if (m != null) {
            String g = PlaylistNames.find(m.group(2), names);
            if (g == null) return null;
            if (GENERIC_SONG.contains(m.group(1))) return new Plan(Kind.PLAY, g, "", "");
            return new Plan(Kind.PLAY_FROM, g, "", m.group(1));
        }
        m = match(SHUFFLE, s);
        if (m != null) {
            String g = PlaylistNames.find(m.group(1), names);
            return g == null ? null : new Plan(Kind.SHUFFLE, g, "", "");
        }
        m = match(PLAY, s);
        if (m != null) {
            String g = PlaylistNames.find(m.group(1), names);
            return g == null ? null : new Plan(Kind.PLAY, g, "", "");
        }
        m = match(SHOW_A, s);
        if (m == null) m = match(SHOW_B, s);
        if (m != null) {
            String g = PlaylistNames.find(m.group(1), names);
            return g == null ? null : new Plan(Kind.SHOW, g, "", "");
        }
        return null;
    }

    private static Matcher match(Pattern p, String s) {
        Matcher m = p.matcher(s);
        return m.matches() ? m : null;
    }

    /**
     * The song a spoken name means among these songs: the one whose title is exactly it, else the one song whose
     * title contains it (4+ letters). Null when nothing or more than one fits.
     */
    public static MusicTrack findSong(String spoken, List<MusicTrack> songs) {
        if (songs == null || songs.isEmpty()) return null;
        String q = PlaylistNames.compact(spoken);
        if (q.isEmpty()) return null;
        MusicTrack exact = null;
        int exactHits = 0;
        for (MusicTrack t : songs) {
            if (PlaylistNames.compact(t.title).equals(q) || PlaylistNames.compact(t.title + t.artist).equals(q)) {
                exact = t;
                exactHits++;
            }
        }
        if (exactHits == 1) return exact;
        if (exactHits > 1 || q.length() < 4) return null;
        MusicTrack part = null;
        int partHits = 0;
        for (MusicTrack t : songs) {
            if (PlaylistNames.compact(t.title).contains(q)) {
                part = t;
                partHits++;
            }
        }
        return partHits == 1 ? part : null;
    }

    /** Position of {@code song} (by key) in the list, or -1. */
    public static int indexOf(List<MusicTrack> songs, MusicTrack song) {
        if (songs == null || song == null) return -1;
        for (int i = 0; i < songs.size(); i++) {
            if (songs.get(i).key().equals(song.key())) return i;
        }
        return -1;
    }

}
