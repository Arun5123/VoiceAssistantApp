package com.example.voiceassistant.features.games;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Works out which game or pastime an English command asks for. Pure Java so the phrasing rules
 * are unit-tested: every pattern is narrow on purpose so general questions ("what is a quiz",
 * "open the quiz app", "stock quote") still reach the web answers and the app launcher.
 */
public final class GameIntent {

    public enum Kind {
        QUIZ, RIDDLE, GUESS, COIN, DICE, RANDOM, PICK, RPS, MENU, STORY, FACT, QUOTE, MOTIVATE, MOOD, GIVE_UP
    }

    public final Kind kind;
    /** Quiz topic id (science, india, tamilnadu, world, general), "" for any, or the unknown topic as said. */
    public String topic = "";
    /** True when the topic isn't in the bank ("quiz me on cricket"). */
    public boolean unknownTopic;
    /** Content in Tamil regardless of the reply language ("Tamil quiz", "tell me a Tamil story"). */
    public boolean tamilContent;
    /** Bedtime story / quote of the day. */
    public boolean bedtime, daily;
    public int count = 1, sides = 6;
    public long lo = 1, hi = 100;
    public List<String> choices = new ArrayList<>();
    public int move = -1;
    /** Mood id: sad, bored, tired, stressed, lonely, angry, happy. */
    public String mood = "";

    private GameIntent(Kind kind) {
        this.kind = kind;
    }

    // ------------------------------------------------------------------ patterns

    private static final Pattern FILLER = Pattern.compile(
            "^(?:(?:hey|hi|ok|okay|jarvis|please|so|now|can you|could you|will you|would you|can we|shall we|"
                    + "i want to|i want|i'd like to|i would like to|let us|let's|lets|wanna|do you want to|just)\\s+)+");
    private static final Pattern TRAILING = Pattern.compile("(?:\\s+(?:please|jarvis|sir|now|for me))+$");

    /** Commands for other parts of the app ("open the quiz app", "search riddles on google"). */
    private static final Pattern OTHER_ACTION = Pattern.compile(
            "^(?:open|launch|install|download|search|google|find|look up|send|call|message|whatsapp|text|"
                    + "post|upload|watch|stop|end|quit|cancel|exit|close|no more|delete|remove)\\b|\\b(?:youtube|app|website|on google|news|whatsapp|instagram|facebook)\\b");
    /** A question about the word rather than a request to play. */
    private static final Pattern QUESTION = Pattern.compile(
            "^(?:what is|what's|whats|what are|who|whom|whose|when|where|why|which|define|meaning|explain|history|how does|how do)\\b");
    private static final Pattern SELF_HARM = Pattern.compile(
            "\\b(?:die|dying|suicide|suicidal|kill myself|killing myself|hurt myself|end my life|end it all|self harm)\\b");

