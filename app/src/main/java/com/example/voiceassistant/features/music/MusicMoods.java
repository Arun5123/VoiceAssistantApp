package com.example.voiceassistant.features.music;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Moods for local songs. Three jobs, all pure Java:
 * <ul>
 *   <li>{@link #spokenMood}: which mood a spoken phrase asks for ("happy", "some sad songs", "kuthu");</li>
 *   <li>{@link #classify}: which mood a song has: the user's tag first, then genre/folder/title/album keywords;</li>
 *   <li>{@link #label}: the word said back to the user, in English or Tamil.</li>
 * </ul>
 * Tamil words are listed in their English spelling because speech arrives translated and transliterated.
 */
public final class MusicMoods {
    private MusicMoods() {}

    public static final String HAPPY = "happy";
    public static final String SAD = "sad";
    public static final String CALM = "calm";
    public static final String ENERGETIC = "energetic";
    public static final String ROMANTIC = "romantic";
    public static final String DEVOTIONAL = "devotional";
    public static final String FOCUS = "focus";
    public static final String PARTY = "party";

    /** Mood keys in tie-break order (a song matching two moods equally gets the earlier one). */
    public static final List<String> ALL = Collections.unmodifiableList(Arrays.asList(
            HAPPY, SAD, CALM, ENERGETIC, ROMANTIC, DEVOTIONAL, FOCUS, PARTY));

    /** Words a person says to ask for a mood. Bigrams ("feel good") are looked up before single words. */
    private static final Map<String, String> SPOKEN = new LinkedHashMap<>();
    /** Words that show up in a song's genre, folder, title or album. Multi-word entries match as phrases. */
    private static final Map<String, List<String>> KEYWORDS = new LinkedHashMap<>();
    /** Words that may sit around a mood word without changing it ("some sad songs"). */
    private static final Set<String> FILLER = new HashSet<>(Arrays.asList(
            "a", "an", "the", "some", "my", "your", "this", "that", "is", "me", "any", "good", "nice", "tamil",
            "old", "new", "best", "favourite", "favorite", "ones", "one", "all", "few", "more", "of", "for", "to",
            "and", "with", "please", "songs", "song", "music", "tracks", "track", "playlist", "hits", "bgm"));

    static {
        spoken(HAPPY, "happy", "happier", "joy", "joyful", "cheerful", "fun", "feel good", "feelgood",
                "santhosham", "sandhosham", "kondattam");
        spoken(SAD, "sad", "sadness", "sorrow", "sorrowful", "melancholy", "heartbroken", "heartbreak",
                "depressing", "depressed", "sogam", "sogamana", "sokam", "lonely");
        spoken(CALM, "calm", "relax", "relaxing", "relaxed", "chill", "chilled", "soothing", "peaceful", "peace",
                "mellow", "soft", "sleep", "sleepy", "amaidhi", "amaithi", "slow");
        spoken(ENERGETIC, "energetic", "energy", "workout", "gym", "running", "jogging", "pump", "pumped",
                "upbeat", "fast", "motivational", "motivating", "cardio", "hype");
        spoken(ROMANTIC, "romantic", "romance", "love", "lovely", "kadhal", "kaadhal", "kathal", "melody", "melodies",
                "ishq", "pyar", "mohabbat");
        spoken(DEVOTIONAL, "devotional", "devotion", "devotee", "bhakti", "bakthi", "bhakthi", "bhajan", "bhajans",
                "prayer", "prayers", "god", "gods", "spiritual", "worship", "hymn", "hymns", "mantra", "mantras");
        spoken(FOCUS, "focus", "study", "studying", "concentrate", "concentration", "concentrating", "instrumental",
                "reading", "productive", "productivity");
        spoken(PARTY, "party", "dance", "dancing", "kuthu", "dj", "club", "celebrate", "celebration", "beat", "beats",
                "remix", "dappankuthu");

        keys(HAPPY, "happy", "joy", "joyful", "fun", "cheerful", "smile", "smiling", "birthday", "santhosham",
                "sandhosham", "kondattam", "feel good", "good vibes", "sunshine");
        keys(SAD, "sad", "sorrow", "sorrowful", "pain", "heartbreak", "heartbroken", "broken", "dard", "sogam",
                "sogamana", "sokam", "cry", "crying", "tears", "kanneer", "lonely", "alone", "pathos", "melancholy", "miss you");
        keys(CALM, "calm", "relax", "relaxing", "lofi", "lo fi", "chill", "chillout", "ambient", "soothing", "peaceful",
                "meditation", "sleep", "mellow", "acoustic", "unplugged", "amaidhi", "amaithi", "nature");
        keys(ENERGETIC, "workout", "gym", "energetic", "energy", "pump", "rock", "metal", "rap", "hip hop", "hiphop",
                "edm", "running", "jogging", "motivation", "motivational", "power", "dubstep", "trap", "hype");
        keys(ROMANTIC, "romantic", "romance", "love", "kadhal", "kaadhal", "kathal", "ishq", "pyar", "mohabbat",
                "melody", "melodies", "lover", "lovers");
        keys(DEVOTIONAL, "devotional", "bhakti", "bakthi", "bhakthi", "bhajan", "bhajans", "devotion", "devotee",
                "prayer", "prayers", "god", "spiritual", "worship", "hymn", "hymns", "mantra", "murugan", "shiva", "shivan",
                "amman", "vishnu", "krishna", "ganesh", "ganesha", "ayyappan", "perumal", "temple", "kovil", "gospel", "church");
        keys(FOCUS, "focus", "study", "studying", "concentrate", "concentration", "instrumental", "classical", "reading",
                "productivity", "deep work");
        keys(PARTY, "party", "dance", "dancing", "kuthu", "dj", "club", "remix", "beat", "beats", "celebration",
                "celebrate", "dappankuthu", "dapankuthu", "item song");
    }

    private static void spoken(String mood, String... words) {
        for (String w : words) SPOKEN.put(norm(w), mood);
    }

    private static void keys(String mood, String... phrases) {
        List<String> l = new ArrayList<>();
        for (String p : phrases) l.add(norm(p));
        KEYWORDS.put(mood, l);
    }

    /**
     * The mood a phrase asks for, when the phrase is nothing but mood words (ignoring fillers such as
     * "some", "songs", "tamil"). "happy birthday" and "anirudh" give null.
     */
    public static String spokenMood(String phrase) {
        List<String> t = tokens(phrase);
        String found = null;
        int i = 0;
        while (i < t.size()) {
            String w = t.get(i);
            String mood = null;
            int used = 0;
            if (i + 1 < t.size()) {
                mood = SPOKEN.get(w + " " + t.get(i + 1));
                if (mood != null) used = 2;
            }
            if (mood == null) {
                mood = SPOKEN.get(w);
                if (mood != null) used = 1;
            }
            if (mood == null) {
                if (FILLER.contains(w)) {
                    i++;
                    continue;
                }
                return null;
            }
            if (found != null && !found.equals(mood)) return null;
            found = mood;
            i += used;
        }
        return found;
    }

    /**
     * The mood of a song: the user's tag when there is one, else the keyword that matches most
     * (ties go to the earlier mood in {@link #ALL}). Null when nothing says which mood it is.
     */
    public static String classify(MusicTrack track, Map<String, String> userTags) {
        if (track == null) return null;
        if (userTags != null) {
            String tagged = userTags.get(track.key());
            if (tagged != null && ALL.contains(tagged)) return tagged;
        }
        String text = " " + norm(track.genre + " " + track.folder + " " + track.title + " " + track.album) + " ";
        String best = null;
        int bestScore = 0;
        for (String mood : ALL) {
            int score = 0;
            for (String kw : KEYWORDS.get(mood)) {
                if (!kw.isEmpty() && text.contains(" " + kw + " ")) score++;
            }
            if (score > bestScore) {
                bestScore = score;
                best = mood;
            }
        }
        return best;
    }

    /** The songs in {@code library} that have {@code mood} (valid songs only, in library order). */
    public static List<MusicTrack> tracksFor(List<MusicTrack> library, Map<String, String> userTags, String mood) {
        List<MusicTrack> out = new ArrayList<>();
        if (library == null || mood == null) return out;
        for (MusicTrack t : library) {
            if (t != null && t.isSong() && mood.equals(classify(t, userTags))) out.add(t);
        }
        return out;
    }

    /** The word said back to the user: "happy" or the Tamil word. */
    public static String label(String mood, boolean tamil) {
        if (mood == null) return "";
        switch (mood) {
            case HAPPY: return tamil ? "மகிழ்ச்சியான" : "happy";
            case SAD: return tamil ? "சோகமான" : "sad";
            case CALM: return tamil ? "அமைதியான" : "calm";
            case ENERGETIC: return tamil ? "உற்சாகமான" : "energetic";
            case ROMANTIC: return tamil ? "காதல்" : "romantic";
            case DEVOTIONAL: return tamil ? "பக்தி" : "devotional";
            case FOCUS: return tamil ? "கவனம்" : "focus";
            case PARTY: return tamil ? "குத்து" : "party";
            default: return mood;
        }
    }

    /** Lower case, letters and digits only, single spaces. Keeps Tamil script letters. */
    static String norm(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{Nd}]+", " ").trim();
    }

    static List<String> tokens(String s) {
        List<String> out = new ArrayList<>();
        String n = norm(s);
        if (n.isEmpty()) return out;
        for (String w : n.split(" ")) {
            if (!w.isEmpty()) out.add(w);
        }
        return out;
    }
}
