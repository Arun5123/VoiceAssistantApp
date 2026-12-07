package com.example.voiceassistant.features.playlists;

import com.example.voiceassistant.features.music.MusicTrack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure model of play groups: an ordered list of groups, each an ordered list of songs. Songs are kept by
 * {@link MusicTrack#key()} plus title and artist, so a group can find its song again after a rescan changed the URI.
 * Operations work on the list they are given and return what happened; no Android, no storage.
 */
public final class PlaylistModel {
    private PlaylistModel() {
    }

    /** One song as a group remembers it. */
    public static final class Song {
        public final String key;
        public final String title;
        public final String artist;

        public Song(String key, String title, String artist) {
            this.key = key == null ? "" : key;
            this.title = title == null ? "" : title;
            this.artist = artist == null ? "" : artist;
        }

        public static Song of(MusicTrack t) {
            return new Song(t.key(), t.title, t.artist);
        }
    }

    /** A named group. The name is what the owner typed (case kept); matching ignores case and spacing. */
    public static final class Group {
        String name;
        final List<Song> songs = new ArrayList<>();

        public Group(String name) {
            this.name = name == null ? "" : name;
        }

        public String name() {
            return name;
        }

        public List<Song> songs() {
            return new ArrayList<>(songs);
        }
    }

    /** Trims, collapses spaces and drops quotes or punctuation around the name. "" when nothing is left. */
    public static String cleanName(String s) {
        if (s == null) return "";
        String t = s.trim().replaceAll("\\s+", " ");
        int a = 0;
        int b = t.length();
        while (a < b && isEdge(t.charAt(a))) a++;
        while (b > a && isEdge(t.charAt(b - 1))) b--;
        t = t.substring(a, b).trim();
        return PlaylistNames.compact(t).isEmpty() ? "" : t;
    }

    private static boolean isEdge(char ch) {
        return Character.isWhitespace(ch) || "\"'“”‘’.,:;!?".indexOf(ch) >= 0;
    }

    /** Index of the group with this name (same name rule as {@link PlaylistNames#same}), or -1. */
    public static int indexOf(List<Group> groups, String name) {
        if (groups == null || name == null) return -1;
        for (int i = 0; i < groups.size(); i++) {
            if (PlaylistNames.same(groups.get(i).name, name)) return i;
        }
        return -1;
    }

    public static List<String> names(List<Group> groups) {
        List<String> out = new ArrayList<>();
        for (Group g : groups) out.add(g.name);
        return out;
    }

    /** Adds an empty group at the end; false when the name is empty or already used. */
    public static boolean create(List<Group> groups, String name) {
        String n = cleanName(name);
        if (n.isEmpty() || indexOf(groups, n) >= 0) return false;
        groups.add(new Group(n));
        return true;
    }

    /** Renames a group; false when {@code from} is missing, {@code to} is empty or another group already has it. */
    public static boolean rename(List<Group> groups, String from, String to) {
        int i = indexOf(groups, from);
        String n = cleanName(to);
        if (i < 0 || n.isEmpty()) return false;
        int j = indexOf(groups, n);
        if (j >= 0 && j != i) return false;
        groups.get(i).name = n;
        return true;
    }

    public static boolean delete(List<Group> groups, String name) {
        int i = indexOf(groups, name);
        if (i < 0) return false;
        groups.remove(i);
        return true;
    }

    /** Adds songs not already in the group; creates the group when missing. Returns how many were added. */
    public static int add(List<Group> groups, String name, List<Song> songs) {
        int i = indexOf(groups, name);
        if (i < 0) {
            if (!create(groups, name)) return 0;
            i = groups.size() - 1;
        }
        Group g = groups.get(i);
        int added = 0;
        for (Song s : songs) {
            if (s == null || s.key.isEmpty() || hasKey(g, s.key)) continue;
            g.songs.add(s);
            added++;
        }
        return added;
    }

    /** Removes the songs with these keys. Returns how many were removed. */
    public static int remove(List<Group> groups, String name, Set<String> keys) {
        int i = indexOf(groups, name);
        if (i < 0) return 0;
        int before = groups.get(i).songs.size();
        groups.get(i).songs.removeIf(s -> keys.contains(s.key));
        return before - groups.get(i).songs.size();
    }

    /** Moves the song at {@code from} to position {@code to} inside the group. False when either position is out of range. */
    public static boolean move(List<Group> groups, String name, int from, int to) {
        int i = indexOf(groups, name);
        if (i < 0) return false;
        List<Song> songs = groups.get(i).songs;
        if (from < 0 || to < 0 || from >= songs.size() || to >= songs.size()) return false;
        Song s = songs.remove(from);
        songs.add(to, s);
        return true;
    }

    /** The group's songs in order (empty when there is no such group). */
    public static List<Song> songs(List<Group> groups, String name) {
        int i = indexOf(groups, name);
        return i < 0 ? new ArrayList<>() : groups.get(i).songs();
    }

    private static boolean hasKey(Group g, String key) {
        for (Song s : g.songs) {
            if (s.key.equals(key)) return true;
        }
        return false;
    }

    /**
     * The phone's song for a stored song: the same URI first; otherwise the one song with the same title and
     * artist (a rescan can change the URI). Null when the song is gone or the match is not unique.
     */
    public static MusicTrack relink(Song s, List<MusicTrack> library) {
        if (s == null || library == null) return null;
        for (MusicTrack t : library) {
            if (t.key().equals(s.key)) return t;
        }
        String title = PlaylistNames.compact(s.title);
        if (title.isEmpty() || title.equals("unknownsong")) return null;
        String artist = PlaylistNames.compact(s.artist);
        MusicTrack hit = null;
        int hits = 0;
        for (MusicTrack t : library) {
            if (PlaylistNames.compact(t.title).equals(title) && PlaylistNames.compact(t.artist).equals(artist)) {
                hit = t;
                hits++;
            }
        }
        return hits == 1 ? hit : null;
    }

    /** The group's songs that are still on the phone, in order, without the same song twice. */
    public static List<MusicTrack> playable(List<Group> groups, String name, List<MusicTrack> library) {
        List<MusicTrack> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Song s : songs(groups, name)) {
            MusicTrack t = relink(s, library);
            if (t != null && seen.add(t.key())) out.add(t);
        }
        return out;
    }
}
