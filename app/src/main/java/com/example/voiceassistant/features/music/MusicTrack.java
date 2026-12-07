package com.example.voiceassistant.features.music;

import java.util.Locale;
import java.util.regex.Pattern;

/** One song from the phone's MediaStore index. Plain value object, pure Java. */
public final class MusicTrack {
    public final long id;
    /** Content URI of the song, e.g. content://media/external/audio/media/42. */
    public final String uri;
    public final String title;
    public final String artist;
    public final String album;
    /** Genre from MediaStore, or "" when the phone has none. */
    public final String genre;
    /** Relative path or file path of the folder the song is in, or "". */
    public final String folder;
    public final long durationMs;

    public MusicTrack(long id, String uri, String title, String artist, String album, String genre, String folder, long durationMs) {
        this.id = id;
        this.uri = uri == null ? "" : uri;
        this.title = blankTo(stripSiteTags(title), "Unknown song");
        this.artist = blankTo(stripSiteTags(artist), "");
        this.album = blankTo(stripSiteTags(album), "");
        this.genre = blankTo(genre, "");
        this.folder = blankTo(folder, "");
        this.durationMs = durationMs;
    }

    /** Key for user tags. The content URI is stable across scans; no tabs or newlines in it. */
    public String key() {
        return uri.isEmpty() ? "id:" + id : uri;
    }

    /** Ringtones, alarms, notification sounds and clips under 30 seconds are not songs. */
    public boolean isSong() {
        if (durationMs > 0 && durationMs < 30_000) return false;
        String f = folder.toLowerCase(Locale.ROOT);
        return !(f.contains("ringtone") || f.contains("notification") || f.contains("alarm"));
    }

    /** A download-site name with its separator or brackets: " - MassTamilan.com", "[Starmusiq.cc]", "(www.isaimini.com)". */
    private static final Pattern SITE = Pattern.compile(
            "(?i)\\s*[-–—|:~_]*\\s*[\\[(]?\\s*(?:https?://)?(?:www\\.)?[a-z0-9][a-z0-9-]*(?:\\.[a-z0-9-]+)*"
            + "\\.(?:com|in|net|org|io|co|cc|me|info|biz|ws|fm|to|pw|site|online|xyz|club|live|mobi|tv|us|uk)\\b\\s*[\\])]?");
    /** Bit-rate and quality tags: "320kbps", "(128 Kbps)", "[HQ]". */
    private static final Pattern QUALITY = Pattern.compile(
            "(?i)\\s*[-–—|]*\\s*[\\[(]?\\s*\\b(?:\\d{2,3}\\s*kbps|hq|high quality)\\b\\s*[\\])]?");

    /** Removes download-site names and bit-rate tags from a title, artist or album, so Jarvis never reads them out. */
    static String stripSiteTags(String s) {
        if (s == null) return null;
        try {
            String out = SITE.matcher(s).replaceAll(" ");
            out = QUALITY.matcher(out).replaceAll(" ");
            out = out.replaceAll("\\s*[-–—|:,]+\\s*$", "").replaceAll("^\\s*[-–—|:,]+\\s*", "");
            out = out.replaceAll("\\(\\s*\\)|\\[\\s*\\]", " ").replaceAll("\\s+", " ").trim();
            return out;
        } catch (RuntimeException e) {
            return s;
        }
    }

    private static String blankTo(String s, String fallback) {
        return s == null || s.trim().isEmpty() ? fallback : s.trim();
    }
}
