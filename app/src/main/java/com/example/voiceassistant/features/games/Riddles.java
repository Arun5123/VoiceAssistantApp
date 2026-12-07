package com.example.voiceassistant.features.games;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Classic riddles that work in both languages (no English puns), with the answers we accept. */
public final class Riddles {
    private Riddles() {}

    public static final class Riddle {
        public final String questionEn, answerEn, questionTa, answerTa;
        /** Accepted English words (the reply is translated to English) and Tamil stems (from the original). */
        final String[] acceptEn, acceptTa;

        Riddle(String questionEn, String answerEn, String[] acceptEn, String questionTa, String answerTa, String[] acceptTa) {
            this.questionEn = questionEn;
            this.answerEn = answerEn;
            this.acceptEn = acceptEn;
            this.questionTa = questionTa;
            this.answerTa = answerTa;
            this.acceptTa = acceptTa;
        }

        public String question(boolean tamil) {
            return tamil ? questionTa : questionEn;
        }

        public String answer(boolean tamil) {
            return tamil ? answerTa : answerEn;
        }

        /** Whether the guess names the answer. */
        public boolean isCorrect(String reply, String original) {
            String r = reply == null ? "" : reply.toLowerCase(Locale.ROOT);
            for (String a : acceptEn) {
                if (Pattern.compile("\\b" + Pattern.quote(a) + "\\b").matcher(r).find()) return true;
            }
            String o = original == null ? "" : original;
            for (String a : acceptTa) if (o.contains(a) || r.contains(a)) return true;
            return false;
        }
    }

    private static Riddle r(String qEn, String aEn, String acceptEn, String qTa, String aTa, String acceptTa) {
        return new Riddle(qEn, aEn, acceptEn.split("\\|"), qTa, aTa, acceptTa.split("\\|"));
    }

