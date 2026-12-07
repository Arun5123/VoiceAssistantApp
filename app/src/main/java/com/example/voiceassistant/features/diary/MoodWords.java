package com.example.voiceassistant.features.diary;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * A small on-phone mood reader for diary entries in English, Tamil and Tanglish: a mood score from
 * 1 (very low) to 5 (very good), and the topics the day was about (work, family, health...).
 * "not good", "நல்லா இல்லை" and "nalla illa" count as unhappy; "not bad" as happy.
 */
final class MoodWords {
    private MoodWords() {}

    private static Set<String> set(String words) {
        return new HashSet<>(Arrays.asList(words.split(" ")));
    }

    private static final Set<String> GOOD = set("good great happy fun enjoyed enjoy enjoying nice wonderful awesome productive "
            + "relaxed relaxing excited proud amazing fantastic peaceful glad lovely celebrated won success successful achieved "
            + "finished completed laughed smile smiled blessed grateful thankful calm better best fine super brilliant joy "
            + "delighted satisfied refreshed rested cheerful "
            // Tanglish
            + "santhosham sandhosham jolly jollya semma nalla nallaa nalladhu arumai magizhchi nimmathi");
    private static final Set<String> LOW = set("bad sad tired stressed stressful stress angry upset sick terrible awful worried "
            + "anxious lonely boring bored exhausted headache fever fight argued lost failed missed difficult hard tough crying "
            + "cried frustrated annoyed disappointed pain hurt tense tension hectic irritated miserable depressed horrible "
            + "worst rough scared afraid unwell drained overwhelmed "
            // Tanglish
            + "kashtam kastam kovam mokka bore sogam mosam kavalai valikkudhu");
    /** Tamil words carry suffixes ("சந்தோஷமாக", "கஷ்டமாக"), so these match as word starts. */
    private static final String[] TAMIL_GOOD = {"மகிழ்ச்சி", "சந்தோஷ", "சந்தோச", "நல்ல", "அருமை", "சூப்பர்", "நன்றாக", "நன்று",
            "ஜாலி", "இனிமை", "இனிய", "பெருமை", "நிம்மதி", "வெற்றி", "சிறப்பு", "சிரித்", "ஆனந்த"};
    private static final String[] TAMIL_LOW = {"சோகம", "சோகமா", "சோர்வ", "கஷ்ட", "கடினம", "கோபம", "கோபமா", "கவலை", "டென்ஷன்",
            "அழுத்த", "வலி", "காய்ச்சல", "தலைவலி", "பயம", "பயமா", "எரிச்சல", "வருத்த", "மோசம", "மோசமா", "அலுப்ப", "தனிமை",
            "பிரச்சனை", "பிரச்சினை", "சண்டை", "தோல்வி", "அழுத", "களைப்ப", "போர்"};
    private static final Set<String> NEGATE_BEFORE = set("not wasn't didn't isn't never no don't hardly weren't");
    private static final Set<String> NEGATE_AFTER = set("illa illai illae இல்லை இல்ல இல்லே");

    /** Topic, its English and Tamil names, then the words that mean it (Tamil ones match as word starts). */
    private static final String[][] TOPICS = {
            {"work", "work", "வேலை", "work office meeting meetings boss manager client clients deadline project job colleague "
                    + "colleagues presentation review vela velai office-la வேலை ஆபீஸ் அலுவலக மீட்டிங் மேனேஜர்"},
            {"family", "family", "குடும்பம்", "family amma appa mom dad mother father wife husband son daughter kids children "
                    + "parents brother sister paati thatha அம்மா அப்பா குடும்ப மனைவி கணவர் குழந்தை பிள்ளை மகன் மகள் அண்ணா அக்கா தம்பி தங்கை"},
            {"health", "your health", "உடல்நலம்", "sick fever headache doctor hospital pain cold cough gym workout exercise walk "
                    + "medicine காய்ச்சல் தலைவலி டாக்டர் மருத்துவ உடம்பு மருந்து"},
            {"friends", "friends", "நண்பர்கள்", "friend friends nanban nanbargal party நண்பர் நண்பன் தோழி நண்பர்கள்"},
            {"money", "money", "பணம்", "money salary bill bills payment loan emi rent expenses panam பணம் சம்பள கடன்"},
            {"travel", "travel", "பயணம்", "traffic travel trip drive driving flight train bus journey commute பயண டிராஃபிக்"},
            {"sleep", "sleep", "தூக்கம்", "sleep slept insomnia nap thookam தூக்க தூங்க"},
            {"studies", "studies", "படிப்பு", "exam exams study studies class school college homework படிப்பு தேர்வு பரீட்சை"},
    };

    /** 1..5: 3 is an ordinary day. */
    static int score(String text) {
        int raw = raw(text);
        if (raw >= 3) return 5;
        if (raw >= 1) return 4;
        if (raw == 0) return 3;
        if (raw >= -2) return 2;
        return 1;
    }

    static Diary.Mood mood(int score) {
        return score >= 4 ? Diary.Mood.GOOD : score <= 2 ? Diary.Mood.LOW : Diary.Mood.OKAY;
    }

    private static int raw(String text) {
        String[] words = words(text);
        int score = 0;
        for (int i = 0; i < words.length; i++) {
            int s = polarity(words[i]);
            if (s == 0) continue;
            boolean negated = (i > 0 && NEGATE_BEFORE.contains(words[i - 1]))
                    || (i > 1 && NEGATE_BEFORE.contains(words[i - 2]) && isIntensifier(words[i - 1]))
                    || (i + 1 < words.length && NEGATE_AFTER.contains(words[i + 1]));
            score += negated ? -s : s;
        }
        return score;
    }

    private static boolean isIntensifier(String w) {
        return w.equals("very") || w.equals("so") || w.equals("that") || w.equals("too") || w.equals("really");
    }

    /** +1 happy, -1 unhappy, 0 neither. */
    static int polarity(String w) {
        if (GOOD.contains(w)) return 1;
        if (LOW.contains(w)) return -1;
        if (w.isEmpty() || w.charAt(0) < '஀' || w.charAt(0) > '௿') return 0;
        for (String s : TAMIL_LOW) if (w.startsWith(s)) return -1;
        for (String s : TAMIL_GOOD) if (w.startsWith(s)) return 1;
        return 0;
    }

    /** The first unhappy word of the entry ("stressed", "tired"), or null. */
    static String firstLowWord(String text) {
        for (String w : words(text)) if (polarity(w) < 0) return w;
        return null;
    }

    /** Topic ids ("work", "family") in the order they come up. */
    static List<String> topics(String text) {
        Set<String> out = new LinkedHashSet<>();
        String[] words = words(text);
        for (String w : words) {
            for (String[] t : TOPICS) {
                for (String k : t[3].split(" ")) {
                    boolean tamil = k.charAt(0) >= '஀' && k.charAt(0) <= '௿';
                    if (tamil ? w.startsWith(k) : w.equals(k) || w.equals(k + "s")) {
                        out.add(t[0]);
                        break;
                    }
                }
            }
        }
        return new ArrayList<>(out);
    }

    /** "work" -> "work" / "வேலை"; unknown ids as they are. */
    static String topicName(String id, boolean tamil) {
        for (String[] t : TOPICS) if (t[0].equals(id)) return tamil ? t[2] : t[1];
        return id;
    }

    private static String[] words(String text) {
        if (text == null) return new String[0];
        return text.toLowerCase(Locale.ROOT).replace('’', '\'').split("[^\\p{L}\\p{M}'\\-]+");
    }
}