    private static final Pattern QUIZ = Pattern.compile(
            "\\b(?:quiz|quizzes|trivia|quiz me|test my knowledge|test me|gk questions|general knowledge questions)\\b");
    private static final Pattern RIDDLE = Pattern.compile(
            "\\b(?:riddle|riddles|brain teaser|brain teasers|brainteaser|vidukathai|vidukadhai|vidukadai|puzzle|puzzles)\\b");
    private static final Pattern NOT_RIDDLE = Pattern.compile("\\b(?:jigsaw|crossword|sudoku|rubik|rubik's)\\b");
    private static final Pattern GUESS = Pattern.compile(
            "\\b(?:guess the number|guessing game|number guessing|guess a number|guess my number|number game|"
                    + "guess the number game|play guess)\\b");
    private static final Pattern COIN = Pattern.compile(
            "\\b(?:flip|toss|throw)(?: up)? (?:a |the |one |me a )?coins?\\b|\\bcoin (?:flip|toss)\\b|\\bheads or tails\\b");
    private static final Pattern DICE = Pattern.compile(
            "\\b(?:roll|throw|toss|cast)(?: me)? (?:a |the |one |an? |some |(\\w+) )?(?:dice|die|dices)\\b|\\bdice roll\\b"
                    + "|^(?:a )?dice$|\\broll (?:a |the )?d(\\d{1,3})\\b");
    private static final Pattern RANDOM = Pattern.compile(
            "\\brandom number\\b|\\b(?:pick|choose|think of|give me|generate|say) (?:me )?a number\\b"
                    + "|\\b(?:pick|choose|generate) (?:a )?number (?:between|from)\\b");
    private static final Pattern PICK = Pattern.compile(
            "^(?:pick|choose|select|decide)(?: one| for me| between| from| among)*:?\\s+(.+)$"
                    + "|^(?:help me |you )?(?:choose|pick|decide)(?: for me)? between\\s+(.+)$"
                    + "|^which (?:one )?should i (?:choose|pick|take|go with|have)[:,]?\\s+(.+)$"
                    + "|^(?:toss up|tossup) between\\s+(.+)$");
    private static final Pattern RPS = Pattern.compile(
            "\\b(?:rock|stone),? paper,? (?:and |or )?(?:scissors|scissor)\\b|\\bkal kagitham\\b");
    private static final Pattern MENU = Pattern.compile(
            "^(?:play )?(?:a |some |any |another )?(?:game|games)(?: with me)?$"
                    + "|^play (?:a |some |any |another |one )?(?:fun |small |word |little )?(?:game|games)(?: with me)?$"
                    + "|^(?:what|which) (?:games|game) (?:can|do) (?:you|we) (?:play|have|know)$"
                    + "|^play with me$|^i'm bored let's play a game$|^entertain me$");
    private static final Pattern STORY = Pattern.compile("\\b(?:story|stories|kathai|kadhai|kadai|tale|fable|fables)\\b");
    private static final Pattern STORY_VERB = Pattern.compile(
            "\\b(?:tell|narrate|say|read|share|another|a|one|bedtime|moral|short|kids|children|tamil|some|me|good|nice|"
                    + "new|small|little|english)\\b");
    private static final Pattern NOT_STORY = Pattern.compile(
            "\\b(?:news|status|instagram|facebook|whatsapp|story of my life|true story|real story|success story|"
                    + "love story|horror|ghost|movie|film|stock|stories app|toy story)\\b");
    private static final Pattern STORY_ABOUT = Pattern.compile("\\b(?:about|of|on) (?:a |an |the )?(.+)$");
    private static final Pattern FACT = Pattern.compile(
            "\\b(?:fun|random|interesting|amazing|cool|surprising|weird|strange|science|crazy|trivia)\\s+facts?\\b"
                    + "|^(?:tell|give|share|say|teach)(?: me| us)?(?: an?| another| some| one)? facts?$"
                    + "|^(?:another|one more) facts?$|^(?:tell me )?(?:a )?did you know(?: facts?)?$|^tell me something (?:interesting|new|amazing|cool)$"
                    + "|^teach me something new$");
    private static final Pattern QUOTE_DAILY = Pattern.compile(
            "\\b(?:quote of the day|quotes of the day|thought for the day|thought of the day|today's quote|todays quote|"
                    + "daily quote|quote for today|today's thought)\\b");
    private static final Pattern QUOTE = Pattern.compile(
            "\\b(?:a|an|another|some|one|famous|inspirational|inspiring|motivational|good|nice|random|wise|positive|"
                    + "life|success)\\s+quotes?\\b|^quotes?$|^(?:tell|give|say|read)(?: me)? (?:a |some )?quotes?\\b");
    private static final Pattern NOT_QUOTE = Pattern.compile(
            "\\b(?:stock|share price|price|insurance|quotation|invoice|estimate|loan)\\b");
    private static final Pattern MOTIVATE = Pattern.compile(
            "\\b(?:motivate me|motivation|motivational words|inspire me|encourage me|encouragement|cheer me up|"
                    + "pep talk|boost my confidence|lift my mood|lift my spirits|i need inspiration|i need some inspiration|"
                    + "say something positive|say something nice|i feel like giving up|i want to give up|"
                    + "i can't do it|i cant do it|i can not do it)\\b");
    private static final Pattern MOOD = Pattern.compile(
            "^(?:i'm|i am|im|i feel|i'm feeling|im feeling|i am feeling|feeling|i'm getting|i am getting|i got|i feel so|"
                    + "i'm so|i am so|i've been feeling|i have been feeling)\\s+"
                    + "(?:so |very |really |a bit |a little |little |kind of |quite |too |extremely |super |totally |bit )*"
                    + "(sad|unhappy|down|low|upset|depressed|heartbroken|bored|boring|tired|exhausted|sleepy|worn out|stressed|"
                    + "stressed out|anxious|worried|tense|nervous|scared|lonely|alone|angry|frustrated|irritated|"
                    + "annoyed|happy|great|excited|good|fantastic|wonderful)\\b");
    /** "I'm low on battery", "I'm worried about my balance": not a mood to talk about. */
    private static final Pattern NOT_MOOD = Pattern.compile(
            "\\b(?:battery|charge|charging|balance|data|storage|memory|signal|network|fuel|petrol|money|cash|on time|late)\\b");
    private static final Pattern GIVE_UP = Pattern.compile(
            "^(?:i )?give up$|^(?:i )?give up(?: tell me)?(?: the answer)?$|^(?:ok )?(?:tell|say|reveal|give)(?: me)? the answer$"
                    + "|^(?:what is|what's|whats) the answer$|^i (?:don't|dont|do not) know(?: the answer)?$");

