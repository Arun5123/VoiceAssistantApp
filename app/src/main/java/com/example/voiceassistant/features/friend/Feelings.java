package com.example.voiceassistant.features.friend;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads how the user feels from a first-person statement ("I'm upset with my brother", "work is
 * too much", "my boss shouted at me", "I had a long day"): the feeling, who or what it is about,
 * and whether it was said with nothing else ("I'm sad"). Pure.
 */
public final class Feelings {
    private Feelings() {}

    public enum Emotion { SAD, STRESSED, ANGRY, LONELY, TIRED, EXCITED, PROUD, GRIEF, GLAD }

    public enum Topic { NONE, WORK, FAMILY, PARTNER, FRIEND, MONEY, HEALTH, STUDIES, SLEEP }

    /** What was understood. */
    public static final class Feeling {
        public final Emotion emotion;
        public final Topic topic;
        /** Who it is about, or null. */
        final People.Person person;
        /** What it is about in the user's words, second person ("the release tomorrow"), or "". */
        public final String about;
        /** Said with no reason at all: "I'm sad", "I'm so tired today". */
        public final boolean bare;
        /** Heavy words ("I hate my life", "I can't take it anymore"): answered with extra care. */
        public final boolean heavy;
        /** The feeling word as said ("upset", "fed up"), or "". */
        public final String word;

        Feeling(Emotion emotion, Topic topic, People.Person person, String about, boolean bare, boolean heavy, String word) {
            this.emotion = emotion;
            this.topic = topic;
            this.person = person;
            this.about = about == null ? "" : about;
            this.bare = bare;
            this.heavy = heavy;
            this.word = word == null ? "" : word;
        }
    }

    private static final String LEAD = "^(?:today )?(?:i'm|i am|im|i feel|i'm feeling|i am feeling|im feeling|feeling|i've been feeling|"
            + "i have been feeling|i've been|i have been|i'm getting|i am getting|i got|i felt|i was|i'm just|i am just|i just feel|"
            + "i'm still|i am still|i still feel)";
    private static final String INT = "(?:\\s+(?:so|very|really|a bit|a little bit|a little|little|kind of|kinda|quite|too|extremely|super|"
            + "totally|bit|just|pretty|still|always|damn|bloody|feeling|getting|a lot|truly|genuinely))*";

    private static final String SAD_W = "sad|unhappy|down|low|upset|depressed|heartbroken|hurt|miserable|disappointed|hopeless|"
            + "broken|gloomy|blue|not (?:feeling )?(?:good|okay|ok|great|fine|myself|alright|happy)|like crying|crying|in tears|dejected";
    private static final String STRESS_W = "stressed out|stressed|anxious|tense|nervous|overwhelmed|restless|worried|uneasy|"
            + "under (?:a lot of |so much |too much |huge |great )?(?:pressure|stress)|panicking|scared|afraid|frightened|terrified|"
            + "burnt out|burned out|freaking out|tensed|in tension";
    private static final String ANGRY_W = "angry|furious|mad|irritated|annoyed|frustrated|pissed off|pissed|fed up|sick of|"
            + "tired of|livid|done with|sick and tired of";
    private static final String LONELY_W = "lonely|all alone|alone|left out|isolated|homesick|unwanted|invisible";
    private static final String TIRED_W = "tired|exhausted|sleepy|worn out|drained|dead tired|wiped out|sleepless|done for the day|beat|knackered";
    private static final String EXCITED_W = "excited|thrilled|pumped|over the moon|super happy|so happy|very happy|really happy|overjoyed|on top of the world";
    private static final String PROUD_W = "proud";

    private static final Pattern MOOD = Pattern.compile(LEAD + INT + "\\s+(" + ANGRY_W + "|" + STRESS_W + "|" + LONELY_W + "|" + TIRED_W + "|"
            + EXCITED_W + "|" + PROUD_W + "|" + SAD_W + ")\\b(.*)$");
    /** "I'm low on battery", "I'm down with fever", "I'm worried about my balance": not for a friend's ear. */
    private static final Pattern NOT_MOOD = Pattern.compile("\\b(?:battery|charge|charging|balance|data pack|data|storage|memory|signal|network|"
            + "fuel|petrol|diesel|cash|on time|late for|down with|down to|down for|down the|downstairs|low on|mad about|mad for|"
            + "hurt my (?:leg|hand|arm|back|knee|foot|finger|head|shoulder|ankle|neck)|recharge|password|otp)\\b");
    private static final Pattern NEGATED = Pattern.compile("\\b(?:not|never|no longer|isn't|wasn't)\\s+(?:so |very |really |that |too |at all )?("
            + ANGRY_W + "|" + STRESS_W + "|" + LONELY_W + "|" + TIRED_W + "|sad|unhappy|upset|depressed)\\b");
    /** What follows the feeling word and still leaves it "bare": "today", "right now", "these days". */
    private static final Pattern FILLER_TAIL = Pattern.compile("^(?:\\s+(?:today|now|right now|tonight|these days|lately|again|"
            + "this morning|this evening|all day|always|a lot|and|so much|out|yaar|da|macha|man|buddy|jarvis|as well|too|"
            + "of late|nowadays|recently|since morning|for no reason|i don't know why|and i don't know why|honestly))*\\s*$");
    private static final Pattern REASON = Pattern.compile("^\\s+(?:and\\s+)?(?:about|because of|because|cause|with|at|of|for|since|that|as|"
            + "due to|by|after|from|over|regarding|thinking about|when)\\s+(.+)$");

    /** Health's own bare pattern ("I'm stressed", "I'm feeling anxious today"): its breathing offer keeps these. */
    private static final Pattern HEALTH_BARE = Pattern.compile("^(?:i'm|i am|im|i feel|i'm feeling|i am feeling|im feeling|"
            + "feeling)\\s+(?:very |so |really |a bit |a little |a little bit |too |quite |super |extremely |kind of )*"
            + "(?:stressed|stressed out|anxious|tense|nervous|overwhelmed|restless|worried|uneasy|under pressure|under stress|"
            + "stress)(?:\\s+(?:today|now|right now|out|sir))?$");
    /** The games feature's pinned phrasing: "I'm feeling bored". */
    private static final Pattern GAMES_BORED = Pattern.compile("^(?:i'm|i am|im|i feel|i'm feeling|im feeling|i am feeling|feeling)\\s+"
            + "(?:so |very |really |a bit |a little |quite |too |super |totally )*(?:feeling )?(?:bored|boring)$");

    /**
     * Phrases an older feature answers and an existing routing test pins there ("I'm stressed" to
     * health, "I'm feeling bored" to games). The friend leaves them alone.
     */
    public static boolean legacyOwned(String command) {
        String c = norm(command);
        if (HEALTH_BARE.matcher(c).matches()) return true;
        return GAMES_BORED.matcher(c).matches() && c.contains("feel");
    }

    private static final String REL = People.relationRegex();

    private static final class Rule {
        final Pattern p;
        final Emotion e;
        final Topic t;
        final boolean heavy;
        /** Group holding what it is about (0: none). */
        final int about;

        Rule(String regex, Emotion e, Topic t, boolean heavy, int about) {
            this.p = Pattern.compile(regex);
            this.e = e;
            this.t = t;
            this.heavy = heavy;
            this.about = about;
        }
    }

    private static final String DAY_TAIL = "(?:\\s+(?:today|at work|at office|at the office|in office|at home|at college|at school|again|yaar|man))*";
    private static final Rule[] RULES = {
            // ---- loss
            new Rule("^(?:my|our) (?:dear |beloved )?(" + REL + "|[a-z]+) (?:has |just )?(?:passed away|died|is no more|expired|left us)\\b.*$", Emotion.GRIEF, Topic.FAMILY, false, 0),
            new Rule("^i (?:just )?lost my (" + REL + ")(?: (?:today|yesterday|last (?:week|month|year|night)|recently))?$", Emotion.GRIEF, Topic.FAMILY, false, 0),
            // ---- heavy, but not about self-harm
            new Rule("^i (?:can't|cant|cannot) (?:take|handle|bear|do) (?:it|this|all this)(?: any ?more| any longer)?$", Emotion.STRESSED, Topic.NONE, true, 0),
            new Rule("^i hate (?:my life|myself|everything|everyone)$", Emotion.SAD, Topic.NONE, true, 0),
            new Rule("^i(?:'m| am) (?:a |such a |a complete |a total )?(?:failure|loser|useless|worthless|good for nothing|burden|waste)$", Emotion.SAD, Topic.NONE, true, 0),
            new Rule("^i(?:'m| am) (?:so |just )?(?:done|tired|fed up|sick) (?:of|with) (?:everything|life|it all|all this|this life|living like this)$", Emotion.SAD, Topic.NONE, true, 0),
            new Rule("^(?:what's|what is|whats) the (?:point|use)(?: of (?:anything|it all|all this|everything|trying|living like this))?$", Emotion.SAD, Topic.NONE, true, 0),
            new Rule("^(?:everything|my (?:whole )?life) is (?:falling apart|ruined|a mess|finished|over|going wrong)$", Emotion.SAD, Topic.NONE, true, 0),
            new Rule("^i (?:give up|have given up)(?: on (?:everything|life|myself))?$", Emotion.SAD, Topic.NONE, true, 0),
            new Rule("^i(?:'m| am) (?:having|getting) (?:a |an )?(?:panic|anxiety) attack$", Emotion.STRESSED, Topic.HEALTH, true, 0),
            // ---- anger
            new Rule("^i (?:had|got into|just had|have had) (?:a |an )?(?:big |huge |bad |terrible |small |silly |nasty |major )?(?:fight|argument|quarrel|"
                    + "misunderstanding|clash|issue|problem)s? with (.+)$", Emotion.ANGRY, Topic.NONE, false, 1),
            new Rule("^i fought with (.+)$", Emotion.ANGRY, Topic.NONE, false, 1),
            new Rule("^(.+?) (?:shouted at|scolded|yelled at|screamed at|insulted|blamed|humiliated|ignored|cheated|betrayed|lied to|"
                    + "was rude to|is being rude to|hurt|embarrassed|made fun of|is not talking to|isn't talking to|stopped talking to|"
                    + "is angry with|is upset with|is fighting with|doesn't listen to|never listens to|doesn't understand|is avoiding)"
                    + " me(?: (?:today|again|badly|in front of (?:everyone|everybody|the team|my team|others)|for no reason|at work|yesterday))*$",
                    Emotion.ANGRY, Topic.NONE, false, 1),
            new Rule("^i (?:really |just |absolutely )?(?:hate|can't stand|cant stand) (?:my )?(job|boss|work|office|manager|company|college|school|"
                    + "team|team lead|client|clients|colleagues?|commute|this city|this place|mondays)$", Emotion.ANGRY, Topic.WORK, false, 1),
            // ---- sadness
            new Rule("^i (?:really |so |just |badly )?miss(?:ing)? (.+)$", Emotion.LONELY, Topic.NONE, false, 1),
            new Rule("^i(?:'m| am) missing (.+)$", Emotion.LONELY, Topic.NONE, false, 1),
            new Rule("^i failed (?:in )?(?:my |the |an? )?(.+)$", Emotion.SAD, Topic.STUDIES, false, 1),
            new Rule("^i (?:just )?(?:lost my job|got fired|was fired|got laid off|was laid off|have been laid off|got sacked)$", Emotion.SAD, Topic.WORK, false, 0),
            new Rule("^i (?:got|was) (?:rejected|dumped|turned down)(?: (?:again|today|by .+|for .+|in .+))?$", Emotion.SAD, Topic.NONE, false, 0),
            new Rule("^i (?:didn't|did not|didnt) get (?:the|a|that|my|any) (job|promotion|offer|visa|seat|admission|hike|raise|bonus|"
                    + "appraisal|increment|loan|project|role|rating)$", Emotion.SAD, Topic.WORK, false, 1),
            new Rule("^(?:we|i) (?:just )?broke up$|^(?:my )?(?:girlfriend|boyfriend|wife|husband|partner|fiance|fiancee) (?:broke up with|left|is leaving|dumped) me$",
                    Emotion.SAD, Topic.PARTNER, false, 0),
            new Rule("^(?:today|it|this) (?:was|is|has been) (?:a |an |such a |really a |one |the )?(?:very |really )?(?:bad|terrible|awful|horrible|rough|tough|hard|"
                    + "worst|difficult|sad|lousy|rotten)(?: day| one)" + DAY_TAIL + "$", Emotion.SAD, Topic.NONE, false, 0),
            new Rule("^i(?:'m| am) having (?:a |an |such a )?(?:very |really )?(?:bad|terrible|awful|horrible|rough|tough|hard|worst|difficult|lousy) day" + DAY_TAIL + "$",
                    Emotion.SAD, Topic.NONE, false, 0),
            new Rule("^i had (?:a |an |such a )?(?:very |really )?(?:bad|terrible|awful|horrible|rough|tough|hard|worst|difficult|sad|lousy) day" + DAY_TAIL + "$",
                    Emotion.SAD, Topic.NONE, false, 0),
            new Rule("^i had (?:a |an |such a )?(?:very |really )?(?:stressful|hectic|crazy|tense) day" + DAY_TAIL + "$", Emotion.STRESSED, Topic.NONE, false, 0),
            new Rule("^i had (?:a |an |such a )?(?:very |really )?(?:long|tiring|exhausting|busy) day" + DAY_TAIL + "$", Emotion.TIRED, Topic.NONE, false, 0),
            new Rule("^i(?:'m| am) (?:going|passing) through (?:a |some |a very |a really )?(?:tough|hard|rough|bad|difficult|dark|low) (?:time|times|phase|patch|period)$",
                    Emotion.SAD, Topic.NONE, false, 0),
            new Rule("^nothing is (?:going|working)(?: out)?(?: right| well)?(?: for me)?$|^nothing(?:'s| is) going my way$", Emotion.SAD, Topic.NONE, false, 0),
            new Rule("^i (?:feel like|want to|need to|just want to|could) cry(?:ing)?$|^i need a hug$|^i feel like a failure$", Emotion.SAD, Topic.NONE, false, 0),
            new Rule("^i have (?:some |a bit of )?(?:bad|sad|terrible) news$", Emotion.SAD, Topic.NONE, false, 0),
            new Rule("^i(?:'m| am) not (?:doing|feeling) (?:well|good|great|okay|ok|so good|too good) (?:mentally|emotionally|at all these days|these days)$", Emotion.SAD, Topic.NONE, false, 0),
            // ---- loneliness
            new Rule("^(?:nobody|no one|no body) (?:cares|understands|loves|likes|listens|talks|wants|bothers|asks)(?: about| to| for)?(?: me)?$",
                    Emotion.LONELY, Topic.NONE, false, 0),
            new Rule("^i (?:have|got|have got) (?:no one|nobody|no friends|no one to talk to|nobody to talk to|no one to share with)$", Emotion.LONELY, Topic.NONE, false, 0),
            new Rule("^i (?:need|want) (?:someone|somebody) to talk (?:to|with)$|^i have no one to talk to$", Emotion.LONELY, Topic.NONE, false, 0),
            new Rule("^i feel like (?:nobody|no one) (?:cares|understands me|loves me|likes me|listens|wants me)$", Emotion.LONELY, Topic.NONE, false, 0),
            // ---- stress
            new Rule("^(?:my )?(work|office|job|college|school|life|studies|study|this project|the project|my project) is (?:just |really |getting |becoming )?"
                    + "(?:too much|killing me|stressing me(?: out)?|driving me (?:crazy|mad|nuts)|so stressful|very stressful|too stressful|stressful|hectic|"
                    + "so hectic|overwhelming|eating me up|a mess|hell|draining me|exhausting)$", Emotion.STRESSED, Topic.WORK, false, 1),
            new Rule("^(?:i have|i've got|i have got|there is|there's) (?:too much|so much|a lot of|lots of|way too much) (work|pressure|stress|tension|"
                    + "workload)(?: (?:at|in|from) (?:work|office|the office|home|college|school))?(?: (?:today|these days|this week|now))?$", Emotion.STRESSED, Topic.WORK, false, 0),
            new Rule("^i have (?:a |an |so many |too many |many )?(?:tight |crazy |big |huge |impossible )?deadlines?(?: (?:tomorrow|today|this week|coming up|at work))?$",
                    Emotion.STRESSED, Topic.WORK, false, 0),
            new Rule("^i (?:can't|cant|cannot|couldn't|am not able to|am unable to) (?:focus|concentrate|think(?: straight| clearly)?|relax|switch off|calm down)"
                    + "(?: (?:at all|properly|these days|today|on (?:my )?(?:work|studies|anything)|on anything))*$", Emotion.STRESSED, Topic.NONE, false, 0),
            new Rule("^i(?:'m| am) (?:in|having|under) (?:a lot of |so much |too much |some |huge )?(?:tension|trouble|stress)(?: (?:at|in) (?:work|office|home))?$",
                    Emotion.STRESSED, Topic.NONE, false, 0),
            // ---- tiredness
            new Rule("^i (?:can't|cant|cannot|couldn't|am not able to|am unable to) (?:sleep|get (?:any |to )?sleep|fall asleep)"
                    + "(?: (?:at all|properly|these days|at night|tonight|well|again|last night))*$", Emotion.TIRED, Topic.SLEEP, false, 0),
            new Rule("^i (?:didn't|did not|didnt|couldn't|could not|hardly|barely) (?:sleep|slept|get any sleep)(?: (?:well|at all|last night|properly|much|yesterday))*$",
                    Emotion.TIRED, Topic.SLEEP, false, 0),
            new Rule("^i (?:really |badly |just )?need (?:a break|some rest|rest|a holiday|a vacation|some sleep|a day off|some time off|to rest)$", Emotion.TIRED, Topic.NONE, false, 0),
            new Rule("^i have no energy(?: (?:today|left|at all|these days))?$|^i(?:'m| am) running on empty$", Emotion.TIRED, Topic.NONE, false, 0),
            // ---- good things
            new Rule("^i(?:'m| am) (?:so |very |really |super )?proud of (.+)$", Emotion.PROUD, Topic.NONE, false, 1),
            new Rule("^i (?:finally )?did it$|^i finally (?:did|made) it$|^i made it$", Emotion.PROUD, Topic.NONE, false, 0),
            new Rule("^i have (?:some |a bit of |a piece of )?(?:good|great|big|amazing|wonderful|exciting|happy|awesome|fantastic) news(?: (?:for you|to share|today))?$"
                    + "|^guess what(?: happened(?: today)?)?$", Emotion.EXCITED, Topic.NONE, false, 0),
            new Rule("^i (?:can't|cant|cannot) wait (?:for|to|till|until) (.+)$", Emotion.EXCITED, Topic.NONE, false, 1),
            new Rule("^i(?:'m| am) (?:really |so |very )?looking forward to (.+)$", Emotion.EXCITED, Topic.NONE, false, 1),
            new Rule("^(?:today|it|this) (?:was|is|has been) (?:a |an |such a |really a |one |the )?(?:very |really )?(?:great|good|wonderful|amazing|fantastic|awesome|"
                    + "lovely|super|nice|fun|beautiful|brilliant|best|happy|perfect)(?: day| one)" + DAY_TAIL + "$", Emotion.GLAD, Topic.NONE, false, 0),
            new Rule("^i had (?:a |an |such a )?(?:very |really )?(?:great|good|wonderful|amazing|fantastic|awesome|lovely|super|nice|fun|beautiful|"
                    + "brilliant|happy|perfect|productive) day" + DAY_TAIL + "$", Emotion.GLAD, Topic.NONE, false, 0),
    };

    static String norm(String command) {
        return command == null ? "" : command.toLowerCase(Locale.ROOT).replace('’', '\'').trim().replaceAll("\\s+", " ")
                .replaceAll("^(?:hey |ok |okay )?jarvis,? ", "").replaceAll("[.!?]+$", "").replaceAll("^(?:you know(?: what)?|honestly|actually|"
                        + "frankly|to be honest|i think|i guess|well|man|yaar|dude|macha|buddy|oh god|oh no|ugh|hmm)[, ]+", "");
    }

    /** The feeling in a statement the user makes to Jarvis, or null. At most 18 words: longer is dictation. */
    public static Feeling find(String command) {
        String c = norm(command);
        if (c.isEmpty() || c.split(" ").length > 18) return null;
        for (Rule r : RULES) {
            Matcher m = r.p.matcher(c);
            if (!m.matches()) continue;
            String about = r.about > 0 && m.group(r.about) != null ? m.group(r.about).trim() : "";
            People.Person person = People.find(c);
            // "I miss my phone", "I failed to log in": not feelings.
            if (about.matches("(?:the |my )?(?:phone|bus|train|flight|call|calls|message|messages|deadline|turn|exit|class|meeting|signal|network|wallet|keys|charger|laptop|earphones|bike|car|alarm|show|match|movie|bill|payment|due date|point|target)\\b.*") || about.startsWith("to ")) continue;
            // "X shouted at me": X must be a person we can name, or it isn't about feelings ("the app ignored me").
            if (r.e == Emotion.ANGRY && r.about == 1 && r.p.pattern().startsWith("^(.+?)") && person == null && !about.matches("(?:he|she|they|everyone|everybody|people)")) {
                continue;
            }
            Topic t = r.t == Topic.NONE || r.e == Emotion.GRIEF ? topic(c, person, r.t) : r.t;
            String tidy = tidyAbout(about);
            if (tidy.matches("(?:job|boss|work|office|manager|company|college|school|team|team lead|client|clients|colleague|colleagues|commute)")) tidy = "your " + tidy;
            return new Feeling(r.e, t, person, tidy, false, r.heavy, "");
        }
        Matcher m = MOOD.matcher(c);
        if (!m.matches() || NOT_MOOD.matcher(c).find() || NEGATED.matcher(c).find()) return null;
        String word = m.group(1);
        String tail = m.group(2) == null ? "" : m.group(2);
        Emotion e = emotion(word);
        boolean bare = FILLER_TAIL.matcher(tail).matches();
        String about = "";
        if (!bare) {
            Matcher r = REASON.matcher(tail);
            if (r.matches()) about = r.group(1).trim();
            else if (word.matches("fed up|sick of|tired of|done with|sick and tired of|proud")) about = tail.trim().replaceAll("^(?:of|with) ", "");
            else return null; // "I'm down the road", "I'm low key fine": not understood, so not claimed
        }
        if (about.matches("(?:the |my )?(?:battery|phone|network|wifi|internet|signal|app|laptop|tv)\\b.*")) return null;
        People.Person person = People.find(c);
        return new Feeling(e, topic(c, person, Topic.NONE), person, tidyAbout(about), bare, false, word);
    }

    static Emotion emotion(String word) {
        if (word.matches(ANGRY_W)) return Emotion.ANGRY;
        if (word.matches(STRESS_W)) return Emotion.STRESSED;
        if (word.matches(LONELY_W)) return Emotion.LONELY;
        if (word.matches(TIRED_W)) return Emotion.TIRED;
        if (word.matches(EXCITED_W)) return Emotion.EXCITED;
        if (word.matches(PROUD_W)) return Emotion.PROUD;
        return Emotion.SAD;
    }

    private static final Pattern WORK = Pattern.compile("\\b(?:work|office|job|boss|manager|deadline|deadlines|release|project|meeting|meetings|interview|"
            + "appraisal|client|clients|colleague|colleagues|team|promotion|deployment|production|bug|bugs|code|sprint|presentation|demo|"
            + "review|salary hike|hike|company|workload|shift|overtime|trading|trade|market|loss in the market)\\b");
    private static final Pattern STUDIES = Pattern.compile("\\b(?:exam|exams|test|marks|results?|college|school|study|studies|class|semester|"
            + "assignment|homework|viva|arrears?|backlog|neet|jee|upsc|tnpsc|board exams?)\\b");
    private static final Pattern MONEY = Pattern.compile("\\b(?:money|loan|loans|emi|debt|debts|rent|bills?|salary|expenses|savings|"
            + "financial|finances|credit card)\\b");
    private static final Pattern HEALTH = Pattern.compile("\\b(?:health|sick|fever|hospital|doctor|pain|surgery|operation|illness|"
            + "diagnosis|reports?|scan|sugar|bp|pressure tablet|weight)\\b");
    private static final Pattern SLEEP = Pattern.compile("\\b(?:sleep|sleeping|slept|insomnia|nightmares?)\\b");

    /** What the sentence is about; a named person decides it first ("my boss" is work, "my wife" is partner). */
    static Topic topic(String text, People.Person person, Topic fallback) {
        if (person != null) {
            switch (person.group) {
                case "work": return Topic.WORK;
                case "partner": return Topic.PARTNER;
                case "friend": return Topic.FRIEND;
                case "family": case "pet": return Topic.FAMILY;
                default: break;
            }
        }
        String t = text == null ? "" : text.toLowerCase(Locale.ROOT);
        if (WORK.matcher(t).find()) return Topic.WORK;
        if (STUDIES.matcher(t).find()) return Topic.STUDIES;
        if (MONEY.matcher(t).find()) return Topic.MONEY;
        if (SLEEP.matcher(t).find()) return Topic.SLEEP;
        if (HEALTH.matcher(t).find()) return Topic.HEALTH;
        if (person != null && person.group.equals("name")) return Topic.FRIEND;
        return fallback;
    }

    /** "my release tomorrow" -> "your release tomorrow": ready to say back. */
    static String tidyAbout(String about) {
        if (about == null || about.isEmpty()) return "";
        String a = about.replaceAll("\\s+(?:yaar|da|man|jarvis|you know)$", "").trim();
        if (a.split(" ").length > 9) return "";
        return com.example.voiceassistant.features.lists.MemoryBook.secondPerson(a).toLowerCase(Locale.ROOT)
                .replaceAll("\\bi\\b", "I");
    }

    // ------------------------------------------------------------------ inside a longer answer

    private static final Pattern ANY_LOW = Pattern.compile("\\b(?:sad|upset|depressed|low|down|hurt|crying|cried|lonely|alone|angry|furious|"
            + "irritated|annoyed|frustrated|fed up|stressed|stressful|anxious|tense|tension|worried|nervous|scared|tired|exhausted|drained|"
            + "hectic|terrible|awful|horrible|bad|rough|tough|worst|failed|fight|argument|shouted|scolded|pressure|headache|"
            + "disappointed|boring|bored|sick|fever|pain|lost|rejected|missed|problem|problems|issue|issues)\\b"
            + "|கஷ்ட|சோக|கோப|கவலை|டென்ஷன்|களைப்|சோர்வ|வலி|மோசம|பிரச்ச|சண்டை|வருத்த|தனிமை|அழுத்த");
    private static final Pattern ANY_GOOD = Pattern.compile("\\b(?:good|great|happy|fun|enjoyed|enjoy|nice|wonderful|awesome|productive|relaxed|"
            + "excited|proud|amazing|fantastic|peaceful|glad|lovely|celebrated|won|success|successful|finished|completed|laughed|"
            + "better|best|fine|super|brilliant|well|smooth|smoothly|promoted|passed|cleared)\\b"
            + "|மகிழ்ச்சி|சந்தோஷ|நல்ல|அருமை|சூப்பர்|நன்றாக|ஜாலி|பெருமை|நிம்மதி|வெற்றி");
    private static final Pattern NOT_BEFORE = Pattern.compile("\\b(?:not|wasn't|didn't|isn't|never|no|hardly|weren't|don't)\\s+(?:so |very |that |too |really |go |feel |feeling |at all )?$");

    /** +n happy words, -n unhappy ones, with "not good" / "not bad" turned around. For answers like "how was your day". */
    public static int polarity(String text) {
        if (text == null) return 0;
        String t = text.toLowerCase(Locale.ROOT).replace('’', '\'');
        int score = 0;
        Matcher m = ANY_GOOD.matcher(t);
        while (m.find()) score += NOT_BEFORE.matcher(t.substring(0, m.start())).find() || t.startsWith(" illa", m.end()) || t.startsWith(" இல்ல", m.end()) ? -1 : 1;
        m = ANY_LOW.matcher(t);
        while (m.find()) score += NOT_BEFORE.matcher(t.substring(0, m.start())).find() ? 1 : -1;
        return score;
    }
}
