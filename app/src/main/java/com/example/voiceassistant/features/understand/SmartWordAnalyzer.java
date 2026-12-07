package com.example.voiceassistant.features.understand;

import com.example.voiceassistant.features.FeatureExamples;
import com.example.voiceassistant.features.FeatureRegistry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Smart word splitter and combination analyzer: scraps conversational fluff from messy or natural speech,
 * optionally splits safe compound clauses, and scores word/concept combinations against the full Jarvis
 * capability catalog ({@link Templates} + {@link FeatureExamples}). Every match is returned for confirmation
 * ("Did you mean ...?") so nothing runs unconfirmed.
 */
public final class SmartWordAnalyzer {
    private SmartWordAnalyzer() {}

    static final double MIN_SCORE = 0.58;

    public static final class Analysis {
        public final List<String> commands;
        public final double score;

        Analysis(List<String> commands, double score) {
            this.commands = Collections.unmodifiableList(commands);
            this.score = score;
        }

        public String displayCommand() {
            return commands.size() == 1 ? commands.get(0) : String.join(" and ", commands);
        }
    }

    /** Conversational fluff / filler words scraped out before combination scoring or web search. */
    private static final Set<String> SCRAP_WORDS = new HashSet<>(Arrays.asList(
            "hey", "hi", "hello", "jarvis", "jervis", "buddy", "bro", "boss", "sir", "madam", "dear",
            "please", "kindly", "pls", "plz", "actually", "basically", "honestly", "literally", "seriously",
            "maybe", "perhaps", "probably", "possibly", "roughly", "quickly", "quick", "fast", "simply",
            "just", "only", "really", "very", "quite", "like", "know", "well", "okay", "ok", "alright",
            "um", "uh", "hmm", "erm", "ah", "so", "anyway", "anyways", "whether", "anything", "something",
            "everything", "nothing", "somehow", "somewhat", "currently", "right", "here", "there",
            "able", "possible", "available", "let", "wanna", "gonna", "gotta", "try", "trying",
            "mind", "helping", "wonder", "wondering", "curious", "suppose"
    ));

    /** Extra domain & action synonyms for everyday Indian English / conversational phrasing. */
    private static final Map<String, String> EXTRA_CONCEPTS = new HashMap<>();
    private static final Set<String> EXTRA_DOMAIN = new HashSet<>(Arrays.asList(
            "bill", "electricity", "recharge", "gold", "silver", "weather", "rain", "news",
            "battery", "wifi", "bluetooth", "hotspot", "volume", "mute", "music", "song",
            "karaoke", "radio", "note", "reminder", "diary", "memory", "backup", "restore",
            "translate", "dictionary", "meaning", "opposite", "thirukkural", "kural", "quiz",
            "flight", "train", "pnr", "delivery", "order", "package", "habit", "water",
            "workout", "steps", "sleep", "stopwatch", "birthday", "wish", "split", "upi",
            "tax", "scheme", "fund", "mutual", "sip", "market", "sensex", "nifty", "rupee",
            "dollar", "calculator", "convert", "horoscope", "festival", "holiday", "voice",
            "tamil", "english", "hindi", "tts", "neural", "download", "screen", "photo",
            "camera", "scan", "qr", "barcode", "call", "message", "mail", "alarm", "timer",
            "schedule", "meeting", "focus", "pomodoro", "torch", "spend", "balance", "vault",
            "scam", "panchang", "medicine", "watchlist", "standup", "calendar", "park"
    ));

    private static void alias(String concept, String... words) {
        for (String w : words) EXTRA_CONCEPTS.put(w, concept);
    }