    public static final List<Riddle> ALL = Collections.unmodifiableList(Arrays.asList(
            r("The more you take, the more you leave behind. What am I?", "Footsteps.",
                    "footstep|footsteps|steps|step|footprints|footprint",
                    "எவ்வளவு அதிகமாக எடுத்து வைக்கிறீர்களோ, அவ்வளவு அதிகமாக பின்னால் விட்டுச் செல்வீர்கள். நான் யார்?",
                    "காலடிகள்.", "காலடி|அடிகள்|அடிச்சுவடு|கால் தடம்|காலடித்"),
            r("What has to be broken before you can use it?", "An egg.", "egg|eggs",
                    "பயன்படுத்தும் முன் உடைக்க வேண்டிய பொருள் எது?", "முட்டை.", "முட்டை"),
            r("What goes up but never comes down?", "Your age.", "age|my age|your age",
                    "ஏறிக்கொண்டே இருக்கும், ஆனால் ஒருபோதும் இறங்காது. அது என்ன?", "வயது.", "வயது"),
            r("I am tall when I am young and short when I am old. What am I?", "A candle.", "candle|candles",
                    "இளமையில் உயரமாக இருப்பேன், முதுமையில் குட்டையாகி விடுவேன். நான் யார்?", "மெழுகுவர்த்தி.", "மெழுகு"),
            r("What gets wetter the more it dries?", "A towel.", "towel|towels",
                    "மற்றவற்றைத் துடைக்கத் துடைக்க, தானே ஈரமாகும் பொருள் எது?", "துண்டு.", "துண்டு|டவல்"),
            r("What has a neck but no head?", "A bottle.", "bottle|bottles",
                    "கழுத்து உண்டு, ஆனால் தலை இல்லை. அது என்ன?", "பாட்டில்.", "பாட்டில்|புட்டி|குப்பி"),
            r("What has many teeth but cannot bite?", "A comb.", "comb|combs",
                    "நிறைய பற்கள் உண்டு, ஆனால் கடிக்கத் தெரியாது. அது என்ன?", "சீப்பு.", "சீப்பு"),
            r("What can you catch but never throw?", "A cold.", "cold|a cold|flu",
                    "பிடிக்கலாம், ஆனால் தூக்கி எறிய முடியாது. அது என்ன?", "சளி.", "சளி|ஜலதோஷம்|காய்ச்சல்"),
            r("What has an eye but cannot see?", "A needle.", "needle|needles",
                    "கண் உண்டு, ஆனால் பார்க்க முடியாது. அது என்ன?", "ஊசி.", "ஊசி"),
            r("What belongs to you, but other people use it more than you do?", "Your name.", "name|my name|your name",
                    "உங்களுக்குச் சொந்தமானது, ஆனால் உங்களைவிட மற்றவர்கள்தான் அதிகம் பயன்படுத்துவார்கள். அது என்ன?",
                    "உங்கள் பெயர்.", "பெயர்|பேர்"),
            r("The more of it there is, the less you see. What is it?", "Darkness.", "darkness|dark|night",
                    "அது எவ்வளவு அதிகமாக இருக்கிறதோ, அவ்வளவு குறைவாகத்தான் பார்க்க முடியும். அது என்ன?",
                    "இருட்டு.", "இருட்டு|இருள்|இரவு"),
            r("What runs all day but never walks, and has a bed but never sleeps?", "A river.", "river|rivers|stream",
                    "ஓடிக்கொண்டே இருக்கும், ஆனால் நடக்காது; படுகை உண்டு, ஆனால் தூங்காது. அது என்ன?",
                    "ஆறு.", "ஆறு|நதி|ஆற்று"),
            r("What is full of holes but still holds water?", "A sponge.", "sponge|sponges",
                    "உடல் முழுக்க ஓட்டைகள், இருந்தாலும் தண்ணீரைப் பிடித்து வைக்கும். அது என்ன?", "கடற்பஞ்சு, அதாவது ஸ்பான்ஜ்.",
                    "பஞ்சு|ஸ்பான்ஜ்"),
            r("Which month has twenty eight days?", "All of them! Every month has at least twenty eight days.",
                    "all|every month|all months|all of them|all the months|every",
                    "எந்த மாதத்தில் இருபத்தெட்டு நாட்கள் உள்ளன?", "எல்லா மாதங்களிலும்! ஒவ்வொரு மாதத்திலும் குறைந்தது இருபத்தெட்டு நாட்கள் உண்டு.",
                    "எல்லா|அனைத்து|ஒவ்வொரு"),
            r("If you have me, you want to share me. If you share me, you don't have me anymore. What am I?", "A secret.",
                    "secret|secrets",
                    "என்னை வைத்திருந்தால் யாரிடமாவது சொல்லத் தோன்றும்; சொல்லிவிட்டால் நான் உங்களிடம் இருக்க மாட்டேன். நான் யார்?",
                    "ரகசியம்.", "ரகசிய|இரகசிய"),
            r("What can travel around the world while staying in a corner?", "A stamp.", "stamp|stamps|postage stamp",
                    "ஒரு மூலையிலேயே இருந்துகொண்டு உலகம் முழுவதும் பயணம் செய்யும். அது என்ன?", "தபால் தலை, அதாவது ஸ்டாம்ப்.",
                    "தபால் தலை|அஞ்சல் தலை|ஸ்டாம்ப்"),
            r("What has a thumb and four fingers but is not alive?", "A glove.", "glove|gloves",
                    "கட்டை விரலும் நான்கு விரல்களும் உண்டு, ஆனால் உயிர் இல்லை. அது என்ன?", "கையுறை.", "கையுறை|க்ளவுஸ்"),
            r("I have cities but no houses, forests but no trees, and water but no fish. What am I?", "A map.", "map|maps",
                    "நகரங்கள் உண்டு, வீடுகள் இல்லை; காடுகள் உண்டு, மரங்கள் இல்லை; கடல் உண்டு, மீன்கள் இல்லை. நான் யார்?",
                    "வரைபடம்.", "வரைபட|மேப்"),
            r("What can fill a room but takes up no space?", "Light.", "light|sunlight|brightness",
                    "ஒரு அறை முழுவதையும் நிரப்பும், ஆனால் கொஞ்சம் கூட இடம் எடுக்காது. அது என்ன?", "வெளிச்சம்.",
                    "வெளிச்சம்|ஒளி"),
            r("What goes through towns and fields but never moves?", "A road.", "road|roads|street|highway|path",
                    "ஊர்களையும் வயல்களையும் கடந்து செல்லும், ஆனால் ஒரு அடி கூட நகராது. அது என்ன?", "சாலை.",
                    "சாலை|ரோடு|பாதை|தெரு"),
            r("What has four legs but cannot walk?", "A table. A chair works too!", "table|tables|chair|chairs|cot|bed",
                    "நான்கு கால்கள் உண்டு, ஆனால் நடக்கத் தெரியாது. அது என்ன?", "மேசை, அல்லது நாற்காலி!",
                    "மேசை|மேஜை|நாற்காலி|கட்டில்|டேபிள்|சேர்"),
            r("What walks on four legs in the morning, two legs at noon, and three legs in the evening?",
                    "A human being: a baby crawls, an adult walks, and in old age we use a walking stick.",
                    "human|man|person|people|humans|human being|mankind",
                    "காலையில் நான்கு கால், மதியம் இரண்டு கால், மாலையில் மூன்று கால். அது என்ன?",
                    "மனிதன்: குழந்தையாகத் தவழ்கிறோம், பெரியவராக நடக்கிறோம், முதுமையில் கைத்தடியுடன் நடக்கிறோம்.",
                    "மனிதன்|மனிதர்|மனுஷன்|ஆள்"),
            r("What is always in front of you but can never be seen?", "The future.", "future|tomorrow",
                    "எப்போதும் உங்கள் முன்னால் இருக்கும், ஆனால் கண்ணுக்குத் தெரியாது. அது என்ன?", "எதிர்காலம்.",
                    "எதிர்காலம்|நாளை"),
            r("What breaks as soon as you say its name?", "Silence.", "silence|quiet|quietness",
                    "அதன் பெயரைச் சொன்னவுடனே அது உடைந்துவிடும். அது என்ன?", "மௌனம், அதாவது அமைதி.",
                    "மௌனம்|அமைதி|நிசப்தம்"),
            r("What has hands and a face but cannot smile?", "A clock.", "clock|clocks|watch|wall clock",
                    "முகம் உண்டு, முட்கள் உண்டு, ஆனால் சிரிக்கத் தெரியாது. அது என்ன?", "கடிகாரம்.",
                    "கடிகார|கடியாரம்|வாட்ச்|கிளாக்")
    ));

