package com.example.voiceassistant.features.tamil;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * The 1330 Thirukkural couplets from the bundled asset feature_tamil/thirukkural.tsv (Tamil text
 * plus a public-domain English prose meaning; see the NOTICE.txt beside it).
 */
public final class Kurals {
    public static final int COUNT = 1330;
    public static final String ASSET = "feature_tamil/thirukkural.tsv";

    public static final class Kural {
        public final int number;
        public final String line1;
        public final String line2;
        public final String meaning;

        Kural(int number, String line1, String line2, String meaning) {
            this.number = number;
            this.line1 = line1;
            this.line2 = line2;
            this.meaning = meaning;
        }
    }

    public static final class Chapter {
        public final int number;
        public final int first;
        public final int last;
        public final String tamil;
        public final String english;

        Chapter(int number, int first, int last, String tamil, String english) {
            this.number = number;
            this.first = first;
            this.last = last;
            this.tamil = tamil;
            this.english = english;
        }
    }

    private final Kural[] kurals = new Kural[COUNT + 1];
    private final List<Chapter> chapters = new ArrayList<>();

    private Kurals() {}

    public static Kurals parse(InputStream in) throws IOException {
        Kurals k = new Kurals();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] f = line.split("\t");
                if (f[0].equals("C") && f.length >= 6) {
                    k.chapters.add(new Chapter(Integer.parseInt(f[1]), Integer.parseInt(f[2]), Integer.parseInt(f[3]), f[4], f[5]));
                } else if (f.length >= 4) {
                    int n = Integer.parseInt(f[0]);
                    if (n >= 1 && n <= COUNT) k.kurals[n] = new Kural(n, f[1], f[2], f[3]);
                }
            }
        }
        for (int i = 1; i <= COUNT; i++) {
            if (k.kurals[i] == null) throw new IOException("Kural " + i + " missing");
        }
        return k;
    }

    public Kural get(int number) {
        return number >= 1 && number <= COUNT ? kurals[number] : null;
    }

    public Chapter chapterOf(int number) {
        for (Chapter c : chapters) if (number >= c.first && number <= c.last) return c;
        return null;
    }

    public Chapter chapter(int chapterNumber) {
        for (Chapter c : chapters) if (c.number == chapterNumber) return c;
        return null;
    }

    /** The same kural all day, walking through the book one a day. */
    public static int ofTheDay(LocalDate date) {
        return (int) Math.floorMod(date.toEpochDay(), (long) COUNT) + 1;
    }

    /**
     * Topic words (English, as commands arrive translated) to chapter numbers. Chapter names are
     * from the dataset's detail.json (e.g. 79 Friendship, 40 Learning, 16 Patience).
     */
    static final Map<String, int[]> TOPICS = new LinkedHashMap<>();

    static {
        topic(new int[]{79, 80, 81}, "friendship", "friends", "friend", "friendships");
        topic(new int[]{82, 83}, "bad friends", "false friends", "fake friends", "evil friendship");
        topic(new int[]{8, 113}, "love", "affection");
        topic(new int[]{40, 42}, "education", "learning", "study", "studies", "school", "students", "student", "reading");
        topic(new int[]{43}, "knowledge", "wisdom", "intelligence");
        topic(new int[]{41, 84, 85}, "ignorance", "foolishness", "fools", "folly", "stupidity");
        topic(new int[]{16}, "patience", "forbearance", "tolerance", "forgiveness", "forgiving");
        topic(new int[]{31}, "anger", "angry", "temper");
        topic(new int[]{11}, "gratitude", "thankfulness", "thanks", "being grateful", "grateful");
        topic(new int[]{30}, "truth", "honesty", "truthfulness", "lying", "lies");
        topic(new int[]{2}, "rain");
        topic(new int[]{1}, "god", "praise of god", "devotion");
        topic(new int[]{9}, "hospitality", "guests", "guest");
        topic(new int[]{5, 6}, "family", "marriage", "wife", "home life", "domestic life");
        topic(new int[]{7}, "children", "kids", "sons", "son", "daughter");
        topic(new int[]{10}, "kind words", "sweet words", "pleasant words", "speaking kindly");
        topic(new int[]{65}, "speech", "speaking", "public speaking", "eloquence");
        topic(new int[]{23}, "charity", "giving", "generosity", "donation", "helping others");
        topic(new int[]{25}, "kindness", "compassion", "mercy", "grace");
        topic(new int[]{62, 61}, "effort", "hard work", "perseverance", "laziness", "hardwork", "work hard");
        topic(new int[]{60}, "energy", "enthusiasm", "motivation", "determination");
        topic(new int[]{63}, "hope", "courage", "trouble", "difficulties", "hardship", "sorrow");
        topic(new int[]{49}, "time", "timing", "right time");
        topic(new int[]{50}, "place");
        topic(new int[]{47}, "planning", "decision", "decisions", "thinking before acting");
        topic(new int[]{67, 66}, "action", "work", "doing", "job");
        topic(new int[]{76}, "wealth", "money", "riches");
        topic(new int[]{105}, "poverty", "poor");
        topic(new int[]{104}, "farming", "agriculture", "farmers", "farmer");
        topic(new int[]{95}, "health", "medicine", "food", "eating", "diet");
        topic(new int[]{17}, "envy", "jealousy");
        topic(new int[]{18, 37}, "greed", "desire", "coveting");
        topic(new int[]{39, 55}, "leadership", "leader", "king", "government", "ruler", "justice");
        topic(new int[]{87, 86, 88}, "enemy", "enemies", "hatred", "hostility");
        topic(new int[]{13}, "self control", "self-control", "discipline", "restraint", "humility", "modesty");
        topic(new int[]{14}, "character", "conduct", "decorum", "good behaviour", "good behavior", "morals");
        topic(new int[]{4}, "virtue", "righteousness", "dharma");
        topic(new int[]{24}, "fame", "glory", "renown", "reputation");
        topic(new int[]{38}, "fate", "destiny", "luck");
        topic(new int[]{34}, "impermanence", "death", "life");
        topic(new int[]{97}, "honour", "honor", "dignity", "self respect", "self-respect");
        topic(new int[]{100}, "courtesy", "manners", "politeness");
        topic(new int[]{93}, "alcohol", "drinking", "liquor");
        topic(new int[]{94}, "gambling");
        topic(new int[]{32, 33}, "non violence", "nonviolence", "violence", "harming others", "killing");
        topic(new int[]{19, 20}, "gossip", "backbiting", "useless talk");
        topic(new int[]{22}, "duty", "society", "social service");
        topic(new int[]{12}, "fairness", "impartiality", "equality");
        topic(new int[]{53}, "relatives", "kinsmen", "relations");
        topic(new int[]{45}, "great men", "good company", "mentors", "elders");
        topic(new int[]{46}, "bad company", "mean people");
        topic(new int[]{54}, "forgetfulness", "carelessness");
        topic(new int[]{116, 117, 121}, "separation", "missing someone", "longing");
    }

    private static void topic(int[] chapters, String... words) {
        for (String w : words) TOPICS.put(w, chapters);
    }

    /** The chapters for the topic named in the text (longest topic phrase wins), or null. */
    public static int[] topicChapters(String topicText) {
        String t = " " + topicText.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim() + " ";
        String best = null;
        for (String w : TOPICS.keySet()) {
            if (t.contains(" " + w + " ") && (best == null || w.length() > best.length())) best = w;
        }
        return best == null ? null : TOPICS.get(best);
    }

    /** A kural on the topic: a random couplet from the matching chapters, or -1 when unknown. */
    public int forTopic(String topicText, Random random) {
        int[] chs = topicChapters(topicText);
        if (chs == null) {
            // Fall back to chapter names ("kural about the land" -> chapter 74 "The Land").
            String t = topicText.toLowerCase(Locale.ROOT).trim();
            if (t.length() < 3) return -1;
            for (Chapter c : chapters) {
                String name = " " + c.english.toLowerCase(Locale.ROOT) + " ";
                if (name.contains(" " + t + " ")) {
                    chs = new int[]{c.number};
                    break;
                }
            }
            if (chs == null) return -1;
        }
        Chapter c = chapter(chs[random.nextInt(chs.length)]);
        if (c == null) return -1;
        return c.first + random.nextInt(c.last - c.first + 1);
    }
}