    private static final String[][] TOPICS = {
            {"tamilnadu", "tamil nadu", "tamilnadu", "chennai", "madurai", "tamil nadu history"},
            {"science", "science", "sciences", "physics", "chemistry", "biology", "space", "planets", "astronomy",
                    "nature", "animals", "human body"},
            {"india", "india", "indian", "bharat", "indian history", "history", "freedom struggle"},
            {"world", "world", "geography", "countries", "capitals", "the world", "world geography"},
            {"general", "general", "general knowledge", "gk", "maths", "math", "mathematics", "numbers",
                    "anything", "everything", "random", "mixed", "music", "sports"},
    };

    // ------------------------------------------------------------------ parsing

    /** Strips politeness and the wake word from both ends. */
    static String clean(String command) {
        String s = command == null ? "" : command.trim().replaceAll("[?!,]", " ").replaceAll("\\s+", " ").trim();
        s = FILLER.matcher(s).replaceFirst("");
        s = TRAILING.matcher(s).replaceFirst("");
        return s.trim();
    }

    /**
     * The game or pastime asked for, or null. {@code openGame} is true while a riddle or the number
     * game waits for an answer, which is the only time a bare "give up" belongs here.
     */
    public static GameIntent parse(String command, boolean openGame) {
        String s = clean(command);
        if (s.isEmpty() || s.split("\\s+").length > 14) return null;

        if (openGame && GIVE_UP.matcher(s).find()) return new GameIntent(Kind.GIVE_UP);
        if (SELF_HARM.matcher(s).find()) return null;   // never treat distress as small talk
        boolean question = QUESTION.matcher(s).find();
        boolean other = OTHER_ACTION.matcher(s).find();

        if (other) return null;
        if (RANDOM.matcher(s).find() && !question) {
            GameIntent g = new GameIntent(Kind.RANDOM);
            range(s, g);
            return g;
        }
        Matcher pick = PICK.matcher(s);
        if (pick.find()) {
            String list = firstGroup(pick);
            List<String> choices = splitChoices(list, s.contains("between") || s.contains("among"));
            if (choices.size() >= 2) {
                GameIntent g = new GameIntent(Kind.PICK);
                g.choices = choices;
                return g;
            }
        }

        if (RPS.matcher(s).find()) {
            GameIntent g = new GameIntent(Kind.RPS);
            String rest = RPS.matcher(s).replaceAll(" ");
            g.move = Chance.parseMove(rest);
            return g;
        }
        if (COIN.matcher(s).find()) return new GameIntent(Kind.COIN);
        Matcher dice = DICE.matcher(s);
        if (dice.find()) {
            GameIntent g = new GameIntent(Kind.DICE);
            if (dice.group(1) != null) {
                Integer n = SpokenNumbers.first(dice.group(1));
                if (n == null) return null;          // "roll the big dice"? not ours
                g.count = Math.max(1, Math.min(10, n));
            }
            if (dice.group(2) != null) g.sides = Math.max(2, Math.min(1000, Integer.parseInt(dice.group(2))));
            Matcher sided = Pattern.compile("\\b(\\w+)[ -]sided\\b").matcher(s);
            if (sided.find()) {
                Integer n = SpokenNumbers.first(sided.group(1));
                if (n != null && n >= 2 && n <= 1000) g.sides = n;
            }
            return g;
        }
        if (GUESS.matcher(s).find() && !question) return new GameIntent(Kind.GUESS);
        if (QUIZ.matcher(s).find() && !question) return quiz(s);
        if (RIDDLE.matcher(s).find() && !NOT_RIDDLE.matcher(s).find() && !question) {
            GameIntent g = new GameIntent(Kind.RIDDLE);
            g.tamilContent = s.matches(".*\\btamil\\b.*") || s.contains("vidukathai") || s.contains("vidukadhai");
            return g;
        }
        if (MENU.matcher(s).find()) return new GameIntent(Kind.MENU);
        if (STORY.matcher(s).find() && STORY_VERB.matcher(s).find() && !NOT_STORY.matcher(s).find() && !question) {
            return story(s);
        }
        if (FACT.matcher(s).find() && !s.startsWith("is it")) return new GameIntent(Kind.FACT);
        if (!NOT_QUOTE.matcher(s).find()) {
            if (QUOTE_DAILY.matcher(s).find()) {
                GameIntent g = new GameIntent(Kind.QUOTE);
                g.daily = true;
                return g;
            }
            if (QUOTE.matcher(s).find() && !question && !s.matches(".*\\b(?:by|from) \\w+.*")) {
                return new GameIntent(Kind.QUOTE);
            }
        }
        // "write a motivation letter", "motivational song" belong elsewhere.
        if (MOTIVATE.matcher(s).find() && !question
                && !s.matches(".*\\b(?:letter|essay|speech|video|videos|song|songs|movie|book|books|wallpaper)\\b.*")) {
            return new GameIntent(Kind.MOTIVATE);
        }
        Matcher mood = MOOD.matcher(s);
        if (mood.find() && !s.matches(".*\\bnot\\b.*") && !NOT_MOOD.matcher(s).find() && s.split("\\s+").length <= 9) {
            GameIntent g = new GameIntent(Kind.MOOD);
            g.mood = moodId(mood.group(1));
            return g;
        }
        if (s.matches("^(?:so |very |really )*(?:bored|boring|i'm bored|im bored)$")) {
            GameIntent g = new GameIntent(Kind.MOOD);
            g.mood = "bored";
            return g;
        }
        return null;
    }