    /** "It starts with C." from the answer, for a hint. */
    public static String firstLetter(String answer, boolean tamil) {
        String a = answer.replaceAll("^(?:A|An|The|Your)\\s+", "").trim();
        if (a.isEmpty()) return "";
        if (!tamil) return a.substring(0, 1).toUpperCase(Locale.ROOT);
        // A Tamil letter is a consonant plus its vowel sign(s).
        int end = 1;
        while (end < a.length() && isTamilSign(a.charAt(end))) end++;
        return a.substring(0, end);
    }

    private static boolean isTamilSign(char c) {
        return (c >= '\u0BBE' && c <= '\u0BCD') || c == '\u0BD7';
    }

    /** Words that mean "I give up" or "tell me the answer". */
    public static boolean isGiveUp(String reply) {
        String s = reply == null ? "" : reply.toLowerCase(Locale.ROOT).trim();
        return s.matches(".*\\b(?:give up|gave up|tell me the answer|what's the answer|whats the answer|what is the answer|"
                + "reveal|i don't know|i dont know|no idea|show the answer|say the answer|just tell me|tell me it|surrender)\\b.*")
                || s.matches(".*(?:தெரியல|தெரியாது|விடை சொல்|பதில் சொல்|சொல்லுங்க).*");
    }

    /** "hint", "give me a clue". */
    public static boolean isHint(String reply) {
        String s = reply == null ? "" : reply.toLowerCase(Locale.ROOT);
        return s.matches(".*\\b(?:hint|clue|help me)\\b.*") || s.contains("குறிப்பு");
    }
}