    static {
        alias("bill", "bill", "bills", "dues", "due", "overdue", "unpaid", "invoice", "invoices");
        alias("electricity", "electricity", "eb", "tneb", "powerbill", "currentbill");
        alias("recharge", "recharge", "prepaid", "jio", "airtel", "vi", "bsnl", "topup");
        alias("gold", "gold", "bullion", "22k", "24k", "comex", "jewel", "jewellery");
        alias("silver", "silver");
        alias("weather", "weather", "climate", "temperature", "temp", "forecast", "humidity", "hot", "cold");
        alias("rain", "rain", "raining", "rainy", "umbrella", "monsoon", "drizzle");
        alias("news", "news", "headline", "headlines", "current", "affairs");
        alias("battery", "battery", "charge", "charging", "power");
        alias("drain", "drain", "draining", "drained");
        alias("wifi", "wifi", "wi-fi", "wireless", "internet");
        alias("bluetooth", "bluetooth", "bt", "headset", "earbuds");
        alias("volume", "volume", "sound", "loud", "louder", "quieter", "softer");
        alias("mute", "mute", "silent", "silence");
        alias("music", "music", "song", "songs", "track", "tracks", "tune", "playlist", "playlists", "sing");
        alias("karaoke", "karaoke", "instrumental", "vocals", "vocal", "lyrics");
        alias("radio", "radio", "fm", "station");
        alias("note", "note", "notes", "memo", "memos", "jot");
        alias("reminder", "reminder", "reminders", "remind", "reminded");
        alias("alarm", "alarm", "alarms", "wakeup", "wake");
        alias("timer", "timer", "timers", "countdown");
        alias("diary", "diary", "journal", "logbook");
        alias("backup", "backup", "back", "restore", "export");
        alias("translate", "translate", "translation", "meaning");
        alias("dictionary", "define", "definition", "dictionary", "synonym", "synonyms", "antonym", "opposite", "spell", "spelling");
        alias("thirukkural", "thirukkural", "kural", "kuralgal");
        alias("quiz", "quiz", "trivia", "riddle", "game", "games");
        alias("flight", "flight", "flights", "airline", "airport");
        alias("train", "train", "trains", "pnr", "irctc", "railway");
        alias("delivery", "delivery", "deliveries", "parcel", "parcels", "package", "packages", "shipment", "tracking", "track");
        alias("order", "order", "orders", "amazon", "flipkart", "swiggy", "zomato");
        alias("habit", "habit", "habits", "streak", "streaks", "routine", "routines");
        alias("stopwatch", "stopwatch", "lap", "laps");
        alias("birthday", "birthday", "birthdays", "bday", "anniversary");
        alias("wish", "wish", "wishes", "greeting");
        alias("split", "split", "divide", "share");
        alias("upi", "upi", "gpay", "phonepe", "paytm");
        alias("fund", "fund", "funds", "mutual", "nav");
        alias("market", "market", "markets", "sensex", "nifty", "nse", "bse");
        alias("rupee", "rupee", "rupees", "inr", "rs", "currency", "exchange");
        alias("dollar", "dollar", "dollars", "usd");
        alias("voice", "voice", "voices", "tts", "speak", "speech", "neural", "tone", "accent");
        alias("download", "download", "install", "fetch", "setup");
        alias("screen", "screen", "display", "ocr");
        alias("photo", "photo", "photos", "picture", "pictures", "image", "images", "gallery");
        alias("scan", "scan", "scanner", "qr", "barcode", "pdf");
        alias("schedule", "schedule", "agenda", "calendar", "event", "events", "appointment", "appointments");
        alias("meeting", "meeting", "meetings", "standup");
        alias("focus", "focus", "concentrate", "pomodoro", "distract", "dnd");
        alias("spend", "spend", "spent", "spending", "expense", "expenses", "budget");
        alias("balance", "balance", "bank", "account", "savings");
        alias("vault", "vault", "password", "passwords", "pin", "secret");
        alias("scam", "scam", "fraud", "phishing", "spam", "fake", "suspicious");
        alias("panchang", "panchang", "panchangam", "rahu", "kalam", "yama", "yamagandam", "nakshatra", "tithi");
        alias("medicine", "medicine", "medicines", "tablet", "tablets", "pill", "pills", "dose", "bp", "sugar");
        alias("park", "park", "parked", "parking", "car", "bike");
        alias("check", "check", "checking", "see", "look", "looking", "find", "tell", "show", "get", "give", "any", "status");
    }

