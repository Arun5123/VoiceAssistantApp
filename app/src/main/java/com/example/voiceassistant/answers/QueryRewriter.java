package com.example.voiceassistant.answers;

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
 * Makes loosely spoken English usable: {@link #clean} strips what people say around a request
 * ("um, could you please call Ravi for me" -> "call ravi"), and {@link #complete} turns short
 * fragments into a full question ("modi age" -> "How old is modi?", "and kerala" after a question
 * about Tamil Nadu -> the same question about Kerala). It only restructures the user's own words;
 * it never adds facts.
 */
public final class QueryRewriter {
    private QueryRewriter() {}

    // ------------------------------------------------------------------ clean

    private static final String WAKE = "(?:(?:hey|hi|hello|ok|okay)\\s+)?(?:jarvis|jervis|jarves)(?:'s)?";
    /** How the user addresses the assistant: never a request on its own ("ok sir" stays an acknowledgement). */
    private static final String ADDRESS = "(?:sir|madam|boss|bro|da|jarvis|jervis)";
    private static final Pattern ADDRESS_ONLY = Pattern.compile("^" + ADDRESS + "$");
    /** Said before a request. Each alternative needs at least one more word after it. */
    private static final Pattern LEADING = Pattern.compile("^(?:" + WAKE
            + "|(?:hey|hi|ok|okay) google"
            + "|you know|okay so|ok so|so|alright|all right|actually|excuse me|okay|ok"
            // "sir, modi age", "yeah what is the time": only before a request of two or more words,
            // so "hey buddy" stays a greeting.
            + "|(?:sir|madam|bro|boss|yeah|yes|hey)(?=\\s+\\S+\\s+\\S)"
            + "|well(?!\\s+(?:done|said|known|being|then)\\b)"
            + "|would you mind(?: please)?|are you able to|is it possible to know(?: about)?|is it possible to"
            + "|(?:can|could|would|will) you(?: please| kindly| just)?(?: be able to)?"
            + "|i(?: want| need| would like|'d like) you to|i wanted you to"
            + "|i(?: want| wanna| need| would like|'d like) to know(?: about)?|(?:can|may) i know(?: about)?"
            + "|let me know(?: about)?|do you know(?: about)?"
            + "|tell me(?=\\s+(?:what|who|whom|whose|which|when|where|why|how)\\b)"
            + "|please|kindly|pls|plz)\\s+(?=\\S)");
    private static final Pattern TRAILING = Pattern.compile("\\s+(?:please|pls|plz|" + ADDRESS + "|" + WAKE
            + "|if you can|if possible|if you don't mind|if you dont mind|you know)$");
    private static final Pattern TRAILING_FOR_ME = Pattern.compile("\\s+for me$");
    private static final Pattern FILLERS = Pattern.compile("(?<![\\p{L}'])(?:u+m+|u+h+m*|h+m+|e+r+m*|a+h+)(?![\\p{L}'])");
    /**
     * Words people stutter on ("can you can you", "what is the the time"). Names repeat for real
     * ("raja raja chola", "sri sri ravi shankar", "bora bora"), so other words are never collapsed.
     */
    private static final String STUTTER_WORD = "(?:the|a|an|i|to|is|it|in|on|of|for|and|or|my|me|we|you|can|could|would|"
            + "will|please|what|what's|who|where|when|why|how|do|does|did|are|was|this|that|so|like|just|tell|set|open|"
            + "call|play|show|turn|send|give|um|uh|ok|okay)";
    private static final Pattern REPEATED_PAIR = Pattern.compile(
            "\\b(" + STUTTER_WORD + " " + STUTTER_WORD + ")(?: \\1\\b)+");
    private static final Pattern REPEATED_WORD = Pattern.compile("\\b(" + STUTTER_WORD + ")(?: \\1\\b)+");
    /** "2,000" -> "2000" and "1,50,000" -> "150000": thousands separators are not pauses. */
    private static final Pattern DIGIT_COMMA = Pattern.compile("(?<=\\d),(?=\\d)");
    /**
     * Words after these are dictated (a message, a note, a reminder): they are kept exactly as
     * spoken, so only the request in front of them is cleaned.
     */
    private static final Pattern DICTATION = Pattern.compile("\\b(?:message|messages|msg|sms|text|whatsapp|telegram|signal|"
            + "send|reply|email|mail|note down|take a note|make a note|write down|note that|remember that|add a note|"
            + "save a note|remind me|reminder)\\b");
    /** "would you mind calling ravi" -> "call ravi". */
    private static final Map<String, String> GERUNDS = new LinkedHashMap<>();

    static {
        String[][] pairs = {{"calling", "call"}, {"opening", "open"}, {"setting", "set"}, {"sending", "send"},
                {"telling", "tell"}, {"checking", "check"}, {"reading", "read"}, {"playing", "play"},
                {"turning", "turn"}, {"making", "make"}, {"taking", "take"}, {"searching", "search"},
                {"finding", "find"}, {"giving", "give"}, {"reminding", "remind"}, {"starting", "start"},
                {"stopping", "stop"}, {"showing", "show"}, {"switching", "switch"}, {"explaining", "explain"},
                {"looking", "look"}, {"noting", "note"}, {"speaking", "speak"}, {"repeating", "repeat"}};
        for (String[] p : pairs) GERUNDS.put(p[0], p[1]);
    }

    /**
     * Strips wake words, fillers ("um", "you know"), politeness ("could you please", "I want to
     * know", trailing "please"/"for me") and stuttered repeats, so the request itself routes.
     * Never returns an empty string: input that is only filler comes back unchanged.
     */
    public static String clean(String command) {
        if (command == null) return "";
        String s = DIGIT_COMMA.matcher(command.toLowerCase(Locale.ROOT)).replaceAll("")
                .replaceAll("[,!;…]+", " ").replaceAll("\\s+", " ").trim();
        if (s.isEmpty() || TextScript.isTamil(s)) return command.trim();
        String head = s;
        String tail = "";
        Matcher d = DICTATION.matcher(s);
        if (d.find()) {
            head = s.substring(0, d.end());
            tail = s.substring(d.end());
        }
        String h = REPEATED_WORD.matcher(REPEATED_PAIR.matcher(head).replaceAll("$1")).replaceAll("$1");
        for (int i = 0; i < 8; i++) {
            String before = h;
            h = FILLERS.matcher(h).replaceAll(" ").replaceAll("\\s+", " ").trim();
            Matcher lead = LEADING.matcher(h);
            if (lead.find()) {
                String rest = h.substring(lead.end());
                if (lead.group().startsWith("would you mind")) rest = baseVerb(rest);
                // "ok sir", "alright jarvis": an acknowledgement, not a request about "sir".
                if (!ADDRESS_ONLY.matcher(rest).matches()) h = rest;
            }
            if (tail.isEmpty()) {
                h = TRAILING.matcher(h).replaceFirst("");
                if (!isQuestionShaped(h)) h = TRAILING_FOR_ME.matcher(h).replaceFirst("");
            }
            if (h.equals(before)) break;
        }
        String out = (h + tail).replaceAll("\\s+", " ").trim();
        return out.isEmpty() ? s : out;
    }

    private static final Pattern LEADING_WAKE = Pattern.compile("^" + WAKE + "\\s+(?=\\S)");

    /**
     * Light cleaning for an answer to a question the assistant asked ("What's the message?"):
     * only fillers and a leading wake word go, so dictated words stay exactly as spoken.
     */
    public static String cleanReply(String reply) {
        if (reply == null) return "";
        String s = reply.trim();
        if (s.isEmpty() || TextScript.isTamil(s)) return s;
        String out = LEADING_WAKE.matcher(FILLERS.matcher(s).replaceAll(" ").replaceAll("\\s+", " ").trim()).replaceFirst("");
        return out.isEmpty() ? s : out;
    }

    private static String baseVerb(String rest) {
        int space = rest.indexOf(' ');
        String first = space < 0 ? rest : rest.substring(0, space);
        String base = GERUNDS.get(first);
        return base == null ? rest : base + (space < 0 ? "" : rest.substring(space));
    }

    private static final Pattern ONLY_FILLER = Pattern.compile("^(?:(?:" + WAKE
            + "|u+m+|u+h+m*|h+m+|e+r+m*|a+h+|you know|so|well|please|okay so|ok so)\\s*)+$");

    /** "um", "hmm, you know", "jarvis please": nothing was actually asked. */
    public static boolean isOnlyFiller(String command) {
        if (command == null) return true;
        String s = command.toLowerCase(Locale.ROOT).replaceAll("[\\p{Punct}&&[^']]", " ").replaceAll("\\s+", " ").trim();
        return s.isEmpty() || ONLY_FILLER.matcher(s).matches();
    }

    // ------------------------------------------------------------------ complete

    private static final Pattern QUESTION_SHAPE = Pattern.compile(
            "^(?:what|what's|whats|who|who's|whos|whom|whose|which|when|where|why|how|is|are|am|was|were|do|does|did|"
                    + "can|could|should|would|will|shall|may|might|has|have|had|tell|explain|define|describe|give|show|"
                    + "list|name|find|search|say)\\b");
    private static final Pattern ELLIPSIS = Pattern.compile(
            "^(?:and what about|and how about|what about|how about|and for|and in|and of|what of|and)\\s+(.+)$");
    private static final Pattern TIME_WORD = Pattern.compile(
            "^(?:today|tomorrow|yesterday|tonight|now|right now|this week|next week|the weekend|this weekend)$");
    private static final Pattern TIME_WORDS_IN = Pattern.compile(
            "\\s*\\b(?:today|tomorrow|yesterday|tonight|right now|now|this week|next week|this weekend|the weekend)\\b");
    private static final Pattern DEFINE = Pattern.compile(
            "^(?:explain|define|describe)(?: to me)?(?: about| the meaning of| the term| the word| what is meant by)? (.+)$");
    private static final Pattern MEANING_OF = Pattern.compile(
            "^(?:(?:what is|what's|whats|tell me) )?(?:the )?(?:meaning|definition) of (?:the word |the term )?(.+)$");
    private static final Pattern X_MEANING = Pattern.compile("^(.+?) (?:meaning|definition)$");
    private static final Pattern WHAT_DOES_MEAN = Pattern.compile("^what does (.+) mean$");
    private static final Pattern WINNER = Pattern.compile(
            "^(?:the )?(?:latest |last |recent |current )?(.+?) (winner|winners|champion|champions|won|winning team)$");
    private static final Pattern WINNER_OF = Pattern.compile(
            "^(?:the )?(?:latest |last |recent |current )?(winner|winners|champion|champions) of (?:the )?(?:latest |last )?(.+)$");
    /**
     * Things that are won ("ipl winner": who won the latest IPL). A champion of anything else holds
     * a title ("chess champion": who is the current chess champion).
     */
    private static final Pattern EVENT = Pattern.compile("\\b(?:cup|league|ipl|wpl|isl|pkl|open|election|elections|poll|polls|"
            + "bypoll|tournament|final|finals|trophy|series|championship|championships|olympics|games|award|awards|prix|"
            + "slam|match|race|contest|season|bigg boss|oscar|oscars|grammy|grammys|nobel|prize|wimbledon|ranji|durand|"
            + "toss|derby|pageant|miss world|miss universe|test|odi|t20)\\b|\\b(?:19|20)\\d\\d\\b");
    private static final Pattern SCORE = Pattern.compile("^(?:the )?(?:latest |live |current )?(.+?) (?:live score|score|scores|scorecard)$");
    private static final Pattern RESULT = Pattern.compile("^(?:the )?(?:latest )?(.+?) (?:result|results)$");
    private static final Pattern PRICE_OF = Pattern.compile(
            "^(?:the )?(?:current |latest )?(?:price|cost|rate) of (.+?)(?: (?:in|at) (.+))?$");
    private static final Pattern X_PRICE = Pattern.compile(
            "^(?:the )?(?:current |latest )?(.+?) (price|prices|cost|rate)(?: (?:in|at))?(?: (.+))?$");
    private static final Pattern RATE_ITEMS = Pattern.compile("^(?:gold|silver|petrol|diesel|lpg|cylinder|gas|cng|onion|tomato)\\b.*");
    private static final Pattern YEAR = Pattern.compile("\\b(?:19|20)\\d\\d\\b");
    private static final Pattern YEAR_ONLY = Pattern.compile("^(?:in )?((?:19|20)\\d\\d)$");
    private static final Pattern DIGIT = Pattern.compile("\\d");
    private static final Pattern JOINER = Pattern.compile("^(?:and|also|so|but|then|and also) (.+)$");
    /** "modi's age" -> "modi age" (ML Kit translates "மோடியின் வயது" with a possessive). */
    private static final Pattern POSSESSIVE = Pattern.compile(
            "\\b(?!(?:it|that|there|here|he|she|what|who|where|how|when|why|let)'s\\b)([a-z]+)'s\\b");
    /** "ipl who won", "tamil nadu cm who", "sky blue why": the question word last, as in Tamil word order. */
    private static final Pattern TRAILING_WH = Pattern.compile(
            "^(.+?) (who won|who is|who|what is|what|when is|when|where is|where|why)$");
    private static final Pattern WH_WORD = Pattern.compile("\\b(?:who|whom|what|when|where|why|which|how)\\b");

    // Attributes Wikidata has no simple answer for: the fragment becomes a question, so the
    // answer is a ranked sentence about that attribute rather than the subject's introduction.
    /** Roles a person holds: "isro chairman" -> "Who is the chairman of ISRO?". */
    private static final String ROLE = "(?:(?:deputy )?(?:(?:finance|home|education|health|defence|defense|foreign|external affairs|"
            + "railway|railways|law|sports|agriculture|deputy|cabinet|transport|revenue|industries|power|electricity|food|"
            + "forest|tourism|union|chief|prime|general|press) )?(?:minister|secretary)|lieutenant governor|governor|chairman|"
            + "chairperson|chief justice|opposition leader|leader|vice captain|captain|head coach|coach|owner|speaker|"
            + "vice chancellor|chancellor|principal|collector|commissioner|dgp|managing director|md|chief|head)";
    /** One fact about a thing: "india gdp" -> "What is the GDP of india?". */
    private static final String THING = "(?:gdp|net worth|salary|income|budget|literacy rate|pincode|pin code|full form|"
            + "syllabus|eligibility|fees|fee|timings|timing|time table|timetable|schedule|motto|nickname|ranking|rank|"
            + "national animal|national bird|national flower|national sport|state animal|state bird)";
    /** Several facts: "turmeric benefits" -> "What are the benefits of turmeric?". */
    private static final String PLURAL = "(?:symptoms|health benefits|benefits|uses|side effects|causes|types|features|"
            + "advantages|disadvantages|rules|ingredients|treatment|home remedies|remedies)";
    private static final Pattern X_ROLE = Pattern.compile("^(.+?) (" + ROLE + ")$");
    private static final Pattern ROLE_OF = Pattern.compile("^(" + ROLE + ") of (?:the )?(.+)$");
    private static final Pattern X_THING = Pattern.compile("^(.+?) (" + THING + ")$");
    private static final Pattern THING_OF = Pattern.compile("^(" + THING + ") of (?:the )?(.+)$");
    private static final Pattern X_PLURAL = Pattern.compile("^(.+?) (" + PLURAL + ")$");
    private static final Pattern PLURAL_OF = Pattern.compile("^(" + PLURAL + ") of (?:the )?(.+)$");
    private static final Pattern X_DATE = Pattern.compile("^(.+?) ((?:[a-z]+ )?date)$");
    private static final Pattern DATE_OF = Pattern.compile("^((?:[a-z]+ )?date) of (?:the )?(.+)$");
    private static final Pattern X_DISTANCE = Pattern.compile("^(.+?) distance(?: (?:from |to |between )?(.+))?$");
    private static final Pattern ATTRIBUTE_ONLY = Pattern.compile(
            "^(?:" + ROLE + "|" + THING + "|" + PLURAL
                    + "|(?:(?:release|exam|election|result|results|launch|start|end|due|last|joining) )?date|distance)$");
    private static final String ATTRIBUTE = "(?:" + ROLE + "|" + THING + "|" + PLURAL
            + "|date|distance|champion|champions|winner|recipe|price|cost)";
    /** "chairman of isro", "the current chess champion": an attribute is asked, not the subject itself. */
    private static final Pattern ATTRIBUTE_ASKED = Pattern.compile(
            "\\b" + ATTRIBUTE + " (?:of|from|to|between)\\b|\\b" + ATTRIBUTE + "[?.]?$");

    private static final Set<String> ACRONYMS = words("ipl icc fifa uefa nba nfl wpl isl pkl odi t20 bjp dmk aiadmk admk "
            + "isro nasa ceo usa uk uae rbi sbi tcs gst ai tnpsc upsc neet jee cbse bcci gdp dgp md");
    private static final Set<String> VERBS = words("am is are was were be been being do does did done doing have has had having "
            + "can could will would shall should may might must eat eats ate eaten drink drinks drank go goes went gone make "
            + "makes made get gets got take takes took taken give gives gave given say says said see sees saw seen know knows "
            + "knew think thinks thought want wants wanted need needs needed like likes liked love loves loved hate play plays "
            + "played win wins lose loses lost work works worked run runs ran die dies died happen happens happened mean means "
            + "meant cause causes caused become becomes became grow grows grew use uses used call calls called open opens close "
            + "closes send sends set sets turn turns tell tells told show shows find finds found help helps start starts stop "
            + "stops buy buys bought sell sells sold pay pays paid come comes came leave leaves left feel feels felt hear hears "
            + "heard speak speaks spoke talk talks talked sing sings sang read reads write writes wrote written look looks "
            + "looked keep keeps kept let lets put puts try tries tried bring brings brought begin begins began move moves "
            + "moved stay stays sleep sleeps slept fly flies flew swim swims cook cooks learn learns explain describe define "
            + "search check remind wake hold holds repeat listen");
    private static final Set<String> PRONOUNS = words("i me my mine you your yours we us our he him his she her they them "
            + "their it its this that these those");
    /** Replies and small talk, not topics: "okay", "good morning", "yes please", "one". */
    private static final Set<String> NOT_A_TOPIC = words("yes no yeah yep nope ok okay fine alright cool nice great good super "
            + "wow sure right correct wrong nothing thanks thank please bye hi hello hey sorry oh one two three four five six "
            + "seven eight nine ten first second third next previous morning afternoon evening night very much so sir");
    private static final Set<String> NOT_FIRST = words("in on at to for from with by and or but so because if not of about");
    /** Searches, not topics: "best mobile under 20000", "next holiday", "corona cases". */
    private static final Set<String> SEARCH_FIRST = words("best top next nearest cheapest latest upcoming list");
    private static final Set<String> SEARCH_LAST = words("cases count list near nearby today tomorrow");
    /** Subjects that are not a place (or person), so "what about cricket" is not "the weather in cricket". */
    private static final Set<String> TOPIC_WORDS = words("cricket football hockey tennis kabaddi chess badminton sports sport "
            + "movie movies cinema film films song songs music politics business technology tech stock stocks market share "
            + "shares economy jobs job education health science history weather news time date jokes joke");
    private static final Set<String> ENTITY_BLOCK = words("and also former deputy first next new ex youngest oldest vice average minimum "
            + "maximum digital crypto virtual happy film movie music managing creative executive casting art i me my your our "
            + "his her their its you we us this that these those");
    private static final Set<String> CAPITAL_BLOCK = words("market markets gain gains letter letters punishment one city "
            + "expenditure goods account investment structure budget asset assets");
    private static final Set<String> AGE_BLOCK = words("ice stone bronze iron middle golden space dark information digital "
            + "old retirement voting legal drinking marriage marriageable teen teenage gilded jazz atomic nuclear machine "
            + "internet");
    private static final Pattern UNIT_CONTEXT = Pattern.compile(
            "\\d|\\b(?:height|tall|long|length|width|wide|size|inch|inches|feet|foot|ft|meter|metre|meters|metres|mm|km|kg|convert)\\b");

    private static Set<String> words(String s) {
        return new HashSet<>(Arrays.asList(s.split(" ")));
    }

    /**
     * Turns a short or fragmentary request into a complete English question. Full questions come
     * back unchanged (apart from spelled-out "cm"/"pm"/"tn" in "who" questions).
     *
     * @param lastQuestion the last question that was answered, for "and kerala?" follow-ups
     * @param lastEntity   its main subject as worded in lastQuestion ("tamil nadu")
     */
    public static String complete(String question, String lastQuestion, String lastEntity) {
        if (question == null) return "";
        String raw = question.trim();
        if (raw.isEmpty() || TextScript.isTamil(raw)) return raw;
        boolean asked = raw.endsWith("?");
        String q = tidy(raw);
        if (q.isEmpty()) return raw;

        FollowUp followUp = ellipsis(q, asked, lastQuestion, lastEntity);
        if (followUp != null) return followUp.question;
        // "and who is the president" / "also what is X": the question itself.
        Matcher joined = JOINER.matcher(q);
        if (joined.matches() && isQuestionShaped(joined.group(1))) {
            q = joined.group(1);
            raw = q;
        }
        String reordered = questionWordLast(q);
        if (reordered != null) return reordered;
        if (isStructured(q)) return raw;
        String definition = definition(q);
        if (definition != null) return definition;
        String timely = timeSensitive(q);
        if (timely != null) return timely;

        if (!isQuestionShaped(q)) {
            String full = fragment(q);
            return full != null ? full : raw;
        }
        // "who is tn cm" -> "who is tamil nadu chief minister"
        String expanded = expandAbbreviations(q);
        if (q.startsWith("who") && !expanded.equals(q)) return expanded;
        return raw;
    }

    /**
     * The previous question asked about a new subject ("and kerala" after "Who is the chief
     * minister of tamil nadu?"), or null when the request is not such a follow-up. Answers to it
     * need more care: a weather "place not found" means the guess was wrong.
     */
    public static String followUp(String question, String lastQuestion, String lastEntity) {
        if (question == null || lastQuestion == null) return null;
        String raw = question.trim();
        if (raw.isEmpty() || TextScript.isTamil(raw)) return null;
        FollowUp f = ellipsis(tidy(raw), raw.endsWith("?"), lastQuestion, lastEntity);
        return f != null && f.substituted ? f.question : null;
    }

    /** Questions about an attribute ("chairman of isro", "date of diwali"), not about the subject itself. */
    public static boolean asksForAttribute(String question) {
        return question != null && ATTRIBUTE_ASKED.matcher(question.toLowerCase(Locale.ROOT).trim()).find();
    }

    /** Weather, news, currency and maths are understood from fragments already. */
    private static boolean isStructured(String q) {
        return QueryParsers.isWeatherQuestion(q) || QueryParsers.isNewsRequest(q) || QueryParsers.parseCurrency(q) != null
                || Calculator.evaluate(q) != null;
    }

    private static String tidy(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[?.!,;]+$", "").replaceAll("[?!,;]", " ").replaceAll("\\s+", " ").trim();
    }

    static boolean isQuestionShaped(String q) {
        return QUESTION_SHAPE.matcher(q).find();
    }

    private static int wordCount(String s) {
        String t = s.trim();
        return t.isEmpty() ? 0 : t.split("\\s+").length;
    }

    /** "Who is the chief minister of kerala?": capitalised, acronyms upper case, "?" for questions. */
    private static String format(String sentence) {
        String s = acronyms(sentence.trim().replaceAll("[?.]+$", ""));
        if (s.isEmpty()) return s;
        s = Character.toUpperCase(s.charAt(0)) + s.substring(1);
        return isQuestionShaped(s.toLowerCase(Locale.ROOT)) && !s.toLowerCase(Locale.ROOT).startsWith("tell ") ? s + "?" : s;
    }

    private static String acronyms(String s) {
        StringBuilder sb = new StringBuilder();
        for (String w : s.split(" ")) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(ACRONYMS.contains(w.toLowerCase(Locale.ROOT)) ? w.toUpperCase(Locale.ROOT) : w);
        }
        return sb.toString();
    }

    /** A follow-up's question; substituted when it reuses the previous question with a new subject. */
    private static final class FollowUp {
        final String question;
        final boolean substituted;

        FollowUp(String question, boolean substituted) {
            this.question = question;
            this.substituted = substituted;
        }
    }

    // "and kerala", "what about kerala", "kerala?" after "who is the chief minister of tamil nadu"
    private static FollowUp ellipsis(String q, boolean asked, String lastQuestion, String lastEntity) {
        String entity;
        Matcher m = ELLIPSIS.matcher(q);
        boolean marked = m.matches();
        if (marked) {
            entity = m.group(1).replaceAll("^the ", "").trim();
        } else if (asked && lastQuestion != null && !isQuestionShaped(q) && wordCount(q) <= 4 && !hasVerb(q)) {
            entity = q;
        } else {
            return null;
        }
        if (entity.isEmpty() || wordCount(entity) > 5 || FactQuery.hasPronoun(entity) || hasVerb(entity)
                || entity.matches(".*\\b(?:you|me|i|we|us|my|your)\\b.*") || isQuestionShaped(entity)) {
            return null;
        }
        boolean hasLast = lastQuestion != null && !lastQuestion.trim().isEmpty();
        String last = hasLast ? tidy(lastQuestion) : "";
        String lastSubject = lastEntity == null ? "" : lastEntity.toLowerCase(Locale.ROOT).trim();
        if (hasLast && TIME_WORD.matcher(entity).matches()) {
            return new FollowUp(format(TIME_WORDS_IN.matcher(last).replaceAll("").trim() + " " + entity), true);
        }
        // "and 2024" after "Who won the latest IPL?" -> "Who won the IPL 2024?"
        Matcher year = YEAR_ONLY.matcher(entity);
        if (hasLast && year.matches()) {
            String y = year.group(1);
            Matcher old = YEAR.matcher(last);
            if (old.find()) return new FollowUp(format(old.replaceFirst(y)), true);
            if (last.contains(" the latest ")) return new FollowUp(format(last.replaceFirst(" the latest (.+)$", " the $1 " + y)), true);
            return new FollowUp(format(last + " in " + y), true);
        }
        // "and the weather", "what about tamil nadu news", "and modi age": a request of its own.
        String own = ownRequest(entity);
        if (own != null) return new FollowUp(own, false);
        // "and the population" after "What is the capital of australia?": a new question about the same subject.
        String relation = expandAbbreviations(entity);
        if (isRelationWord(relation)) {
            String about = lastSubject.isEmpty() ? null : relationQuestion(relation, lastSubject);
            return about == null ? null : new FollowUp(about, true);
        }
        String topic = marked && isBareTopic(entity) ? "Tell me about " + entity : null;
        if (!hasLast || !fitsSlot(entity, last)) return topic == null ? null : new FollowUp(topic, false);
        if (!lastSubject.isEmpty()) {
            Matcher em = Pattern.compile("\\b" + Pattern.quote(lastSubject) + "\\b").matcher(last);
            if (em.find()) return new FollowUp(format(em.replaceFirst(Matcher.quoteReplacement(entity))), true);
        }
        if (QueryParsers.isWeatherQuestion(last)) {
            return new FollowUp(format(TIME_WORDS_IN.matcher(last).replaceAll("") + " in " + entity), true);
        }
        if (FactQuery.parse(last) != null) return new FollowUp(format(last + " of " + entity), true);
        return topic == null ? null : new FollowUp(topic, false);
    }

    /** A follow-up's words that make a complete request by themselves, as that request; else null. */
    private static String ownRequest(String entity) {
        if (isStructured(entity)) return entity;
        if (QueryParsers.isTimeSensitive(entity)) {
            String timely = timeSensitive(entity);
            if (timely != null) return timely;
        }
        String full = fragment(entity);
        return full == null || full.startsWith("Tell me about ") ? null : full;
    }

    /** "population", "wife", "governor", "chief minister": words naming an attribute, not a subject. */
    private static boolean isRelationWord(String words) {
        if (ATTRIBUTE_ONLY.matcher(words).matches()) return true;
        FactQuery f = FactQuery.parse(words + " of zzq");
        return f != null && f.entity.equals("zzq");
    }

    /** "population" + "australia" -> "What is the population of australia?". */
    private static String relationQuestion(String relation, String subject) {
        String fact = factQuestion(relation + " of " + subject);
        return fact != null ? fact : attributeQuestion(relation + " of " + subject);
    }

    /** Whether a follow-up's subject is the same kind of thing the last question was about. */
    private static boolean fitsSlot(String entity, String last) {
        boolean topic = false;
        for (String w : entity.split(" ")) if (TOPIC_WORDS.contains(w)) topic = true;
        if (QueryParsers.isWeatherQuestion(last)) return !topic; // a place
        if (last.startsWith("who won ")) return EVENT.matcher(entity).find();
        FactQuery f = FactQuery.parse(last);
        if (f != null && f.properties[0].matches("P6|P35|P36|P1082|P38|P37|P2046")) return !topic; // a place
        return true;
    }

    /** "ipl who won" -> "Who won the latest IPL?", "tamil nadu cm who" -> its chief minister, "sky blue why". */
    private static String questionWordLast(String q) {
        Matcher m = TRAILING_WH.matcher(q);
        if (!m.matches()) return null;
        String subject = m.group(1);
        String wh = m.group(2);
        if (!plausibleSubject(subject)) return null;
        if (wh.equals("who won")) return timeSensitive(subject + " winner");
        String full = fragment(subject);
        if (full != null && !full.startsWith("Tell me about ")) return full;
        return format((wh.equals("why") ? "why" : wh.split(" ")[0]) + " is " + subject);
    }

    /** A fragment's complete question ("modi age" -> "How old is modi?"), or null when it isn't one. */
    private static String fragment(String q) {
        String p = POSSESSIVE.matcher(q).replaceAll("$1").replaceAll("^the ", "");
        String expanded = expandAbbreviations(p);
        String fact = factQuestion(expanded);
        if (fact == null && !expanded.equals(p)) fact = factQuestion(p);
        if (fact != null) return fact;
        String attribute = attributeQuestion(expanded);
        if (attribute != null) return attribute;
        return isBareTopic(q) ? "Tell me about " + q : null;
    }

    // "explain photosynthesis", "define gdp", "meaning of serendipity", "what does gdp mean"
    private static String definition(String q) {
        String subject = null;
        for (Pattern p : new Pattern[]{WHAT_DOES_MEAN, MEANING_OF, DEFINE, X_MEANING}) {
            Matcher m = p.matcher(q);
            if (m.matches()) {
                subject = m.group(1).trim();
                break;
            }
        }
        if (subject == null || subject.isEmpty() || wordCount(subject) > 6) return null;
        // "explain how rainbows form" is a real question already; keep it for keyword search.
        if (isQuestionShaped(subject) || subject.matches("^(?:whether|if|why)\\b.*")) return null;
        return format("what is " + subject);
    }

    // "ipl winner", "chess champion", "india vs australia score", "petrol price chennai"
    private static String timeSensitive(String q) {
        if (isQuestionShaped(q) || wordCount(q) > 7) return null;
        String event = null;
        String word = null;
        Matcher m = WINNER_OF.matcher(q);
        if (m.matches()) {
            word = m.group(1);
            event = m.group(2);
        } else {
            m = WINNER.matcher(q);
            if (m.matches()) {
                event = m.group(1);
                word = m.group(2);
            }
        }
        if (event != null && plausibleSubject(event)) {
            if (word.startsWith("champion") && !EVENT.matcher(event).find()) {
                return format("who is the current " + event + " champion");
            }
            return format(YEAR.matcher(event).find() ? "who won the " + event : "who won the latest " + event);
        }
        m = SCORE.matcher(q);
        if (m.matches() && plausibleSubject(m.group(1))) return format("what is the latest " + m.group(1) + " score");
        m = RESULT.matcher(q);
        if (m.matches() && plausibleSubject(m.group(1))) return format("what are the latest " + m.group(1) + " results");

        boolean today = q.matches(".*\\b(?:today|now|right now)$");
        String p = q.replaceAll("\\s+(?:today|right now|now)$", "").replaceAll("^(?:today's|todays|today) ", "");
        String item = null;
        String place = null;
        m = PRICE_OF.matcher(p);
        if (m.matches()) {
            item = m.group(1);
            place = m.group(2);
        } else {
            m = X_PRICE.matcher(p);
            if (m.matches() && (!m.group(2).equals("rate") || RATE_ITEMS.matcher(m.group(1)).matches())) {
                item = m.group(1);
                place = m.group(3);
            }
        }
        if (item == null || !plausibleSubject(item) || wordCount(item) > 4) return null;
        if (place != null && (wordCount(place) > 3 || hasVerb(place))) return null;
        return format("what is the " + item + " price" + (place == null ? "" : " in " + place) + (today ? " today" : ""));
    }

    private static boolean plausibleSubject(String s) {
        if (s == null || s.trim().isEmpty() || wordCount(s) > 5 || isQuestionShaped(s) || hasVerb(s)
                || WH_WORD.matcher(s).find()) {
            return false;
        }
        String first = s.trim().split(" ")[0];
        return !NOT_A_TOPIC.contains(first) && !PRONOUNS.contains(first) && !NOT_FIRST.contains(first);
    }

    /** "cm" -> "chief minister", "pm" -> "prime minister", "tn" -> "tamil nadu" (not in "5 pm", "10 cm"). */
    static String expandAbbreviations(String q) {
        String out = q.replaceAll("\\btn\\b", "tamil nadu");
        if (!UNIT_CONTEXT.matcher(q).find()) {
            out = out.replaceAll("\\bcm\\b", "chief minister").replaceAll("\\bpm\\b", "prime minister");
        }
        return out;
    }

    // "modi age", "capital australia", "google ceo", "harry potter author", "age of modi"
    private static String factQuestion(String q) {
        if (wordCount(q) > 7) return null;
        FactQuery f = FactQuery.parse(q);
        if (f == null || f.spoken == null || f.spoken.isEmpty()) return null;
        String rel = f.spoken;
        String entity = f.entity.trim();
        if (entity.isEmpty() || wordCount(entity) > 4 || !(" " + q + " ").contains(" " + entity + " ")) return null;
        for (String w : entity.split(" ")) if (ENTITY_BLOCK.contains(w)) return null;
        String property = f.properties[0];
        boolean atStart = q.startsWith(rel + " ");
        boolean atEnd = q.endsWith(" " + rel);
        if (!atStart && !atEnd) return null;
        if (atStart && !q.startsWith(rel + " of ")
                && !property.matches("P36|P1082|P169|P2044|P38") && f.kind != FactQuery.Kind.AGE) {
            return null; // "mother teresa", "king kong", "born free"
        }
        if (rel.matches("king|queen|monarch")) return null; // "stephen king", "burger king"
        if (property.equals("P37") && !rel.equals("official language")) return null; // "tamil language"
        if (property.equals("P50") && !rel.equals("author")) return null; // "tamil writer"
        if (property.equals("P112") && !rel.matches("founder|founded")) return null; // "game started"
        String[] ew = entity.split(" ");
        if (property.equals("P36") && (CAPITAL_BLOCK.contains(ew[0]) || CAPITAL_BLOCK.contains(ew[ew.length - 1]))) return null;
        if (f.kind == FactQuery.Kind.AGE && AGE_BLOCK.contains(ew[ew.length - 1])) return null;
        switch (property) {
            case "P6":
            case "P35": return format("who is the " + rel + " of " + entity);
            case "P169": return format("who is the ceo of " + entity);
            case "P36": return format("what is the capital of " + entity);
            case "P1082": return format("what is the population of " + entity);
            case "P38": return format("what is the currency of " + entity);
            case "P37": return format("what is the official language of " + entity);
            case "P112": return format("who founded " + entity);
            case "P61": return format("who invented " + entity);
            case "P50": return format("who wrote " + entity);
            case "P57": return format("who directed " + entity);
            case "P26": return rel.equals("married to") ? format("who is " + entity + " married to")
                    : format("who is the " + rel + " of " + entity);
            case "P22": return format("who is the father of " + entity);
            case "P25": return format("who is the mother of " + entity);
            case "P2044": return format("what is the height of " + entity);
            case "P2046": return format("what is the area of " + entity);
            default:
                if (f.kind == FactQuery.Kind.AGE) return format("how old is " + entity);
                if (f.kind == FactQuery.Kind.DATE) return format("when was " + entity + " born");
                return null;
        }
    }

    // "isro chairman", "india gdp", "turmeric benefits", "diwali date", "moon distance"
    static String attributeQuestion(String q) {
        // "prime minister" alone names a role; there is nothing to ask it about.
        if (wordCount(q) > 7 || isQuestionShaped(q) || ATTRIBUTE_ONLY.matcher(q).matches()) return null;
        Matcher m = X_DISTANCE.matcher(q);
        if (m.matches() && plausibleSubject(m.group(1))) {
            String from = m.group(1);
            String to = m.group(2);
            if (to != null) return plausibleSubject(to) ? format("what is the distance from " + from + " to " + to) : null;
            return format(from.contains(" to ") ? "what is the distance from " + from : "what is the distance to " + from);
        }
        String[] shapes = {"who is the %s of %s", "what is the %s of %s", "what are the %s of %s"};
        Pattern[][] patterns = {{ROLE_OF, X_ROLE}, {THING_OF, X_THING}, {PLURAL_OF, X_PLURAL}};
        for (int i = 0; i < patterns.length; i++) {
            m = patterns[i][0].matcher(q);
            if (m.matches() && plausibleSubject(m.group(2))) return format(String.format(shapes[i], m.group(1), m.group(2)));
            m = patterns[i][1].matcher(q);
            if (m.matches() && plausibleSubject(m.group(1))) return format(String.format(shapes[i], m.group(2), m.group(1)));
        }
        String subject = null;
        String date = null;
        m = DATE_OF.matcher(q);
        if (m.matches()) {
            date = m.group(1);
            subject = m.group(2);
        } else {
            m = X_DATE.matcher(q);
            if (m.matches()) {
                subject = m.group(1);
                date = m.group(2);
            }
        }
        if (subject == null || !plausibleSubject(subject)) return null;
        return format(date.equals("date") ? "when is " + subject : "what is the " + date + " of " + subject);
    }

    private static boolean hasVerb(String s) {
        for (String w : s.split(" ")) if (VERBS.contains(w)) return true;
        return false;
    }

    /** "photosynthesis", "black hole", "the great wall of china": a topic, not a request. */
    static boolean isBareTopic(String q) {
        String[] w = q.trim().split(" ");
        if (w.length == 0 || w.length > 5 || q.trim().isEmpty()) return false;
        if (NOT_FIRST.contains(w[0]) || isQuestionShaped(q) || hasVerb(q) || !q.matches(".*\\p{L}.*")) return false;
        if (QueryParsers.isTimeSensitive(q) || q.matches("^\\d.*")) return false; // "10 cm in inches"
        // "best mobile under 20000", "corona cases", "sky blue why": a search or a question, not a topic.
        if (SEARCH_FIRST.contains(w[0]) || SEARCH_LAST.contains(w[w.length - 1]) || WH_WORD.matcher(q).find()) return false;
        if (w.length > 1 && ATTRIBUTE_ASKED.matcher(q).find()) return false; // "neet exam date"
        boolean smallTalk = true;
        for (String word : w) {
            if (PRONOUNS.contains(word)) return false;
            if (!NOT_A_TOPIC.contains(word)) smallTalk = false;
        }
        return !smallTalk && !SentenceRanker.keywords(q).isEmpty();
    }

    // ------------------------------------------------------------------ variants

    private static final Pattern RELATION_WORD = Pattern.compile(
            "^(?:age|old|population|capital|height|tall|ceo|president|minister|founder|author|inventor|wife|husband|"
                    + "father|mother|currency|language|area|born|birthday)$");

    /**
     * Search attempts in order, de-duplicated, at most three: the completed question, the cleaned
     * request as spoken, then a keyword (or, for a single word, definitional) fallback.
     */
    public static List<String> variants(String cleaned, String lastQuestion, String lastEntity) {
        Map<String, String> out = new LinkedHashMap<>();
        if (cleaned == null || cleaned.trim().isEmpty()) return new ArrayList<>(out.values());
        add(out, complete(cleaned, lastQuestion, lastEntity));
        add(out, cleaned.trim());
        add(out, fallback(cleaned));
        List<String> list = new ArrayList<>(out.values());
        return list.size() > 3 ? list.subList(0, 3) : list;
    }

    private static final Pattern HOW_TO = Pattern.compile(
            "^(?:how (?:do|can|should|would|could) (?:i|we|you|one) |how to |how does one |what(?:'s| is) the (?:best )?way to |what are the steps (?:to|for) |"
                    + "steps (?:to|for) |tell me how to |show me how to |teach me how to |recipe for |what is the recipe for )\\S.*");

    /** "how do I make tea", "how to tie a tie", "steps to renew a passport": a request for instructions (English, cleaned). */
    public static boolean isHowTo(String question) {
        if (question == null) return false;
        String q = question.trim().toLowerCase(Locale.ROOT).replaceAll("[?.!,]+$", "");
        return HOW_TO.matcher(q).matches();
    }

    private static void add(Map<String, String> out, String query) {
        if (query == null) return;
        String key = query.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N}]+", " ").trim();
        if (!key.isEmpty() && !out.containsKey(key)) out.put(key, query);
    }

    private static String fallback(String cleaned) {
        String q = tidy(cleaned);
        if (q.isEmpty() || TextScript.isTamil(q) || FactQuery.hasPronoun(q) || QueryParsers.isTimeSensitive(q)
                || QueryParsers.isWeatherQuestion(q) || QueryParsers.isNewsRequest(q) || DIGIT.matcher(q).find()) {
            return null;
        }
        List<String> keywords = SentenceRanker.keywords(q);
        if (keywords.isEmpty()) return null;
        if (keywords.size() == 1) {
            String k = keywords.get(0);
            return RELATION_WORD.matcher(k).matches() || NOT_A_TOPIC.contains(k) || PRONOUNS.contains(k) || VERBS.contains(k)
                    ? null : "Tell me about " + k;
        }
        return String.join(" ", keywords);
    }

    // ------------------------------------------------------------------ context

    private static final Pattern SUBJECT = Pattern.compile(
            "^(?:what is|what are|what's|whats|who is|who was|who are|who's|whos|where is|what was|tell me about) "
                    + "(?:the |a |an )?(.+)$");
    /** "who won the latest ipl" -> "ipl", "what is the latest india vs australia score" -> "india vs australia". */
    private static final Pattern EVENT_SUBJECT = Pattern.compile(
            "^(?:who won the (?:latest )?|what is the latest |what are the latest |who is the current )(.+?)"
                    + "(?: score| results| champion)?$");

    /** The main subject of an answered question as worded in it, for later "and X?" follow-ups. */
    public static String entityOf(String question) {
        if (question == null) return null;
        String q = tidy(question);
        if (q.isEmpty()) return null;
        if (QueryParsers.isWeatherQuestion(q)) return QueryParsers.weatherCity(q);
        Matcher e = EVENT_SUBJECT.matcher(q);
        if (e.matches()) return e.group(1);
        FactQuery f = FactQuery.parse(q);
        if (f != null && !f.entity.isEmpty() && (" " + q + " ").contains(" " + f.entity + " ")) return f.entity;
        Matcher m = SUBJECT.matcher(q);
        return m.matches() ? m.group(1) : null;
    }
}