    /** The game picked from the menu question ("the quiz", "riddles", "you choose"), or null. */
    public static Kind menuChoice(String reply) {
        String s = clean(reply == null ? "" : reply.toLowerCase());
        if (s.matches(".*\\b(?:quiz|questions?|trivia|first one|first)\\b.*")) return Kind.QUIZ;
        if (s.matches(".*\\b(?:riddles?|puzzles?|second one|second)\\b.*")) return Kind.RIDDLE;
        if (s.matches(".*\\b(?:guess|guessing|number|numbers|third one|third)\\b.*")) return Kind.GUESS;
        if (s.matches(".*\\b(?:rock|paper|scissors?|stone|fourth one|fourth|last one)\\b.*")) return Kind.RPS;
        if (s.matches(".*\\b(?:you choose|you pick|you decide|anything|any|any one|anyone|surprise me|whatever|your choice|random)\\b.*")) {
            return Kind.MENU;   // the caller picks one at random
        }
        return null;
    }

    private static String firstGroup(Matcher m) {
        for (int i = 1; i <= m.groupCount(); i++) if (m.group(i) != null) return m.group(i);
        return "";
    }

    // First words that usually describe the next word ("masala dosa"), so they aren't separate choices.
    private static final Pattern MODIFIER = Pattern.compile(
            "masala|plain|ghee|onion|egg|chicken|veg|mutton|fish|filter|black|green|red|blue|white|yellow|hot|cold|"
                    + "ice|iced|lemon|ginger|masal|butter|paneer|fried|mini|big|small|new|old|south|north|ice cream");

    /** "tea or coffee", "tea, coffee or juice", "between tea and coffee". */
    static List<String> splitChoices(String list, boolean andSeparates) {
        List<String> out = new ArrayList<>();
        String s = list.replaceAll("^(?:between|from|among|one|for me)\\s+", "").replaceAll("[:]", " ").trim();
        String sep = andSeparates ? "\\s*,\\s*|\\s+or\\s+|\\s+and\\s+" : "\\s*,\\s*|\\s+or\\s+";
        if (!andSeparates && !s.matches(".*(?:,|\\bor\\b).*")) return out;
        for (String part : s.split(sep)) {
            String p = part.replaceAll("^(?:a|an|the|either)\\s+", "").replaceAll("\\s+(?:or|and)$", "").trim();
            if (!p.isEmpty() && !out.contains(p)) out.add(p);
        }
        // Speech recognition drops commas, so "between dosa idli and pongal" arrives as two parts;
        // a run of plain one-word items before the last one is really a list.
        if (andSeparates && out.size() == 2 && !out.get(1).contains(" ")) {
            String[] words = out.get(0).split("\\s+");
            if (words.length >= 2 && words.length <= 4 && !MODIFIER.matcher(words[0]).matches()) {
                List<String> spread = new ArrayList<>();
                for (String w : words) if (!spread.contains(w)) spread.add(w);
                if (!spread.contains(out.get(1))) spread.add(out.get(1));
                out = spread;
            }
        }
        return out.size() > 10 ? new ArrayList<>() : out;
    }

