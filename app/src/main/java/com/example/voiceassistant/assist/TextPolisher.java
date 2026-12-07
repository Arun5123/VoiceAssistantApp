package com.example.voiceassistant.assist;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * On-device grammar clean-up for dictated messages, so what Jarvis sends reads like a person wrote
 * it. Rule-based and conservative: it never adds facts or changes meaning, and text that is
 * already good comes back unchanged (apart from a missing full stop).
 *
 * <p>What it fixes: sentence capitals, "i" -> "I", question marks ("are you coming" -> "Are you
 * coming?"), spoken punctuation ("comma", "full stop", "question mark"), fillers and stutters
 * ("um", "the the"), chat shorthand ("u", "pls", "tmrw"), times ("5 pm" -> "5 PM"), articles
 * ("a hour" -> "an hour"), and common Indian-English patterns ("what you are doing" -> "What are
 * you doing?", "he don't" -> "he doesn't", "today evening" -> "this evening", "revert back" ->
 * "get back", "since 2 days" -> "for 2 days", "I am coming tomorrow na" -> "I'll come tomorrow.").
 * Links, email addresses and numbers are never touched. Tamil text only gets spacing and a full stop.
 * {@link #polite} and {@link #casual} give the variants for "make it polite" / "make it casual".
 */
public final class TextPolisher {
    private TextPolisher() {}

    /** Chat shorthand, any case. */
    private static final Map<String, String> SHORTHAND = new LinkedHashMap<>();
    /** Shorthand that is only shorthand when typed or recognised in lower case ("u", not the initial "U"). */
    private static final Map<String, String> SHORTHAND_LOWER = new LinkedHashMap<>();

    static {
        String[][] pairs = {{"pls", "please"}, {"plz", "please"}, {"plss", "please"}, {"thx", "thanks"},
                {"tnx", "thanks"}, {"thanku", "thank you"}, {"msg", "message"}, {"bcoz", "because"}, {"coz", "because"},
                {"cuz", "because"}, {"wanna", "want to"}, {"gonna", "going to"}, {"gotta", "have to"},
                {"lemme", "let me"}, {"gimme", "give me"}, {"kinda", "kind of"}, {"dunno", "don't know"},
                {"dont", "don't"}, {"cant", "can't"}, {"wont", "won't"}, {"im", "I'm"}, {"ive", "I've"},
                {"didnt", "didn't"}, {"isnt", "isn't"}, {"doesnt", "doesn't"}, {"wasnt", "wasn't"},
                {"havent", "haven't"}, {"couldnt", "couldn't"}, {"shouldnt", "shouldn't"}, {"wouldnt", "wouldn't"},
                {"btw", "by the way"}, {"asap", "as soon as possible"}, {"tmrw", "tomorrow"}, {"tmr", "tomorrow"},
                {"tmrow", "tomorrow"}, {"abt", "about"}, {"ok", "okay"}, {"b4", "before"}, {"gud", "good"},
                {"nite", "night"}, {"sry", "sorry"}, {"srry", "sorry"}, {"bday", "birthday"}, {"wat", "what"},
                {"wats", "what's"}, {"whats", "what's"}, {"thats", "that's"}, {"youre", "you're"},
                {"theyre", "they're"}, {"arent", "aren't"}, {"ppl", "people"}, {"ur", "your"}};
        for (String[] p : pairs) SHORTHAND.put(p[0], p[1]);
        String[][] lower = {{"u", "you"}, {"r", "are"}, {"k", "okay"}, {"n", "and"}, {"ty", "thank you"},
                {"tq", "thank you"}, {"ya", "yeah"}, {"gn", "good night"}, {"gm", "good morning"}};
        for (String[] p : lower) SHORTHAND_LOWER.put(p[0], p[1]);
    }

    // ---- Protected tokens: links, emails, abbreviations with dots. Swapped out while the rules run. ----

    private static final Pattern PROTECT = Pattern.compile(
            "(?i)(?:https?://|www\\.)\\S+|[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+|"
                    + "\\b[\\w-]+(?:\\.[\\w-]+)*\\.(?:com|in|org|net|co|io|gov|edu|me|app|ai|info|biz|ly|gl)(?:/\\S*)?(?![\\w])|"
                    + "\\b(?:i\\.e\\.|e\\.g\\.|etc\\.|mr\\.|mrs\\.|ms\\.|dr\\.|st\\.)");
    private static final char MARK = '';
    private static final char MARK_BASE = '';

    // ---- Spoken punctuation, fillers, repeats, times ----

    private static final String[][] SPOKEN_PUNCTUATION = {
            {"(?i)\\s*(?<!\\ba |\\bthe |\\bno )\\b(?:full ?stop|period mark)\\b", "."},
            {"(?i)\\s*(?<!\\ba |\\bthe |\\bno )\\bquestion ?mark\\b", "?"},
            {"(?i)\\s*(?<!\\ba |\\bthe |\\bno )\\bexclamation (?:mark|point)\\b", "!"},
            {"(?i)\\s*(?<!\\ba |\\bthe |\\bno )\\bcomma\\b", ","},
    };
    /** "uh huh" is a yes, not a filler. */
    private static final Pattern FILLER = Pattern.compile(
            "(?i)(?<![\\w'])(?:u+m+|u+h+(?!\\s+huh\\b)|uhm+|e+rm+|hmm+)(?![\\w'])[,.]?");
    private static final Pattern TRAILING_FILLER = Pattern.compile("(?i),\\s*(?:like|you know|i mean)\\s*([.!?]*)$");
    private static final Pattern FILLER_PHRASE = Pattern.compile("(?i),\\s*(?:like|you know|i mean)\\s*,");
    private static final Pattern LEADING_FILLER = Pattern.compile("(?i)^(?:i mean|you know|like)\\s*,\\s*");
    private static final Pattern REPEATED_WORD = Pattern.compile("(?i)(?<![\\w'])([a-z']+)(?:\\s+\\1)+(?![\\w'])");
    /** Doubled on purpose: "I had had enough", "so so", "bye bye". */
    private static final Set<String> KEEP_DOUBLED = new HashSet<>(Arrays.asList("had", "that", "bye", "so", "ha", "hah",
            "knock", "chop", "blah", "no", "yes"));
    private static final Pattern TIME = Pattern.compile(
            "(?i)\\b(\\d{1,2})(?:[:.](\\d{2})| (\\d{2})(?= ?[ap]\\.? ?m\\b))?\\s*([ap])\\.? ?m\\b(?:\\.(?!\\s+(?-i:[A-Z])))?");

    // ---- Grammar ----

    private static final Pattern QUESTION_AUX_START = Pattern.compile(
            "(?i)^(?:are|is|am|was|were|do|does|did|can|could|would|will|shall|should|have|has|had|may|might|"
                    + "won't|can't|don't|doesn't|didn't|isn't|aren't|wasn't|weren't|haven't|hasn't|shouldn't|wouldn't|"
                    + "couldn't)\\s+(?:you|he|she|it|we|they|i|there|this|that|these|those|the|your|my|his|her|our|"
                    + "their|everyone|everybody|anyone|anybody|someone|somebody|all|u)\\b");
    /** "May God bless you" is a wish, but "Is Ravi coming" is a question: a name after the helper. */
    private static final Pattern QUESTION_AUX_NAME = Pattern.compile(
            "^(?i:are|is|was|were|do|does|did|can|could|would|will|has|have|had)\\s+\\p{Lu}\\p{L}+\\s+\\p{L}");
    private static final Pattern QUESTION_WH_START = Pattern.compile(
            "(?i)^(?:(?:what|where|when|why|how|who|which|whose|whom)(?:'s|'re|'ll|'d)?\\s+(?:are|is|am|was|were|do|does|did|"
                    + "can|could|would|will|shall|should|have|has|had|may|might|won't|can't|don't|doesn't|didn't|isn't|"
                    + "aren't|wasn't|time|much|many|long|far|often|soon|old|about|else|happened|happens|come|abt)\\b|"
                    + "(?:what|where|when|why|how|who)(?:'s|'re)\\b|who\\s+\\w+|(?:which|what|whose)\\s+\\w+\\s+(?:do|does|did|is|are|was|"
                    + "were|should|will|would|can|could|have|has)\\b|which one\\b|what\\s*$|why\\s*$|how\\s*$|where\\s*$)");
    /** "hi Ravi, how are you": the greeting or "please" in front doesn't stop it being a question. */
    private static final Pattern LEAD = Pattern.compile(
            "^((?:(?i:hi|hello|hey|dear|good (?:morning|afternoon|evening|night)|okay|ok|so|sorry|well|yeah|yes|no|oh|anyway)"
                    + "\\b[^,.!?]{0,25},\\s*|(?i:please|so|and|but|also|then|by the way)\\s+)+)(.*)$");
    private static final Pattern QUESTION_TAG = Pattern.compile(
            "(?i)(?:,?\\s+(?:isn't it|is it|aren't you|don't you|won't you|can't you|didn't you|or not)|,\\s*(?:right|okay|ok))$");
    private static final Pattern TAG_NA = Pattern.compile("(?i),?\\s+(?:na+)$");
    /** "what you are doing" -> "what are you doing": Indian English keeps statement order in questions. */
    private static final Pattern WH_NOT_INVERTED = Pattern.compile(
            "(?i)^(what time|how much|how many|how long|what|where|why|how|when)\\s+(you|he|she|it|we|they)\\s+"
                    + "(are|is|was|were|will|would|can|could|should|did|didn't|won't|can't)\\b(.*)$");
    /** "what you want" -> "what do you want": a question with no helper verb at all. */
    private static final Pattern WH_NO_HELPER = Pattern.compile(
            "(?i)^(what|where|why|how)\\s+(you|we|they|he|she)\\s+(want|need|mean|think|say|like|know|do|have|eat|prefer|"
                    + "suggest|feel|expect|plan|use|see|buy|watch|play|study|work|live|go)\\b(.*)$");
    /** "u there", "you free now": short chat questions with no helper verb. */
    private static final Pattern SHORT_QUESTION = Pattern.compile(
            "(?i)^(?:you|anyone|anybody) (?:there|free|busy|around|awake|home|okay|alright|done|ready)(?: now| today| tonight)?$");
    /** "he is coming na" -> "He is coming, right?": checking something about someone else. */
    private static final Pattern NA_CHECK = Pattern.compile(
            "^(?:(?i:he|she|they|it|we|that|this|there|everything|everyone)|\\p{Lu}\\p{L}+)\\s+(?i:is|are|was|were|will|has|have|"
                    + "had|can|could|knows|said|told|got|reached|came|went|did)\\b.*");
    /** "at 7.30" -> "at 7:30" when it can only be a time (not "2.50 rupees"). */
    private static final Pattern DOT_TIME = Pattern.compile(
            "(?i)\\b(at|by|around|till|until|before|after|from|between) ([1-9]|1[0-2])\\.([0-5]\\d)\\b(?![.,]?\\d)"
                    + "(?!\\s*(?:%|rs\\b|rupees|lakhs?|crores?|kg|km|kms|litres?|liters?|percent|mb|gb|cr\\b|l\\b|k\\b))");
    private static final Pattern COMING_LATER = Pattern.compile(
            "(?i)^(?:I am|I'm) coming (tomorrow|tonight|today|later|soon|next \\w+|this \\w+|in the \\w+|on \\w+|by .+)(.*)$");
    private static final Pattern GREETING = Pattern.compile(
            "^((?i:hi|hello|hey|dear|good (?:morning|afternoon|evening|night)))"
                    + "((?: (?:(?!I\\b)\\p{Lu}\\p{L}*|(?i:all|everyone|guys|team|bro|sir|madam|ma'am|dear|there))){0,2})"
                    + "\\s+(?=\\p{Ll}|I\\b)(?!(?i:all|everyone|guys|team|bro|sir|madam|ma'am|dear|there)\\b)");
    /** "okay I will come" -> "Okay, I will come"; "no problem", "well done" and "sorry I missed it" stay. */
    private static final Pattern INTERJECTION = Pattern.compile(
            "^((?i:okay|yes|yeah|no|well|oh|alright|anyway))\\s+(?=(?:I|(?i:you|he|she|we|they|it|that|this|bye|thanks|"
                    + "thank you|see you|sure|fine|done|got it|noted))\\b)");
    /** "I'll be late by 10 minutes sorry" -> "..., sorry". */
    private static final Pattern TRAILING_COURTESY = Pattern.compile("(?i)(\\w)\\s+(sorry|thanks|thank you|please)([.!?]*)$");
    /** "hi priya can you call me": a lower-case word between a greeting and the message is a name. */
    private static final Pattern GREETING_LOWER_NAME = Pattern.compile(
            "^((?i:hi|hello|hey|dear|good (?:morning|afternoon|evening|night)))\\s+(\\p{Ll}[\\p{Ll}']+)\\s+(?=(?i:i|i'm|i'll|i've|"
                    + "can|could|would|will|how|what|where|when|why|are|is|did|do|please|we|you|thanks|thank|happy|call|"
                    + "hope|just|good|let|sorry|reached|see|kindly|it|this|that|today|tomorrow)\\b)");
    /** Words that look like a name after "hi" but are not one. */
    private static final Set<String> NOT_A_NAME = new HashSet<>(Arrays.asList("there", "all", "everyone", "guys", "team",
            "friends", "again", "and", "so", "the", "my", "to", "dear", "sir", "madam", "bro", "buddy", "dude", "folks",
            "ji", "da", "di", "man", "yaar", "how", "what", "can", "i", "is", "are", "you", "please", "good",
            "morning", "evening", "night", "afternoon", "just", "sorry", "thanks", "thank", "happy", "welcome",
            "ok", "okay", "yes", "no", "hope", "let", "it's", "its", "this", "that", "we", "they", "he", "she", "it",
            "actually", "also", "anyway", "listen", "wait", "where", "when", "why", "who", "will", "did", "do", "am",
            "was", "were", "have", "has", "had", "today", "tomorrow", "kindly", "reached", "see", "call"));
    /** Address words that stay lower case: "Hi sir," "Hey bro,". */
    private static final Set<String> LOWER_ADDRESS = new HashSet<>(Arrays.asList("sir", "madam", "bro", "buddy", "dude",
            "dear", "guys", "all", "everyone", "team", "folks", "friends", "da", "di", "ji", "yaar", "man", "there"));
    private static final Pattern MYSELF = Pattern.compile("^(?:[Mm]yself) (\\p{Lu}\\p{L}*(?: \\p{Lu}\\p{L}*)?)(?: here)?\\b");

    /** Common slips in spoken English: {pattern, replacement}, matched ignoring case. */
    private static final String[][] GRAMMAR = {
            {"\\b(he|she|it) don't\\b", "$1 doesn't"},
            {"\\b(he|she|it) do not\\b", "$1 does not"},
            // Not after a helper: "did he have" is right.
            {"(?<!\\b(?:did|does|do|can|could|will|would|should|must|may|might|shall|didn't|doesn't|don't|won't|can't) )"
                    + "\\b(he|she|it) have\\b", "$1 has"},
            {"\\b(he|she|it) are\\b", "$1 is"},
            {"\\b(I|you|we|they) has\\b", "$1 have"},
            {"\\b(do|does|did|don't|doesn't|didn't) (I|you|he|she|it|we|they) has\\b", "$1 $2 have"},
            {"\\b(I|you|we|they) does\\b", "$1 do"},
            {"\\b(you|we|they) was\\b", "$1 were"},
            {"\\bI is\\b", "I am"},
            {"\\bI are\\b", "I am"},
            {"\\b(we|they) is\\b", "$1 are"},
            {"\\bthere is (many|several|few|two|three|four|five|lots of)\\b", "there are $1"},
            {"\\btoday morning\\b", "this morning"},
            {"\\btoday afternoon\\b", "this afternoon"},
            {"\\btoday evening\\b", "this evening"},
            {"\\btoday night\\b", "tonight"},
            {"\\byesterday night\\b", "last night"},
            {"\\b(please|kindly) revert(?: back)?\\b(?!\\s+(?:back|to)\\b)", "$1 get back to me"},
            {"\\brevert back\\b", "get back"},
            {"\\brevert to me\\b", "get back to me"},
            {"\\breturn back\\b", "return"},
            {"\\breply back\\b", "reply"},
            {"\\bdiscuss about\\b", "discuss"},
            {"\\bcope up with\\b", "cope with"},
            {"\\b(can|could) able to\\b", "$1"},
            {"\\b(?:I am|I'm) agree\\b", "I agree"},
            {"\\b(?:we are|we're) agree\\b", "we agree"},
            {"\\bmore better\\b", "better"},
            {"\\bmore easier\\b", "easier"},
            {"\\bmost best\\b", "best"},
            {"\\bdo the needful\\b", "take care of it"},
            {"\\bwhat is your good name\\b", "what is your name"},
            {"\\bout of station\\b", "out of town"},
            {"\\b(?:I am|I'm) (waiting|working|staying|living|trying|studying|searching|looking)\\b(?=[^.!?]*\\bsince\\b)",
                    "I have been $1"},
            {"\\b(we|they|you) are (waiting|working|staying|living|trying|studying|searching|looking)\\b(?=[^.!?]*\\bsince\\b)",
                    "$1 have been $2"},
            {"\\b(he|she) is (waiting|working|staying|living|trying|studying|searching|looking)\\b(?=[^.!?]*\\bsince\\b)",
                    "$1 has been $2"},
            {"\\bsince (1|one|a|an) (minute|hour|day|week|month|year)\\b", "for $1 $2"},
            {"\\bsince (\\d+|a few|few|two|three|four|five|six|seven|eight|nine|ten|many|several) "
                    + "(minutes|hours|days|weeks|months|years)\\b", "for $1 $2"},
            {"\\b(\\d+|a few|few|two|three|four|five|six|seven|eight|nine|ten|many|several) "
                    + "(days|weeks|months|years) back\\b", "$1 $2 ago"},
            {"(?<!\\b(?:come|carry|go|hold|move|log|turn|switch|keep|put|try|get|going|coming|later|so) )"
                    + "\\bon (tomorrow|today|yesterday)\\b(?!')", "$1"},
            {"\\b(am|is|are|was|were|I'm|be|stay|staying|stayed) in home\\b", "$1 at home"},
            {"\\b(?:I am|I'm) not knowing\\b", "I don't know"},
            {"\\b(?:I am|I'm) knowing\\b", "I know"},
            {"\\b(he|she) is not knowing\\b", "$1 doesn't know"},
            {"\\b(?:I am|I'm) having (a |an |some )?(fever|cold|cough|headache|stomach ache|doubt|doubts|query|queries)\\b",
                    "I have $1$2"},
            {"\\b(he|she) is having (a |an |some )?(fever|cold|cough|headache|stomach ache|doubt|doubts|query|queries)\\b",
                    "$1 has $2$3"},
            {"\\bone of my (friend|brother|sister|colleague|cousin|relative|neighbour|neighbor)\\b", "one of my $1s"},
            {"\\b(come|comes|coming|came|go|goes|going|went|reach|reached|reaching|return|returned|returning) to home\\b", "$1 home"},
            {"\\b(reach|reached|reaching|reaches) to\\b", "$1"},
            {"\\b(tell|told|telling|tells|inform|informed|informing|ask|asked|call|called|contact|meet|met) to "
                    + "(him|her|them|me|us)\\b", "$1 $2"},
            {"\\bexplain (me|him|her|us|them)\\b", "explain to $1"},
            {"\\bsaid (me|him|her|them|us)\\b", "told $1"},
            {"\\b(I am|I'm) reached\\b", "I have reached"},
            {"\\b(to|at|from|in) office\\b", "$1 the office"},
            {"\\b(to|at|from|near|reach|reached|reaching) (temple|market|airport|gym|mall|railway station|bus stand|bus stop|"
                    + "station|bank(?! on\\b))\\b", "$1 the $2"},
            {"\\bhow much (it|this|that) costs\\b", "how much does $1 cost"},
            {"\\b(I|I'm|I am|he|she|he's|she's|he is|she is) (have|has|having) (fever|cold|cough|headache)\\b", "$1 $2 a $3"},
    };
    private static final Pattern[] GRAMMAR_PATTERNS = new Pattern[GRAMMAR.length];

    static {
        for (int i = 0; i < GRAMMAR.length; i++) GRAMMAR_PATTERNS[i] = Pattern.compile(GRAMMAR[i][0], Pattern.CASE_INSENSITIVE);
    }

    /** After "did", "can", "will", ...: the past form becomes the base form ("did you ate" -> "did you eat"). */
    private static final Pattern NEEDS_BASE = Pattern.compile(
            "\\b(did|didn't|did not|does|doesn't|does not|do|don't|do not|can|can't|cannot|could|couldn't|will|won't|"
                    + "would|wouldn't|should|shouldn't|must|might)( (?:I|you|he|she|it|we|they|not))? "
                    + "(went|came|ate|saw|told|gave|took|bought|got|reached|called|sent|wrote|spoke|made|brought|thought|"
                    + "knew|met|paid|said|kept|felt|forgot|completed|finished|started|received|checked|replied|informed|"
                    + "booked|asked|did|had)\\b", Pattern.CASE_INSENSITIVE);
    /** "I want to went" -> "I want to go". Only strong verbs: "to paid users", "to sent items" stay. */
    private static final Pattern TO_PAST = Pattern.compile(
            "\\b(to) (went|came|ate|saw|took|gave|wrote|spoke|bought|brought|did|told|forgot|knew)\\b", Pattern.CASE_INSENSITIVE);
    private static final Map<String, String> BASE = new LinkedHashMap<>();

    static {
        String[][] forms = {{"went", "go"}, {"came", "come"}, {"ate", "eat"}, {"saw", "see"}, {"told", "tell"},
                {"gave", "give"}, {"took", "take"}, {"bought", "buy"}, {"got", "get"}, {"reached", "reach"},
                {"called", "call"}, {"sent", "send"}, {"wrote", "write"}, {"spoke", "speak"}, {"made", "make"},
                {"brought", "bring"}, {"thought", "think"}, {"knew", "know"}, {"met", "meet"}, {"paid", "pay"},
                {"said", "say"}, {"kept", "keep"}, {"felt", "feel"}, {"forgot", "forget"}, {"completed", "complete"},
                {"finished", "finish"}, {"started", "start"}, {"received", "receive"}, {"checked", "check"},
                {"replied", "reply"}, {"informed", "inform"}, {"booked", "book"}, {"asked", "ask"}, {"did", "do"},
                {"had", "have"}};
        for (String[] f : forms) BASE.put(f[0], f[1]);
    }

    /** "I have came" -> "I have come". */
    private static final Pattern NEEDS_PARTICIPLE = Pattern.compile(
            "\\b(have|has|I've|we've|you've|they've|haven't|hasn't|hadn't|had (?:already|just|never))((?: (?:not|already|just|never|also))?) "
                    + "(came|went|ate|saw|did|gave|took|wrote|spoke|forgot|knew|drank|began|broke|chose|drove|fell|flew|"
                    + "grew|rode|rang|sang|swam|threw|woke|wore)\\b", Pattern.CASE_INSENSITIVE);
    private static final Map<String, String> PARTICIPLE = new LinkedHashMap<>();

    static {
        String[][] forms = {{"came", "come"}, {"went", "gone"}, {"ate", "eaten"}, {"saw", "seen"}, {"did", "done"},
                {"gave", "given"}, {"took", "taken"}, {"wrote", "written"}, {"spoke", "spoken"}, {"forgot", "forgotten"},
                {"knew", "known"}, {"drank", "drunk"}, {"began", "begun"}, {"broke", "broken"}, {"chose", "chosen"},
                {"drove", "driven"}, {"fell", "fallen"}, {"flew", "flown"}, {"grew", "grown"}, {"rode", "ridden"},
                {"rang", "rung"}, {"sang", "sung"}, {"swam", "swum"}, {"threw", "thrown"}, {"woke", "woken"},
                {"wore", "worn"}};
        for (String[] f : forms) PARTICIPLE.put(f[0], f[1]);
    }

    private static final Pattern ARTICLE = Pattern.compile("(?<![\\w'\\uE000-\\uF8FF-])(a|an|A|An) ([A-Za-z][\\w'-]*)");
    /** Words that never follow an article: "plan a or b", "vitamin a and c". */
    private static final Set<String> NOT_AFTER_ARTICLE = new HashSet<>(Arrays.asList("or", "and", "is", "in", "on", "at",
            "of", "if", "as", "it", "its", "up", "us", "are", "am", "was", "also", "all", "any", "every", "each", "only",
            "even", "ever", "ok", "okay", "to", "the", "a", "an", "be", "by", "so", "do", "no", "not", "too", "into"));

    private static final String[] DAYS_MONTHS = {"monday", "tuesday", "wednesday", "thursday", "friday", "saturday",
            "sunday", "january", "february", "april", "june", "july", "august", "september", "october", "november",
            "december", "english", "tamil", "hindi", "india", "indian", "diwali", "pongal", "christmas", "whatsapp",
            "google", "gmail"};
    private static final String[] PROPER = {"\\b(may|march)\\b(?=\\s+\\d)", "(?<=\\d\\s)(may|march)\\b"};
    private static final Set<String> ACRONYMS = new HashSet<>(Arrays.asList("otp", "atm", "upi", "emi", "pdf", "tv", "pnr",
            "gst", "kyc", "sms"));

    /** Fixes the slips in {@link #GRAMMAR} and past forms after helper verbs. English only. */
    static String fixGrammar(String text) {
        String t = text;
        for (int i = 0; i < GRAMMAR.length; i++) t = GRAMMAR_PATTERNS[i].matcher(t).replaceAll(GRAMMAR[i][1]);
        t = replaceForms(NEEDS_BASE, t, BASE, 3, true);
        t = replaceForms(TO_PAST, t, BASE, 2, false);
        t = replaceForms(NEEDS_PARTICIPLE, t, PARTICIPLE, 3, true);
        return t;
    }

    /** Replaces group {@code verb} by its form from {@code forms}, keeping group 1 (and 2 when {@code subject}). */
    private static String replaceForms(Pattern p, String t, Map<String, String> forms, int verb, boolean subject) {
        Matcher m = p.matcher(t);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String middle = subject && m.group(2) != null ? m.group(2) : "";
            String form = forms.get(m.group(verb).toLowerCase(Locale.ROOT));
            m.appendReplacement(out, Matcher.quoteReplacement(m.group(1) + middle + " " + form));
        }
        m.appendTail(out);
        return out.toString();
    }

    /** Grammar and punctuation clean-up. Tamil text only gets spacing and final punctuation. */
    public static String correct(String text) {
        return correct(text, (String[]) null);
    }

    /** Name words that are also everyday words: never capitalised from a contact name. */
    private static final Set<String> COMMON_WORDS = new HashSet<>(Arrays.asList("will", "may", "june", "rose", "joy",
            "hope", "grace", "faith", "bill", "mark", "pat", "sue", "art", "rich", "sunny", "rain", "star", "king",
            "summer", "honey", "baby", "dear", "home", "office", "mom", "dad", "amma", "appa", "the", "and", "you",
            "son", "sir", "bro", "work", "boss", "doctor", "wife", "husband", "brother", "sister", "friend"));

    /**
     * Like {@link #correct(String)}, also giving the spoken-lower-case {@code names} (the contact's
     * name, say) their capital: "tell ravi" -> "Tell Ravi". Everyday words ("will", "may") are skipped.
     */
    public static String correct(String text, String... names) {
        if (text == null) return "";
        String t = text.trim().replaceAll("\\s+", " ");
        if (t.isEmpty()) return t;
        if (t.matches(".*[\\u0B80-\\u0BFF].*")) {
            t = t.replaceAll("\\s+([,.!?])", "$1");
            return t.matches("(?s).*[.!?।]$") ? t : t + ".";
        }
        List<String> kept = new ArrayList<>();
        t = protect(t, kept);
        t = names(t, names);
        for (String[] p : SPOKEN_PUNCTUATION) t = t.replaceAll(p[0], p[1]);
        t = times(t);
        t = FILLER_PHRASE.matcher(t).replaceAll("");
        t = FILLER.matcher(t).replaceAll("");
        t = LEADING_FILLER.matcher(t.trim()).replaceAll("");
        t = TRAILING_FILLER.matcher(t).replaceAll("$1");
        t = shorthand(t.replaceAll("\\s+", " ").trim());
        t = removeRepeats(t);
        t = t.replaceAll("\\bi\\b", "I").replaceAll("\\bi'", "I'");
        t = fixGrammar(t);
        t = articles(t);
        t = MYSELF.matcher(t).replaceFirst("This is $1");
        t = greetingName(t);
        t = GREETING.matcher(t).replaceFirst("$1$2, ");
        t = TRAILING_COURTESY.matcher(t).replaceFirst("$1, $2$3");
        t = INTERJECTION.matcher(t).replaceFirst("$1, ");
        t = spacing(t);
        t = splitRunOns(t);
        t = sentences(t);
        t = capitalise(t);
        return restore(t, kept);
    }

    private static String names(String t, String[] names) {
        if (names == null) return t;
        for (String n : names) {
            if (n == null) continue;
            for (String word : n.trim().split("\\s+")) {
                String lower = word.toLowerCase(Locale.ROOT);
                if (word.length() < 3 || !word.matches("\\p{L}+") || COMMON_WORDS.contains(lower)) continue;
                String cap = Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
                t = Pattern.compile("(?<![\\w'])" + Pattern.quote(lower) + "(?![\\w'])").matcher(t)
                        .replaceAll(Matcher.quoteReplacement(cap));
            }
        }
        return t;
    }

    /** "hi priya can you" -> "Hi Priya, can you"; "hey bro what's up" keeps "bro" lower case. */
    private static String greetingName(String t) {
        Matcher m = GREETING_LOWER_NAME.matcher(t);
        if (!m.find()) return t;
        String word = m.group(2);
        String lower = word.toLowerCase(Locale.ROOT);
        if (NOT_A_NAME.contains(lower) && !LOWER_ADDRESS.contains(lower)) return t;
        String name = LOWER_ADDRESS.contains(lower) ? word : Character.toUpperCase(word.charAt(0)) + word.substring(1);
        return m.group(1) + " " + name + ", " + t.substring(m.end());
    }

    /** Swaps links, emails and dotted abbreviations for placeholders so no rule changes them. */
    private static String protect(String t, List<String> kept) {
        Matcher m = PROTECT.matcher(t);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String token = m.group();
            String trail = "";
            // "see amzn.in." : the last dot ends the sentence (but "etc." and "Dr." keep theirs).
            Matcher end = Pattern.compile("[.,!?;:)]+$").matcher(token);
            if (end.find() && !token.matches("(?i)(?:i\\.e\\.|e\\.g\\.|etc\\.|mr\\.|mrs\\.|ms\\.|dr\\.|st\\.)")) {
                trail = token.substring(end.start());
                token = token.substring(0, end.start());
            }
            if (kept.size() >= 0x1000) {
                m.appendReplacement(out, Matcher.quoteReplacement(m.group()));
                continue;
            }
            kept.add(token);
            m.appendReplacement(out, Matcher.quoteReplacement(placeholder(kept.size() - 1) + trail));
        }
        m.appendTail(out);
        return out.toString();
    }

    private static String placeholder(int i) {
        return "" + MARK + (char) (MARK_BASE + i);
    }

    private static String restore(String t, List<String> kept) {
        for (int i = 0; i < kept.size(); i++) t = t.replace(placeholder(i), kept.get(i));
        return t;
    }

    /** "5 pm", "5.30 p.m.", "7 30 am" -> "5 PM", "5:30 PM", "7:30 AM". */
    private static String times(String t) {
        t = DOT_TIME.matcher(t).replaceAll("$1 $2:$3");
        Matcher m = TIME.matcher(t);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            int hour = Integer.parseInt(m.group(1));
            String minutes = m.group(2) != null ? m.group(2) : m.group(3);
            boolean valid = hour >= 1 && hour <= 12 && (minutes == null || Integer.parseInt(minutes) < 60);
            String fixed = !valid ? m.group()
                    : hour + (minutes == null ? "" : ":" + minutes) + " " + m.group(4).toUpperCase(Locale.ROOT) + "M";
            m.appendReplacement(out, Matcher.quoteReplacement(fixed));
        }
        m.appendTail(out);
        return out.toString();
    }

    private static String shorthand(String t) {
        StringBuilder sb = new StringBuilder();
        for (String word : t.split(" ")) {
            String bare = word.replaceAll("[.,!?]+$", "");
            String trail = word.substring(bare.length());
            String replacement = SHORTHAND.get(bare.toLowerCase(Locale.ROOT));
            if (replacement == null) replacement = SHORTHAND_LOWER.get(bare);
            sb.append(sb.length() > 0 ? " " : "").append(replacement != null ? replacement + trail : word);
        }
        return sb.toString();
    }

    /** "the the", "I I I want": stutters go; numbers ("98 98") and real doubles ("had had") stay. */
    private static String removeRepeats(String t) {
        Matcher m = REPEATED_WORD.matcher(t);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            boolean keep = KEEP_DOUBLED.contains(m.group(1).toLowerCase(Locale.ROOT));
            m.appendReplacement(out, Matcher.quoteReplacement(keep ? m.group() : m.group(1)));
        }
        m.appendTail(out);
        return out.toString();
    }

    /** "a hour" -> "an hour", "an book" -> "a book", "a SMS" -> "an SMS", "a university" stays. */
    private static String articles(String t) {
        Matcher m = ARTICLE.matcher(t);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String article = m.group(1);
            String word = m.group(2);
            boolean capital = Character.isUpperCase(article.charAt(0));
            String before = t.substring(0, m.start()).trim();
            boolean sentenceStart = before.isEmpty() || before.matches("(?s).*[.!?]$");
            String fixed = m.group();
            if ((!capital || sentenceStart) && word.length() > 1 && !NOT_AFTER_ARTICLE.contains(word.toLowerCase(Locale.ROOT))) {
                String right = needsAn(word) ? "an" : "a";
                if (capital) right = Character.toUpperCase(right.charAt(0)) + right.substring(1);
                fixed = right + " " + word;
            }
            m.appendReplacement(out, Matcher.quoteReplacement(fixed));
        }
        m.appendTail(out);
        return out.toString();
    }

    static boolean needsAn(String word) {
        boolean acronym = ACRONYMS.contains(word) || word.length() >= 2 && word.length() <= 5 && word.matches("[A-Z]+");
        if (acronym) {
            word = word.toUpperCase(Locale.ROOT);
            return "AEFHILMNORSX".indexOf(word.charAt(0)) >= 0; // "an SMS", "an FIR", "a UPI"
        }
        String w = word.toLowerCase(Locale.ROOT);
        if (w.matches("(?:hour|honest|honou?r|heir).*")) return true;
        if (w.matches("(?:uni(?![nmd])|use|usu|uti|ute|ure|uro|ubi|uber|eu|ewe|once|one(?![a-z])|onetime).*")) return false;
        return "aeiou".indexOf(w.charAt(0)) >= 0;
    }

    /** Spaces around punctuation, and no doubled punctuation. */
    private static String spacing(String t) {
        return t.replaceAll("\\s+([,.!?;:])", "$1")
                .replaceAll(",+", ",")
                .replaceAll("([!?])[!?.]+", "$1")
                .replaceAll(",([.!?])", "$1")
                .replaceAll("(?<!\\.)\\.\\.(?!\\.)", ".")
                .replaceAll("^[,.;:\\s]+", "")
                .replaceAll("([,.!?;:])(?=[A-Za-z])", "$1 ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    /** A new "I ..." clause in unpunctuated speech: "what you are doing tonight I am coming late". */
    private static final Pattern RUN_ON = Pattern.compile(
            "\\b([\\p{L}\\d']+) (?=(?:I am|I'm|I will|I'll|I was|I have|I've|I can|I can't|I need|I want|I just|I think|let me)\\b)");
    /** Words that join the next clause on, so no new sentence starts after them. */
    private static final Set<String> JOINERS = new HashSet<>(Arrays.asList("and", "but", "or", "so", "because", "cause", "if",
            "when", "that", "as", "then", "since", "while", "until", "till", "where", "think", "said", "know", "hope", "feel",
            "guess", "sure", "say", "tell", "told", "what", "how", "why", "which", "who", "though", "although", "unless",
            "before", "after", "once", "whether", "than", "like", "mean", "means", "wish", "afraid", "glad", "sorry"));

    /**
     * Splits speech that has no punctuation into sentences before a new "I am / I'll / let me"
     * clause, when at least three words came before it in the same sentence and the word before it
     * doesn't join the clauses ("I think I am late" stays one sentence).
     */
    static String splitRunOns(String t) {
        Matcher m = RUN_ON.matcher(t);
        StringBuilder out = new StringBuilder();
        int last = 0;
        while (m.find()) {
            int space = m.end(1); // Android's regex engine has no unbounded look-behind, so the word is matched
            String before = t.substring(0, space);
            int start = Math.max(Math.max(before.lastIndexOf('.'), before.lastIndexOf('?')),
                    Math.max(before.lastIndexOf('!'), before.lastIndexOf(',')));
            String clause = before.substring(start + 1).trim();
            String prev = m.group(1).toLowerCase(Locale.ROOT);
            if (words(clause) < 3 || JOINERS.contains(prev)) continue;
            out.append(t, last, space).append(". ");
            last = m.end();
        }
        return out.append(t.substring(last)).toString();
    }

    /** Question marks, question word order, and the "na" tag, one sentence at a time. */
    private static String sentences(String t) {
        StringBuilder out = new StringBuilder();
        for (String s : t.split("(?<=[.!?])\\s+")) {
            if (s.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(sentence(s));
        }
        return out.toString();
    }

    private static String sentence(String s) {
        Matcher end = Pattern.compile("[.!?]+$").matcher(s);
        String punct = end.find() ? s.substring(end.start()) : "";
        String body = s.substring(0, s.length() - punct.length()).trim();
        if (body.isEmpty()) return s;
        boolean question = false;
        Matcher na = TAG_NA.matcher(body);
        boolean tagNa = na.find();
        if (tagNa) body = body.substring(0, na.start()).trim();
        String lead = "";
        Matcher l = LEAD.matcher(body);
        if (l.matches()) {
            lead = l.group(1);
            body = l.group(2);
        }
        Matcher inv = WH_NOT_INVERTED.matcher(body);
        if (inv.matches() && invertible(inv)) {
            String subject = inv.group(2).toLowerCase(Locale.ROOT);
            body = inv.group(1) + " " + inv.group(3) + " " + subject + inv.group(4);
            question = true;
        } else {
            Matcher bare = WH_NO_HELPER.matcher(body);
            if (bare.matches() && noHelperQuestion(bare.group(4))) {
                String subject = bare.group(2).toLowerCase(Locale.ROOT);
                boolean third = subject.equals("he") || subject.equals("she");
                String verb = bare.group(3).toLowerCase(Locale.ROOT);
                body = bare.group(1) + (third ? " does " : " do ") + subject + " " + verb + bare.group(4);
                question = true;
            } else if (SHORT_QUESTION.matcher(body).matches()) {
                question = true;
            }
        }
        boolean strong = question || QUESTION_AUX_START.matcher(body).find() || QUESTION_AUX_NAME.matcher(body).find()
                || QUESTION_WH_START.matcher(body).find();
        body = lead + body;
        question = strong || QUESTION_TAG.matcher(body).find();
        if (tagNa && !question) {
            if (body.matches("(?i)^(?:you|you'll|you're|you've)\\b.*") || body.matches("(?i).*\\byou (?:will|are|can|have|know|said|told)\\b.*")) {
                body = body + ", right";
                question = true;
            } else if (NA_CHECK.matcher(body).matches()) {
                body = body + ", right";
                question = true;
            } else {
                Matcher coming = COMING_LATER.matcher(body);
                if (coming.matches()) body = "I'll come " + coming.group(1) + coming.group(2);
            }
        }
        if (punct.isEmpty()) {
            punct = question ? "?" : ".";
        } else if (punct.equals(".") && strong && words(body) >= 3) {
            punct = "?"; // "are you coming." from a recogniser that adds full stops
        }
        return body + punct;
    }

    /** "what you want" is a question; "what you want is fine" and "how you do it, ..." are not. */
    private static boolean noHelperQuestion(String rest) {
        return !rest.contains(",") && !rest.matches("(?i).*\\b(is|was|are|were|will|would|should|can|could|must)\\b.*")
                && words(rest) <= 4;
    }

    /** "when you will come" is a question; "when you are free, call me" is not. */
    private static boolean invertible(Matcher inv) {
        String wh = inv.group(1).toLowerCase(Locale.ROOT);
        String verb = inv.group(3).toLowerCase(Locale.ROOT);
        String rest = inv.group(4);
        if (rest.contains(",") || rest.matches("(?i).*\\b(is|was)\\b.*") || words(rest) > 6) return false;
        if (wh.equals("when")) return verb.matches("will|would|did|didn't|won't");
        return true;
    }

    /** Capital letters: sentence starts, days, months, a few names and acronyms. Never lowers anything. */
    private static String capitalise(String t) {
        StringBuilder cap = new StringBuilder(t);
        boolean start = true;
        for (int i = 0; i < cap.length(); i++) {
            char c = cap.charAt(i);
            if (start && Character.isLetter(c)) {
                cap.setCharAt(i, Character.toUpperCase(c));
                start = false;
            } else if (c == '.' || c == '!' || c == '?') {
                // "1.5" and "Dr." are not sentence ends.
                boolean decimal = c == '.' && i + 1 < cap.length() && Character.isDigit(cap.charAt(i + 1));
                if (!decimal) start = true;
            } else if (Character.isLetterOrDigit(c) || (c >= MARK && c <= '')) {
                start = false;
            }
        }
        String out = cap.toString();
        for (String w : DAYS_MONTHS) {
            out = Pattern.compile("\\b" + w + "\\b").matcher(out).replaceAll(Character.toUpperCase(w.charAt(0)) + w.substring(1));
        }
        out = out.replace("Whatsapp", "WhatsApp");
        for (String p : PROPER) {
            Matcher m = Pattern.compile(p).matcher(out);
            StringBuffer sb = new StringBuffer();
            while (m.find()) m.appendReplacement(sb, Character.toUpperCase(m.group(1).charAt(0)) + m.group(1).substring(1));
            m.appendTail(sb);
            out = sb.toString();
        }
        for (String a : ACRONYMS) {
            out = Pattern.compile("\\b" + a + "\\b").matcher(out).replaceAll(a.toUpperCase(Locale.ROOT));
        }
        return out;
    }

    private static int words(String s) {
        String t = s.trim();
        return t.isEmpty() ? 0 : t.split("\\s+").length;
    }

    /**
     * The user's own words, only tidied for sending: first letter capital, "i" -> "I", and a final
     * full stop or question mark. No word is changed.
     */
    public static String tidy(String text) {
        if (text == null) return "";
        String t = text.trim().replaceAll("\\s+", " ");
        if (t.isEmpty()) return t;
        if (!t.matches(".*[\\u0B80-\\u0BFF].*")) {
            t = t.replaceAll("(?<![\\w'@./-])i(?![\\w@./-])", "I").replaceAll("(?<![\\w'@./-])i'", "I'");
            t = Character.toUpperCase(t.charAt(0)) + t.substring(1);
            if (!t.matches("(?s).*[.!?]$")) {
                t += QUESTION_AUX_START.matcher(t).find() || QUESTION_WH_START.matcher(t).find() ? "?" : ".";
            }
            return t;
        }
        return t.matches("(?s).*[.!?।]$") ? t : t + ".";
    }

    /** A more formal version: "send me the file" -> "Could you please send me the file?" */
    public static String polite(String text) {
        String t = correct(text);
        if (t.isEmpty()) return t;
        if (t.matches(".*[\\u0B80-\\u0BFF].*")) {
            // Tamil: add the respectful "-ங்க" request form when the message ends in a bare command.
            return t.replaceAll("(அனுப்பு|சொல்லு|வா|பண்ணு|கொடு|எடு|பாரு)\\.$", "$1ங்க.");
        }
        String body = t.replaceAll("[.!?]$", "");
        String lower = body.toLowerCase(Locale.ROOT);
        if (lower.startsWith("please ")) {
            body = body.substring(7);
            lower = lower.substring(7);
        }
        if (lower.matches("^(can|will|would) you (please )?.*")) {
            String rest = body.replaceFirst("(?i)^(can|will|would) you (please )?", "");
            return "Could you please " + rest + "?";
        }
        if (lower.matches("^(send|give|call|tell|share|check|bring|come|reply|let (?:me|him|her|them)|help|forward|update|"
                + "book|pick|buy|get|wait|remind|text|message|confirm|inform)\\b.*")) {
            return "Could you please " + Character.toLowerCase(body.charAt(0)) + body.substring(1) + "?";
        }
        if (lower.matches("^(i want|i need)\\b.*")) {
            return "I would like" + body.substring(6) + ".";
        }
        if (lower.matches("^(thanks|thank you)\\b.*")) {
            return "Thank you very much" + body.replaceFirst("(?i)^(thanks|thank you)( (very|so) much)?", "") + ".";
        }
        if (lower.matches("^(okay|ok|yes|sure)$")) return "Sure, that works for me.";
        // An update about yourself ("I will reach by 7"): a courteous lead-in.
        if (lower.matches("^(i will|i'll|i am|i'm|i have|i've|we will|we'll|we are|i can't|i cannot|i won't|i may|i might|i need)\\b.*")) {
            String first = body.matches("^I\\b.*") ? body : Character.toLowerCase(body.charAt(0)) + body.substring(1);
            return "Just to let you know, " + first + t.substring(t.length() - 1);
        }
        return t;
    }

    /** Contractions, never at the end of a clause ("Yes, I am." stays). Negatives first: "I will not" -> "I won't". */
    private static final String[][] CONTRACTIONS = {
            {"\\bcannot\\b", "can't"}, {"\\bwill not\\b", "won't"},
            {"\\b(is|are|was|were|do|does|did|have|has|had|would|should|could) not\\b", "$1n't"},
            {"\\bI am(?=\\s+\\w)", "I'm"}, {"\\bI will(?=\\s+\\w)", "I'll"},
            {"\\bI have(?=\\s+(?:been|got|done|seen|sent|reached|finished|told|called|already|just|never|left|come|gone|eaten)\\b)", "I've"},
            {"\\b(we|you|they|he|she) will(?=\\s+\\w)", "$1'll"}, {"\\b(we|you|they) are(?=\\s+\\w)", "$1're"},
            {"\\b(he|she|it|that|there|what|where|who|how) is(?=\\s+\\w)", "$1's"}, {"\\blet us\\b", "let's"},
    };
    private static final Pattern[] CONTRACTION_PATTERNS = new Pattern[CONTRACTIONS.length];

    static {
        for (int i = 0; i < CONTRACTIONS.length; i++) {
            CONTRACTION_PATTERNS[i] = Pattern.compile(CONTRACTIONS[i][0], Pattern.CASE_INSENSITIVE);
        }
    }

    /** A friendlier version for chats. */
    public static String casual(String text) {
        String t = correct(text);
        if (t.matches(".*[\\u0B80-\\u0BFF].*")) return t;
        t = t.replaceAll("^Just to let you know, (\\w)", "$1")
                .replaceAll("(?i)^could you please ", "Can you ")
                .replaceAll("(?i)\\bI would like to\\b", "I'd like to")
                .replaceAll("(?i)\\bthank you very much\\b", "Thanks a lot");
        for (int i = 0; i < CONTRACTIONS.length; i++) {
            Matcher m = CONTRACTION_PATTERNS[i].matcher(t);
            StringBuffer sb = new StringBuffer();
            while (m.find()) {
                String rep = CONTRACTIONS[i][1];
                for (int g = 1; g <= m.groupCount(); g++) rep = rep.replace("$" + g, m.group(g));
                m.appendReplacement(sb, Matcher.quoteReplacement(keepCase(m.group(), rep)));
            }
            m.appendTail(sb);
            t = sb.toString();
        }
        return t.isEmpty() ? t : Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }

    private static String keepCase(String original, String replacement) {
        if (replacement.isEmpty()) return replacement;
        if (Character.isUpperCase(original.charAt(0))) {
            return Character.toUpperCase(replacement.charAt(0)) + replacement.substring(1);
        }
        return replacement;
    }
}