    /** Personal/device indicators that distinguish a user assistant request from encyclopedia questions. */
    private static final Set<String> PERSONAL_SIGNALS = new HashSet<>(Arrays.asList(
            "my", "me", "mine", "our", "turn", "switch", "open", "enable", "disable",
            "set", "start", "stop", "play", "pause", "dial", "ring", "send",
            "remind", "add", "delete", "remove", "clear", "check", "download", "install",
            "backup", "restore", "scan", "mute", "unmute", "raise", "lower"
    ));

    /** General-knowledge patterns that must fall through to the web answer engine, never hijacked. */
    private static final Pattern GK_PATTERN = Pattern.compile(
            "(?i)(?:^|\\b)(?:who invented|who wrote|who won|who discovered|who painted|who is the (?:president|prime minister|governor|captain|richest)|"
                    + "capital of|population of|full form of|meaning of(?: the word)?|history of|symptoms of|recipe for|"
                    + "release date|movie cast|difference between|how do airplanes|how does a refrigerator|how do vaccines|"
                    + "how do batteries|how do i (?:cook|make|tie|lose|remove|reset|learn|call a function|send a file)|"
                    + "how to (?:tie|cook|treat|remove|learn|detect|save|spend|read a balance|set an alarm on an iphone)|"
                    + "on an iphone|in python|in java|in france|in japan|in europe|in the world|"
                    + "boiling point|speed of light|largest ocean|tallest building|longest river|national animal|"
                    + "what causes|why do we|why is the sky|is the earth|do fish|can dogs|best way to|best phone under|"
                    + "good tip for|tip of the iceberg|used for|what is (?:the |a |an )?(?:photosynthesis|serendipity|machine learning|quantum|"
                    + "inflation|mutual fund|stock market|stock split|credit score|bitcoin|gst|pomodoro|github|hotspot|scam call|rahu|message of)|"
                    + "tell me (?:about|a story)|explain quantum|calories in|first world war|world cup|lunar eclipse|mars mission|bhagavad gita)\\b"
    );

    private static final Pattern DICTATION_HEAD = Pattern.compile("\\b(?:saying|that says|which says|with text|with the message|message is)\\b|:");
    private static final Pattern CLAUSE_SPLIT = Pattern.compile("(?i)(?:\\s*,\\s*|\\s+(?:and then|and also|after that|then|also|and)\\s+|\\s*(?:மற்றும்|அப்புறம்)\\s*)");
    private static final Pattern PROTECTED_AND = Pattern.compile("(?i)\\b(?:call and put|calls and messages|husband and wife|pros and cons|mom and dad|mum and dad|black and white|tom and jerry|questions and answers)\\b");
    private static final Pattern WEB_WRAPPER = Pattern.compile("(?i)^(?:(?:hey|hi|hello|ok|okay)\\s+)?(?:jarvis|jervis)?[ ,]*"
            + "(?:(?:can|could|would|will) you (?:please |kindly |just |quickly )?)?"
            + "(?:please |kindly )?"
            + "(?:(?:tell|let) me (?:like |roughly |quickly )?|i want to know |i wanna know |i need to know |do you know |find out )*"
            + "(?:about )?");
    private static final Pattern WEB_TAIL = Pattern.compile("(?i)\\s+(?:please|pls|actually|basically|right now|for me|to me|in general|roughly)$");

    private static final class Entry {
        final String command;
        final Set<String> concepts;
        final Set<String> domainConcepts;
        final boolean hasTimeSlot;
        final boolean hasNumSlot;
        final Template template; // non-null if backed by a slotted template

        Entry(String command, Set<String> concepts, Set<String> domainConcepts,
              boolean hasTimeSlot, boolean hasNumSlot, Template template) {
            this.command = command;
            this.concepts = concepts;
            this.domainConcepts = domainConcepts;
            this.hasTimeSlot = hasTimeSlot;
            this.hasNumSlot = hasNumSlot;
            this.template = template;
        }
    }

    private static volatile List<Entry> catalog;