    private static void range(String s, GameIntent g) {
        Matcher between = Pattern.compile("\\b(?:between|from)\\s+(.+?)\\s+(?:and|to|till|until)\\s+(.+)$").matcher(s);
        Matcher upTo = Pattern.compile("\\b(?:up to|upto|under|below|less than|within|till|until|out of|to)\\s+(.+)$").matcher(s);
        if (between.find()) {
            Integer a = SpokenNumbers.first(between.group(1));
            Integer b = SpokenNumbers.first(between.group(2));
            if (a != null && b != null) { g.lo = Math.min(a, b); g.hi = Math.max(a, b); }
        } else if (upTo.find()) {
            Integer b = SpokenNumbers.first(upTo.group(1));
            if (b != null && b >= 1) {
                boolean exclusive = upTo.group(0).startsWith("under") || upTo.group(0).startsWith("below")
                        || upTo.group(0).startsWith("less than");
                g.lo = 1;
                g.hi = exclusive ? Math.max(1, b - 1) : b;
            }
        }
    }

    private static GameIntent quiz(String s) {
        GameIntent g = new GameIntent(Kind.QUIZ);
        boolean nadu = s.matches(".*\\btamil ?nadu\\b.*");
        if (!nadu && s.matches(".*\\btamil\\b.*")) {
            g.tamilContent = true;          // "Tamil quiz", "quiz in Tamil", "quiz on Tamil"
            return g;
        }
        String topicText = "";
        Matcher on = Pattern.compile("\\b(?:on|about|in|of|related to|regarding)\\s+(?:the )?(.+)$").matcher(s);
        if (on.find()) topicText = on.group(1).replaceAll("\\b(?:quiz|quizzes|questions?|please|topic|subject)\\b", "").trim();
        String found = topicIn(s);
        if (found != null) {
            g.topic = found;
        } else if (!topicText.isEmpty()) {
            g.topic = topicText;
            g.unknownTopic = true;
        }
        return g;
    }

    /** The bank topic named anywhere in the command, or null. */
    static String topicIn(String s) {
        for (String[] t : TOPICS) {
            for (int i = 1; i < t.length; i++) {
                if (s.matches(".*\\b" + Pattern.quote(t[i]) + "\\b.*")) return t[0];
            }
        }
        // "science quiz", "india quiz" with the keyword before "quiz" are covered above.
        return null;
    }

    private static GameIntent story(String s) {
        GameIntent g = new GameIntent(Kind.STORY);
        g.tamilContent = s.matches(".*\\btamil\\b.*");
        g.bedtime = s.matches(".*\\b(?:bedtime|bed time|sleep|sleepy|night|good night|lullaby)\\b.*");
        Matcher about = STORY_ABOUT.matcher(s);
        if (about.find()) {
            String topic = about.group(1).replaceAll("\\b(?:in tamil|in english|please|for kids|for children)\\b", "").trim();
            if (!topic.isEmpty()) g.topic = topic;
        }
        return g;
    }

    static String moodId(String word) {
        switch (word) {
            case "sad": case "unhappy": case "down": case "low": case "upset": case "depressed": case "heartbroken":
                return "sad";
            case "bored": case "boring":
                return "bored";
            case "tired": case "exhausted": case "sleepy": case "worn out":
                return "tired";
            case "stressed": case "stressed out": case "anxious": case "worried": case "tense": case "nervous":
            case "scared":
                return "stressed";
            case "lonely": case "alone":
                return "lonely";
            case "angry": case "frustrated": case "irritated": case "annoyed":
                return "angry";
            default:
                return "happy";
        }
    }
}
