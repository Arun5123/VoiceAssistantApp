package com.example.voiceassistant.features.music;

import java.util.ArrayList;
import java.util.List;

/** Matching spoken names against the phone's songs. Pure Java. */
final class MusicMatch {
    private MusicMatch() {}

    /** Shortest phrase that may match a title only partly ("ring" alone is too vague). */
    private static final int MIN_LOOSE_LENGTH = 5;

    static String norm(String s) {
        return MusicMoods.norm(s);
    }

    static List<MusicTrack> titleExact(List<MusicTrack> lib, String q) {
        List<MusicTrack> out = new ArrayList<>();
        for (MusicTrack t : lib) {
            if (t != null && t.isSong() && norm(t.title).equals(q)) out.add(t);
        }
        return out;
    }

    /** The words appear in the title as a phrase. Needs two words or a longer phrase. */
    static List<MusicTrack> titleContains(List<MusicTrack> lib, String q) {
        List<MusicTrack> out = new ArrayList<>();
        boolean enough = q.contains(" ") || q.length() >= MIN_LOOSE_LENGTH;
        if (!enough) return out;
        String needle = " " + q + " ";
        for (MusicTrack t : lib) {
            if (t != null && t.isSong() && (" " + norm(t.title) + " ").contains(needle)) out.add(t);
        }
        return out;
    }

    /** The words are the artist's name, or part of it as whole words ("anirudh" in "Anirudh Ravichander"). */
    static List<MusicTrack> byArtist(List<MusicTrack> lib, String q) {
        List<MusicTrack> out = new ArrayList<>();
        if (q.length() < 3) return out;
        String needle = " " + q + " ";
        for (MusicTrack t : lib) {
            if (t != null && t.isSong() && (" " + norm(t.artist) + " ").contains(needle)) out.add(t);
        }
        return out;
    }
}