    private static List<Entry> catalog() {
        List<Entry> c = catalog;
        if (c != null) return c;
        synchronized (SmartWordAnalyzer.class) {
            if (catalog != null) return catalog;
            catalog = buildCatalog();
            return catalog;
        }
    }

    private static List<Entry> buildCatalog() {
        List<Entry> out = new ArrayList<>();
        Set<String> seenCommands = new HashSet<>();

        // 1. Index slotted & unslotted templates from Templates.ALL
        for (Template t : Templates.ALL) {
            boolean hasTime = false;
            boolean hasNum = false;
            for (Template.Variant v : t.variants) {
                for (String s : v.slots) {
                    if ("time".equals(s)) hasTime = true;
                    if ("num".equals(s) || "amt".equals(s) || "pct".equals(s) || "yrs".equals(s)) hasNum = true;
                }
            }
            if (!t.variants.isEmpty() && t.variants.get(0).slots.isEmpty()) {
                String cmd = t.canonical.toLowerCase(Locale.ROOT);
                if (isRoutable(cmd, t.builtin) && seenCommands.add(cmd)) {
                    Set<String> all = new LinkedHashSet<>();
                    Set<String> dom = new LinkedHashSet<>();
                    collectConcepts(cmd, all, dom);
                    for (Template.Variant v : t.variants) collectConcepts(v.text, all, dom);
                    out.add(new Entry(cmd, all, dom, hasTime, hasNum, t));
                }
            } else {
                // Keep slotted template reference too for fallback slot filling
                Set<String> all = new LinkedHashSet<>();
                Set<String> dom = new LinkedHashSet<>();
                collectConcepts(t.canonical.replaceAll("\\{[^}]+\\}", ""), all, dom);
                for (Template.Variant v : t.variants) {
                    collectConcepts(v.text.replaceAll("\\{[^}]+\\}", ""), all, dom);
                }
                if (!all.isEmpty()) {
                    out.add(new Entry(t.canonical.toLowerCase(Locale.ROOT), all, dom, hasTime, hasNum, t));
                }
            }
        }

        // 2. Index every feature's help lines & examples from FeatureExamples (covers all 105+ packages)
        Map<String, String> tagsByPhrase = new HashMap<>();
        for (FeatureExamples.Help h : FeatureExamples.help()) {
            if (FeatureExamples.isRouterOwner(h.owner) && !h.owner.startsWith("builtin:")) continue;
            tagsByPhrase.put(h.phrase.toLowerCase(Locale.ROOT), h.tags == null ? "" : h.tags);
        }

        for (String owner : FeatureExamples.owners()) {
            if (owner.startsWith("guard:") || "secret".equals(owner) || "web".equals(owner)
                    || "friend".equals(owner) || "sos".equals(owner) || "torchsos".equals(owner)) {
                continue;
            }
            boolean isBuiltIn = owner.startsWith("builtin:");
            if (isBuiltIn && ("builtin:smalltalk".equals(owner) || "builtin:hearme".equals(owner))) continue;
            for (String phrase : FeatureExamples.examples(owner)) {
                String low = phrase.toLowerCase(Locale.ROOT).trim();
                String routed = Understand.asRouted(low);
                if (routed.isEmpty() || !seenCommands.add(routed)) continue;
                // Skip overly parameterized example phrases with arbitrary names unless feature routes cleanly
                if (!isBuiltIn && !FeatureRegistry.matchesAny(routed)) continue;
                Set<String> all = new LinkedHashSet<>();
                Set<String> dom = new LinkedHashSet<>();
                collectConcepts(routed, all, dom);
                String tags = tagsByPhrase.get(low);
                if (tags != null && !tags.isEmpty()) {
                    collectConcepts(tags, all, dom);
                }
                if (all.size() < 2) continue;
                out.add(new Entry(routed, all, dom, hasTimeWord(routed), hasDigits(routed), null));
            }
        }
        return out;
    }

    private static boolean isRoutable(String cmd, boolean builtin) {
        if (builtin) return true;
        try {
            return FeatureRegistry.matchesAny(Understand.asRouted(cmd));
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static boolean hasTimeWord(String s) {
        return s.matches(".*\\b(?:am|pm|minute|minutes|hour|hours|tomorrow|today|week|morning|evening|night|\\d{1,2}:\\d{2})\\b.*");
    }

    private static boolean hasDigits(String s) {
        return s.matches(".*\\d+.*");
    }

    /** Maps a word to our unified concept vocabulary (reusing Lexicon + extra everyday aliases). */
    static String concept(String w) {
        String low = w.toLowerCase(Locale.ROOT);
        String ex = EXTRA_CONCEPTS.get(low);
        if (ex != null) return ex;
        String lex = Lexicon.concept(low);
        ex = EXTRA_CONCEPTS.get(lex);
        return ex != null ? ex : lex;
    }

    static boolean isScrapWord(String w) {
        return SCRAP_WORDS.contains(w) || Lexicon.weight(w) == 0;
    }

    static boolean isDomainConcept(String c) {
        return EXTRA_DOMAIN.contains(c) || Lexicon.weight(c) >= 1.5;
    }

    private static void collectConcepts(String text, Set<String> all, Set<String> domain) {
        for (String w : Lexicon.words(text)) {
            if (isScrapWord(w) || Lexicon.isNumber(w)) continue;
            String c = concept(w);
            if (c.isEmpty() || isScrapWord(c)) continue;
            all.add(c);
            if (isDomainConcept(c)) domain.add(c);
        }
    }

    /**
     * Scraps conversational fluff around a general-knowledge question so {@code AnswerEngine}
     * searches clean words ("hey jarvis can you tell me roughly what is the capital of france actually"
     * -> "what is the capital of france").
     */
    public static String scrapForWeb(String sentence) {
        if (sentence == null) return "";
        String s = sentence.trim().replaceAll("\\s+", " ");
        if (s.isEmpty()) return "";
        String cleaned = WEB_WRAPPER.matcher(s).replaceFirst("").trim();
        for (int i = 0; i < 3; i++) {
            String next = WEB_TAIL.matcher(cleaned).replaceFirst("").trim();
            if (next.equals(cleaned)) break;
            cleaned = next;
        }
        return cleaned.isEmpty() ? s : cleaned;
    }

    /** Splits a messy utterance into safe clauses unless it has dictated message text or protected phrases. */
    static List<String> splitClauses(String sentence) {
        if (sentence == null) return Collections.emptyList();
        String s = sentence.trim().replaceAll("\\s+", " ");
        if (s.isEmpty()) return Collections.emptyList();
        if (DICTATION_HEAD.matcher(s).find() || PROTECTED_AND.matcher(s).find()) {
            return Collections.singletonList(s);
        }
        String[] raw = CLAUSE_SPLIT.split(s);
        if (raw.length <= 1) return Collections.singletonList(s);
        List<String> clauses = new ArrayList<>();
        for (String part : raw) {
            String p = part.trim();
            if (!p.isEmpty()) clauses.add(p);
        }
        if (clauses.size() <= 1 || clauses.size() > 3) return Collections.singletonList(s);
        for (String c : clauses) {
            if (c.split("\\s+").length < 2) return Collections.singletonList(s);
        }
        return clauses;
    }

    /**
     * Analyzes the user's utterance by splitting into smart words, stripping fluff, and scoring
     * combinations against all Jarvis features and templates. Returns null when the input looks
     * like general knowledge or has no solid match.
     */
    public static Analysis analyze(String sentence) {
        if (sentence == null) return null;
        String trimmed = sentence.trim();
        if (trimmed.isEmpty()) return null;
        int totalWords = trimmed.split("\\s+").length;
        if (totalWords < 2 || totalWords > 28) return null;

        List<String> clauses = splitClauses(trimmed);
        if (clauses.size() > 1) {
            List<String> resolved = new ArrayList<>();
            double sum = 0;
            for (String clause : clauses) {
                Scored single = analyzeSingle(clause);
                if (single == null) {
                    resolved.clear();
                    break;
                }
                if (!resolved.contains(single.command)) resolved.add(single.command);
                sum += single.score;
            }
            if (resolved.size() >= 2) {
                return new Analysis(resolved, sum / resolved.size());
            }
        }

        Scored single = analyzeSingle(trimmed);
        return single == null ? null : new Analysis(Collections.singletonList(single.command), single.score);
    }

    private static final class Scored {
        final String command;
        final double score;

        Scored(String command, double score) {
            this.command = command;
            this.score = score;
        }
    }

    private static Scored analyzeSingle(String sentence) {
        List<String> words = Lexicon.words(sentence);
        if (words.size() < 2 || words.size() > 26) return null;

        Set<String> userConcepts = new LinkedHashSet<>();
        Set<String> userDomains = new LinkedHashSet<>();
        boolean hasPersonalSignal = false;
        boolean hasTime = hasTimeWord(sentence.toLowerCase(Locale.ROOT));
        boolean hasNum = false;
        for (String w : words) {
            if (PERSONAL_SIGNALS.contains(w)) hasPersonalSignal = true;
            if (Lexicon.isNumber(w)) {
                hasNum = true;
                continue;
            }
            if (isScrapWord(w)) continue;
            String c = concept(w);
            if (c.isEmpty() || isScrapWord(c)) continue;
            userConcepts.add(c);
            if (isDomainConcept(c)) userDomains.add(c);
        }
        if (userConcepts.isEmpty()) return null;

        boolean questionShaped = Understand.QUESTION_SHAPED.matcher(sentence.toLowerCase(Locale.ROOT).trim()).find();
        if (GK_PATTERN.matcher(sentence).find() && !hasPersonalSignal) return null;
        if (questionShaped && !hasPersonalSignal && userDomains.isEmpty()) return null;

        Entry best = null;
        String bestCmd = null;
        double bestScore = 0;
        double secondScore = 0;

        for (Entry e : catalog()) {
            if (e.template != null && !e.template.variants.isEmpty() && !e.template.variants.get(0).slots.isEmpty()) {
                // Skip uninstantiated slotted entries here if they require slots we can't fill cleanly
                continue;
            }
            if (e.hasNumSlot && !hasNum) continue;
            if (e.hasTimeSlot && !hasTime) continue;

            int matched = 0;
            int matchedDomain = 0;
            double matchedW = 0;
            double totalTargetW = 0;

            for (String tc : e.concepts) {
                double w = e.domainConcepts.contains(tc) ? 1.8 : 1.0;
                totalTargetW += w;
                if (containsSimilar(userConcepts, tc)) {
                    matched++;
                    matchedW += w;
                    if (e.domainConcepts.contains(tc)) matchedDomain++;
                }
            }
            if (matched == 0 || totalTargetW == 0) continue;
            // Require at least 1 strong domain concept OR 2 matched concepts
            if (matchedDomain == 0 && matched < 2) continue;
            // General-knowledge guard: a question-shaped sentence without personal signal needs >= 2 matched concepts
            if (questionShaped && !hasPersonalSignal && matched < 2) continue;

            double recall = matchedW / totalTargetW;
            double precision = (double) matched / userConcepts.size();
            double score = 0.62 * recall + 0.38 * precision;
            if (!e.domainConcepts.isEmpty() && matchedDomain == e.domainConcepts.size()) {
                score += 0.08;
            }
            if (score > bestScore) {
                if (best != null && !e.command.equals(bestCmd)) secondScore = bestScore;
                bestScore = score;
                best = e;
                bestCmd = e.command;
            } else if (!e.command.equals(bestCmd) && score > secondScore) {
                secondScore = score;
            }
        }

        if (best == null || bestScore < MIN_SCORE) return null;
        if (bestScore - secondScore < 0.02 && bestScore < 0.80) return null;
        return new Scored(bestCmd, Math.min(1.0, bestScore));
    }

    private static boolean containsSimilar(Set<String> set, String target) {
        if (set.contains(target)) return true;
        for (String s : set) {
            if (Lexicon.similar(s, target)) return true;
        }
        return false;
    }
}
