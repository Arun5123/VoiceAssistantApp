package com.example.voiceassistant.features;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The routing table of record (batch 12, decision 8): for every {@link Feature#id()}, at least {@link #MIN_EXAMPLES} phrases
 * it must answer and a list of phrases it must NOT take (mined from the neighbours named in {@link FeatureRegistry} and from
 * every fixed routing bug BUG-1..35). The help catalogue ({@code persona.Catalogue}) is built from {@link #help()}, so the help
 * can never list a phrase whose owner changed: FeatureExamplesTest routes every phrase here through the whole router.
 *
 * Owners are feature ids, or for the router's own paths: "builtin:&lt;kind&gt;" (call, message, alarm, timer, reminder, torch,
 * joke, voice, notifications ...), "guard:&lt;KIND&gt;" (the batch-12 safety band: CRISIS, SCAM, EMERGENCY_NUMBER, REPORT),
 * "secret" (the BUG-33 refusal) and "web" (web answers and searches).
 *
 * Rule (decision 8, item 5): every routing bug fix adds the failing phrase with its owner ({@code bug(...)}) and its
 * must-not-trigger counterpart in the same change. Pure Java; changes no routing.
 */
public final class FeatureExamples {
    private FeatureExamples() {}

    /** A registered feature needs at least this many examples that really reach it. */
    public static final int MIN_EXAMPLES = 3;

    /** A help-catalogue line: its owner, the catalogue area (persona.Catalogue.Area name), the phrase as shown, search tags. */
    public static final class Help {
        public final String owner, area, phrase, tags;

        Help(String owner, String area, String phrase, String tags) {
            this.owner = owner;
            this.area = area;
            this.phrase = phrase;
            this.tags = tags;
        }
    }

    /** {@code owner} must not take {@code phrase}; {@code goesTo} (may be null) is where it must go instead; {@code why} names the bug or rule. */
    public static final class MustNot {
        public final String owner, phrase, why, goesTo;

        MustNot(String owner, String phrase, String why, String goesTo) {
            this.owner = owner;
            this.phrase = phrase;
            this.why = why;
            this.goesTo = goesTo;
        }
    }

    /**
     * An OPEN routing bug: the phrase is meant for {@code meant} (and may be listed in the help), but today the router gives it
     * to {@code actual}. Kept here so the gate stays honest (the phrase never counts as an example of {@code meant}) and fails
     * the day the routing changes, so whoever fixes it moves the phrase to the examples.
     */
    public static final class KnownBug {
        public final String phrase, meant, actual, note;

        KnownBug(String phrase, String meant, String actual, String note) {
            this.phrase = phrase;
            this.meant = meant;
            this.actual = actual;
            this.note = note;
        }
    }

    private static final Map<String, List<String>> EXAMPLES = new LinkedHashMap<>();
    private static final List<Help> HELP = new ArrayList<>();
    private static final List<MustNot> MUST_NOT = new ArrayList<>();
    private static final List<KnownBug> KNOWN_BUGS = new ArrayList<>();

    private static void x(String id, String... phrases) {
        List<String> l = EXAMPLES.computeIfAbsent(id, k -> new ArrayList<>());
        for (String p : phrases) if (!l.contains(p)) l.add(p);
    }

    private static void h(String owner, String area, String phrase, String tags) {
        HELP.add(new Help(owner, area, phrase, tags));
    }

    private static void no(String owner, String phrase, String why) {
        MUST_NOT.add(new MustNot(owner, phrase, why, null));
    }

    /** A fixed routing bug: {@code phrase} must not reach {@code wrong} (what the bug did) and must reach {@code right}. */
    private static void bug(String id, String phrase, String wrong, String right) {
        MUST_NOT.add(new MustNot(wrong, phrase, id, right));
    }

    private static void known(String phrase, String meant, String actual, String note) {
        KNOWN_BUGS.add(new KnownBug(phrase, meant, actual, note));
    }

    static {
        // ======== the help catalogue, in the order the help shows it (persona.Catalogue reads this) ========
        // ---- your day
        h("briefing", "DAY", "Brief me", "morning news weather calendar summary what is my day");
        h("dayplan", "DAY", "Plan the rest of my day", "organise afternoon evening schedule");
        h("dayplan", "DAY", "Plan tomorrow", "tomorrow schedule");
        h("dayplan", "DAY", "What's next on my schedule", "upcoming next thing agenda");
        h("dayplan", "DAY", "What should I do now", "free time suggestion");
        h("dayplan", "DAY", "Recap my day", "end of day summary evening review");
        h("dayplan", "DAY", "Anything I forgot", "forget pending left undone");
        h("missed", "DAY", "What did I miss", "missed calls messages catch up");
        h("meetingprep", "DAY", "Prep me for my next meeting", "meeting agenda");
        h("digest", "DAY", "Give me a daily digest at 8 am", "digest summary notifications");
        // ---- alarms, reminders, timers
        h("builtin:alarm", "TIME", "Set an alarm for 6 am", "wake up morning");
        h("builtin:timer", "TIME", "Set a timer for 10 minutes", "countdown cooking");
        h("builtin:reminder", "TIME", "Remind me to call Amma at 6", "reminder remember tonight");
        h("geo", "TIME", "Remind me to buy milk when I reach home", "location place arrive");
        h("followups", "TIME", "Remind me if Ravi doesn't send the document by Friday", "follow up waiting deadline");
        h("followups", "TIME", "What am I waiting for", "follow ups pending replies");
        h("focusfilter", "TIME", "Focus mode for 2 hours", "concentrate study silence notifications");
        h("worldclock", "TIME", "What time is it in London", "world clock time zone");
        h("schedmsg", "TIME", "Remind Ravi in 3 days about the payment", "send later schedule message");
        // ---- calls, messages, email
        h("builtin:call", "CALLS", "Call Ravi", "phone dial ring");
        h("builtin:message", "CALLS", "Send a message to Ravi saying I'll be late", "sms text");
        h("email-compose", "CALLS", "Send an email to Ravi saying I'll be late", "mail write");
        h("groupmsg", "CALLS", "Tell the family group I'll be late", "whatsapp group message");
        h("readaloud", "CALLS", "Read my last WhatsApp message from Ravi", "read aloud chat");
        h("inbox", "CALLS", "Go through my Telegram messages", "inbox unread round up");
        h("mailsweep", "CALLS", "Check my email", "mail gmail outlook inbox sweep memorise");
        h("mailsweep", "CALLS", "Any new email", "mail new unread gmail outlook");
        h("whatsapp", "CALLS", "Analyse my WhatsApp messages", "summary chats");
        h("comms.calllog", "CALLS", "When did I last call Ravi", "call log history");
        h("family", "CALLS", "Who haven't I called lately", "family contact keep in touch");
        h("callscreen", "CALLS", "Turn on call screening", "spam unknown callers");
        h("autodecline", "CALLS", "Decline calls till 5 except Amma", "busy meeting do not disturb calls");
        h("callanswer", "CALLS", "Turn on call answering", "answer calls auto pick up assistant speaker greeting unknown caller");
        h("callanswer", "CALLS", "Answer unknown calls for me after 20 seconds", "call answering delay who favourites everyone");
        h("callanswer", "CALLS", "Answer by voice when it's quiet", "call answering voice held tested unknown numbers sms text default");
        h("companion", "DAY", "Turn on WhatsApp delete", "whatsapp delete promotional off default phone test switch");
        h("shop", "MONEY", "Turn on add to cart", "add to cart off default phone test switch never buy pay");
        h("callanswer", "CALLS", "What did the last caller say", "call answering note caller said");
        h("callanswer", "CALLS", "Always text instead of answering", "call answering text sms silent quiet noisy mode");
        h("perms", "PHONE", "Fix my permissions", "permissions centre allow accessibility notification usage access overlay battery");
        h("dialer", "CALLS", "Make Jarvis my phone app", "default dialer phone app keypad in call screen samsung switch back");
        h("callnotes", "CALLS", "What did Ravi say on the call", "call notes");
        h("callfollow", "CALLS", "Turn off unknown caller questions", "unknown number caller save block skip after call");
        h("companion", "DAY", "Turn on companion mode", "companion messages whatsapp gmail sms record save new report");
        h("companion", "DAY", "What came on Gmail", "companion gmail whatsapp sms new messages today report");
        h("companion", "DAY", "Show my promotional messages", "promotional ads spam delete whatsapp clean up");
        h("companion", "DAY", "Add Flipkart to promotional", "promotional label sender not promotional");
        // ---- money
        h("money", "MONEY", "I spent 250 rupees on lunch", "expense add spending note");
        h("expenses", "MONEY", "How much did I spend on food", "expenses category month");
        h("billplan", "MONEY", "Plan my bills this month", "bills salary afford");
        h("billcards", "MONEY", "Any pending bills", "pending unpaid bills due this week my bills pay total recharge electricity mobile dth gas card pop-up");
        h("delivery", "DAY", "Any deliveries today", "delivery order parcel courier flipkart amazon arriving track");
        h("delivery", "DAY", "Where is my order", "track order parcel flipkart amazon meesho delivery status");
        h("shop", "MONEY", "Compare prices for poco m7", "compare shopping flipkart shopsy meesho blinkit list number pop-up add to cart only never buy");
        h("subscriptions", "MONEY", "What subscriptions do I have", "netflix renewals recurring");
        h("billcheck", "MONEY", "Did I pay the electricity bill", "paid check eb rent credit card");
        h("splitbill", "MONEY", "Split 2400 between Ravi, Priya and me", "share bill friends owe");
        h("dayplan", "MONEY", "Add 18 percent GST to 5000", "tax price total calculator");
        h("dayplan", "MONEY", "Remove GST from 1180", "tax price before");
        h("dayplan", "MONEY", "30 percent off 1200", "discount sale offer price");
        h("dayplan", "MONEY", "Tip on 850 at 10 percent", "restaurant bill");
        h("dayplan", "MONEY", "Note the price of rice 62 rupees a kilo at the market", "shopping grocery remember price save");
        h("dayplan", "MONEY", "What did I pay for rice last time", "shopping grocery price history compare");
        h("dayplan", "MONEY", "How much petrol for 120 km", "fuel trip cost mileage bike car");
        h("dayplan", "MONEY", "My bike gives 45 km per litre", "mileage fuel average");
        h("schemes", "MONEY", "Best interest scheme", "savings fd ppf post office deposit");
        // ---- health
        h("meds", "HEALTH", "Add my BP tablet at 8 am every day", "medicine tablet pill reminder");
        h("meds", "HEALTH", "Did I take my medicines today", "medicine tablet check");
        h("health.reminders", "HEALTH", "Remind me to drink water", "water hydration");
        // ---- memory
        h("vault", "MEMORY", "Save my PAN card", "documents vault papers numbers");
        h("vault", "MEMORY", "What's my PAN number", "documents vault papers numbers");
        h("vault", "MEMORY", "When does my car insurance expire", "vault documents renewal");
        h("memory", "MEMORY", "Where did I park", "car remember place kept");
        h("vocabulary", "MEMORY", "Learn the name Kaushik", "spelling contact name teach");
        // ---- answers and learning
        h("web", "ANSWERS", "What's the weather", "rain temperature forecast");
        h("web", "ANSWERS", "Who is the prime minister of India", "question fact wikipedia search");
        h("web", "ANSWERS", "Convert 5 km to miles", "unit currency dollars rupees metric");
        h("learning", "ANSWERS", "Teach me a Tamil word", "vocabulary learn daily word");
        h("wordquiz", "ANSWERS", "Quiz me on my words", "test vocabulary");
        h("learning", "ANSWERS", "Explain today's news simply", "headlines easy");
        h("vision", "ANSWERS", "Translate this sign", "camera foreign language");
        h("builtin:joke", "ANSWERS", "Tell me a joke", "funny laugh");
        // ---- Tamil
        h("tamil-times", "TAMIL", "What is the Tamil date today", "panchang calendar");
        h("tamil-times", "TAMIL", "When is Rahu kalam", "inauspicious time panchang");
        h("tamil-times", "TAMIL", "Tamil Nadu holidays", "festival public holiday");
        // ---- phone
        h("builtin:torch", "PHONE", "Turn on the flashlight", "torch light");
        h("phonehealth", "PHONE", "How's my phone", "health storage battery slow");
        h("phonehealth", "PHONE", "What's draining my battery", "power apps");
        h("phonehealth", "PHONE", "Free up space", "storage cache clean");
        h("irremote", "PHONE", "Turn off the TV", "remote ir ac");
        h("screen", "PHONE", "Read the screen", "accessibility text aloud");
        h("shortcuts", "PHONE", "When I say good night, turn on DND and set an alarm for 6", "shortcut routine custom phrase");
        // ---- places
        h("leave", "PLACES", "When should I leave", "leave time travel traffic meeting airport");
        h("places", "PLACES", "Navigate to Chennai airport", "directions maps route drive");
        h("places", "PLACES", "Where am I", "location area current");
        h("places", "PLACES", "Take me home", "navigate go back");
        // ---- safety
        h("voiceid", "SAFETY", "Learn my voice", "voice lock speaker recognition");
        h("lockscreen", "SAFETY", "Read messages on the lock screen", "locked phone");
        h("callscreen", "SAFETY", "Silence spam calls", "block unknown callers");
        h("datareview", "SAFETY", "What do you remember about me", "privacy data saved delete forget see what you keep");
        h("datareview", "SAFETY", "What did you not understand", "misses teach me your phrases");
        h("datareview", "SAFETY", "Can you read Tamil", "what is tested capabilities");
        // ---- media
        h("onthisday", "MEDIA", "On this day", "photos memories past");
        h("music", "MEDIA", "Play Ilaiyaraaja on YouTube", "music songs play");
        h("media", "MEDIA", "Pause the music", "stop resume next song");
        h("voicetone", "PHONE", "Use a female voice", "voice tone deep calm cheerful soft fast male female pitch offline");
        h("hud", "PHONE", "Use the HUD look", "look hud technical friendly buddy mascot main screen theme");
        h("voicetone", "PHONE", "Speak in a deep voice", "voice tone deep calm cheerful soft fast male female");
        h("talklevel", "PHONE", "Talk less", "talk level quiet short answers less chatty brief");
        h("talklevel", "PHONE", "Be more chatty", "talk level chatty fuller answers talkative normal");
        h("ttsvoices", "PHONE", "Open neural voices", "neural tts voice tamil english hindi indian offline download");
        h("music", "MEDIA", "Play a happy song", "music songs mood tamil youtube sad romantic workout devotional party focus calm");
        h("music", "MEDIA", "Play Kadhal Kadhal on YouTube", "music songs youtube search");
        h("music", "MEDIA", "Play some romantic songs", "music mood tag label favourite romantic");
        // batch 18: music engine effects (match while Jarvis's music plays; equalizer/karaoke phrases always)
        x("music", "set equalizer to tamil melody", "karaoke mode on", "quick karaoke");
        no("music", "turn up the volume", "volume, not the music engine");
        no("music", "set an alarm for ten", "alarms");
        no("music", "repeat after me", "not repeat-song");
        // batch 18: play groups (group-dependent phrases need a stored group, so only the store-free phrases are x rows)
        x("playlists", "create a group called Workout", "make a new play group named Car", "start a playlist called Dance", "new group named Gym");
        x("playlists", "list my play groups", "show my play groups", "list my playlists");
        no("playlists", "list my groups", "contact groups stay with group messages");
        no("playlists", "play a happy song", "a mood, not a group; the music feature keeps it");
        no("playlists", "play songs on youtube", "YouTube search, the music feature");
        no("playlists", "play the radio", "radio, the radio feature");
        no("playlists", "add milk to my shopping list", "the shopping list, not a group");
        no("playlists", "remove milk from my shopping list", "the shopping list, not a group");
        no("playlists", "add a reminder to call mum", "reminders");
        h("playlists", "MEDIA", "Create a group called Workout", "playlist group workout songs");
        h("playlists", "MEDIA", "List my play groups", "playlist group list");
        // batch 18: music player screen
        x("musicui", "open music player", "open my music player", "show my music", "open my songs", "open play groups", "open equalizer");
        no("musicui", "show sound settings", "the phone's sound settings page");
        no("musicui", "play music", "not a screen opener");
        no("musicui", "open spotify", "another app");
        no("musicui", "open youtube music", "another app");
        no("musicui", "open settings", "settings");
        no("musicui", "volume up", "volume");
        h("musicui", "MEDIA", "Open music player", "music player screen songs groups equalizer");
        // batch 18: karaoke copies
        x("karaoke", "download the karaoke model", "karaoke status", "clear karaoke cache", "make karaoke version of this song");
        no("karaoke", "play songs on youtube", "music");
        no("karaoke", "turn on karaoke", "the music engine turns karaoke on");
        no("karaoke", "clear the cache", "device cleaning, not karaoke");
        // ---- friend
        h("friend", "FRIEND", "I'm sad", "feel unhappy low down");
        h("friend", "FRIEND", "Talk to me", "chat bored lonely");
        h("friend", "FRIEND", "I have an interview tomorrow", "exam life event remember follow up");
        h("friend", "FRIEND", "I got promoted", "celebrate happy good news win passed job");
        h("friend", "FRIEND", "Cheer me up", "joke music");
        h("friend", "FRIEND", "Be more casual", "tone formal friendly style");
        h("friend", "FRIEND", "Call me Chief", "nickname name");
        h("friend", "FRIEND", "What's going on in my life", "events remembered");
        // ---- developer (devkit)
        h("devkit", "DEV", "Log work: fixed the login bug", "work log timesheet stand-up standup");
        h("devkit", "DEV", "Give me my stand-up", "standup scrum yesterday today blockers");
        h("devkit", "DEV", "Add task: review Ravi's PR, high priority, by Friday", "ticket todo task");
        h("devkit", "DEV", "What's on my plate", "tasks open tickets");
        h("devkit", "DEV", "What is HTTP 502", "status code error cheat sheet");
        h("devkit", "DEV", "Git command to undo the last commit", "git cheat sheet revert reset");
        h("devkit", "DEV", "Convert 255 to hex", "binary decimal base converter");
        h("devkit", "DEV", "Explain cron 0 9 * * 1", "schedule crontab");
        h("devkit", "DEV", "Is GitHub down", "service status outage");
        h("devkit", "DEV", "Latest version of okhttp", "library maven npm pypi release");
        h("devkit", "DEV", "Start a pomodoro on the login bug", "focus timer break");
        h("devkit", "DEV", "End my work day", "summary wrap up");
        // ---- trader
        h("trader", "TRADE", "Tell me when Reliance crosses 3000", "price alert stock level");
        h("invest", "TRADE", "How is Reliance doing", "share price quote stock");
        h("invest", "TRADE", "How is the market", "nifty sensex bank nifty index");
        h("trader", "TRADE", "Top gainers and losers", "movers nifty 50");
        h("trader", "TRADE", "Which sectors are strong today", "sector breadth");
        h("trader", "TRADE", "International gold price", "silver crude oil dollar bitcoin wall street");
        h("markets", "TRADE", "Today's breakouts", "breakout stocks india us nifty 200 scanner information only");
        h("markets", "TRADE", "Gold rate today in Dubai", "gold silver india usa dubai estimate carat");
        h("markets", "TRADE", "Currency update", "rupee euro pound dirham yen singapore dollar index");
        h("world", "DAY", "Know your world", "news world breaking brief india tamil nadu markets");
        h("trader", "TRADE", "Log trade: bought 50 Tata Power at 410, stop loss 400, target 430", "journal buy sell entry");
        h("trader", "TRADE", "What is my win rate", "journal statistics trades");
        h("trader", "TRADE", "Position size capital 5 lakh risk 1 percent entry 410 stop loss 400", "risk calculator quantity");
        h("trader", "TRADE", "SIP of 5000 a month at 12 percent for 10 years", "mutual fund calculator returns compounding");
        h("trader", "TRADE", "NSE holidays", "market closed trading holiday");
        h("trader", "TRADE", "When is the Nifty expiry", "weekly monthly derivatives");
        h("invest", "TRADE", "Add Infosys to my watchlist", "follow stocks list");
        h("invest", "TRADE", "I bought 10 TCS at 3500", "portfolio holdings record");
        h("invest", "TRADE", "Any dividends coming", "ex date yield");
        h("trader", "TRADE", "Turn on the market close brief", "open note daily evening");
        // ---- simple mode
        h("easy", "EASY", "Speak simply", "easy words slow");
        h("easy", "EASY", "Show big buttons", "simple home screen large icons");
        h("easy", "EASY", "Explain this letter", "paper bill medicine notice camera read");
        h("easy", "EASY", "Is this message a scam", "cheat fraud link otp lottery");
        h("easy", "EASY", "How do I send money", "gpay phonepe upi step by step recharge gas video call");
        h("easy", "EASY", "I gave 500 for 380 how much change will I get", "balance shop sums");
        h("easy", "EASY", "The money lender gives 10000 at 3 percent per month for 6 months how much interest", "loan interest sums");
        h("easy", "EASY", "How do I get a ration card", "aadhaar pan pension government scheme papers");
        h("guard:EMERGENCY_NUMBER", "EASY", "Emergency numbers", "helpline police ambulance 112 cyber crime senior citizen");
        h("easy", "EASY", "Who sent the last message", "sms sender");

        // ======== examples per feature (registry order), on top of their help lines ========
        x("safety_sos", "send sos", "send an sos", "call for help", "its an emergency");
        x("safety_torch_sos", "blink sos", "torch sos", "flash sos with the torch");
        x("survival", "why did you stop", "when did you stop", "run a health check", "Jarvis health check", "is the wake word working", "are you listening");
        x("voiceid", "learn my voice", "turn off voice lock", "voice lock on", "train my voice");
        x("cards", "show that again", "watchlist details", "show pop-ups again", "show me the details", "stop showing pop-ups", "show my portfolio in detail");
        x("friend", "talk to me", "call me Chief", "I got promoted", "be more casual", "stop friend nudges", "I'm bored", "forget about the gym");
        x("easy", "speak simply", "show big buttons", "is this message a scam", "who sent the last message", "what does this message mean", "change for 500 if the bill is 380", "turn off simple mode");
        x("easy", "how do I apply for a ration card"); // P5 2026-12-02: phrases the feature list found missing
        x("persona", "I'm a trader", "give me a tour", "keep it simple", "tip of the day", "I'm a developer", "what can you do", "show me something new", "how do I ask you to log my work");
        x("dayplan", "plan the rest of my day", "plan tomorrow", "recap my day", "anything I forgot", "30 percent off 1200", "add 18 percent GST to 5000", "forget the price of rice");
        x("dayplan", "note the price of rice 62 rupees a kilo", "tip on 850"); // P5 2026-12-02: phrases the feature list found missing
        x("shop", "my cards", "I want a burger", "best biryani near me", "what offers on Swiggy", "which card should I use", "buy my grocery list on Blinkit",
                "search poco m8 on amazon", "is the poco m8 cheaper on amazon", "compare prices for poco m7", "cheapest milk"); // batch 12 B4: Amazon is a shop platform (open-only stub)
        x("shop", "turn on add to cart", "turn off add to cart", "is add to cart on", "stop adding to the cart"); // batch 15 D6: off by default until phone-tested
        x("lockscreen", "read messages on the lock screen", "what can you do on the lock screen", "stop reading messages on the lock screen", "is lock screen reading on");
        x("shortcuts", "what shortcuts do I have", "list my shortcuts", "delete all my shortcuts", "change the good night shortcut");
        x("understand", "start guessing", "what have you learned", "forget what I taught you", "forget my learned phrases", "stop guessing what I mean");
        x("vocabulary", "learn the name Kaushik", "learn a new name", "teach you a new name", "unlearn ezhil");
        x("vault", "save my PAN card", "delete my passport details", "when does my car insurance expire", "save my aadhaar", "save my rc book");
        x("profile", "my name is Arun", "update my email", "where do i live", "what is my address", "my blood group is unknown");
        x("nicknames", "call Lakshmi Kumar as Amma", "who is amma", "who is my wife", "my wife is Priya");
        x("callnotes", "stop asking after calls", "add a note from my last call", "what did Ravi say on the call", "read my call notes");
        x("callfollow", "turn off unknown caller questions", "turn on unknown caller questions", "stop asking me about unknown numbers", "start asking me about unknown callers");
        x("groupmsg", "family group means Kutty Family", "tell the family group I'll be late", "list my whatsapp groups", "which groups do you know");
        x("autodecline", "stop declining", "decline calls till 5 except Amma", "if anyone calls in the next hour text them I'm in a meeting", "take calls again");
        x("callscreen", "that was spam", "silence spam calls", "turn on call screening");
        x("callanswer", "turn on call answering", "stop answering calls", "is call answering on", "answer unknown calls for me after 20 seconds",
                "answer everyone except favourites", "can you answer calls for me", "how did the last answered call go", "what did the last caller say");
        x("dialer", "make Jarvis my phone app", "switch back to Samsung phone", "is Jarvis my phone app", "open the dialer", "set Jarvis as my default dialer");
        x("callanswer", "always text instead of answering", "answer by voice when it's quiet", "text instead of answering calls");
        x("callanswer", "turn on voice call answering", "stop answering by voice", "turn off voice call answering", "don't answer unknown calls by voice"); // batch 15 D1: voice held for unknown numbers until phone-tested
        x("family", "who haven't I called lately", "check in with Appa every week", "remind me if I haven't called Amma in 3 days", "show my check ins");
        x("comms.calllog", "when did I last call Ravi", "missed calls", "who called me", "did anyone call me");
        x("email-compose", "reply to this email", "write an email to hr", "send an email to ravi about meeting at 3");
        x("missed", "catch me up", "what did I miss", "fill me in", "did anyone call me while I was away");
        x("digest", "digest now", "stop the digest", "give me a daily digest at 8 am", "daily digest off");
        x("meetingprep", "turn off meeting prep", "prep me for my next meeting", "meeting prep now", "turn on meeting prep");
        x("learning", "quick quiz", "daily word at 8", "explain today's news simply", "teach me a Tamil word", "teach me a word");
        x("comms.otp", "read my otp", "what's my otp", "repeat the otp", "did i get an otp");
        x("autoreply", "auto reply to Amma and Ravi while I'm driving", "stop auto reply", "is auto reply on", "turn on auto reply");
        x("schedmsg", "remind Ravi in 3 days about the payment", "schedule a message to Ravi", "show my scheduled messages", "cancel the message to Ravi");
        x("triggers", "this is my car Bluetooth", "which Bluetooth devices do I have", "when I connect to my car start driving mode", "remind me to buy milk when I connect to the car Bluetooth");
        x("comms.modes", "I'm busy", "I'm driving", "busy mode on", "driving mode on");
        x("focusfilter", "focus mode for 2 hours", "only important notifications", "is focus mode on", "hold my notifications");
        x("voicenote", "send Amma a good-night voice message on Telegram", "send a birthday voice note", "send a congratulations voice note to ravi");
        x("recorder", "stop recording", "record my voice", "start recording", "play my voice note");
        x("followups", "what am I waiting for", "remind me if Ravi doesn't send the document by Friday", "what did i promise", "who owes me");
        x("geo", "remind me to buy milk when I reach home", "this is my gym", "my office is here", "place reminders");
        x("devkit", "log work: fixed the login bug", "give me my stand-up", "what's on my plate", "is GitHub down", "end my work day", "255 to hex", "my tasks", "what are my tasks");
        x("health.reminders", "remind me to drink water", "cancel the reminder to drink water", "how did i sleep", "my bedtime is 11", "set a step goal");
        x("routines.hourly", "tell me the time every hour", "announce the time every hour", "stop hourly announcements", "turn off the hourly chime");
        x("alarms.list", "what alarms do I have", "when is my next alarm", "list my alarms", "do i have any alarms");
        x("routines.list", "my reminders", "show my reminders", "list my reminders", "clear my reminders");
        x("routines.recurring", "remind me to take my BP tablet every day", "remind me every day at 8 am to take medicine", "remind me every hour to stretch", "remind me every monday to pay rent");
        x("meds", "add my BP tablet at 8 am every day", "did I take my medicines today", "list my medicines", "add a medicine", "i had my tablet");
        x("worldclock", "what time is it in London", "time in sydney", "london time", "what is 9 am in tokyo");
        x("datemath", "when is diwali", "when is pongal", "what day is tomorrow", "what date is next friday");
        x("stopwatch", "start a stopwatch", "stop the stopwatch", "pause the stopwatch", "resume stopwatch");
        x("focus", "start pomodoro", "stop focus mode", "end the pomodoro", "start focus mode");
        x("fundamentals", "PE of Infosys", "analyse my portfolio", "fundamentals of Infosys", "is Tata Power's debt high", "promoter holding in Adani Ports");
        x("fundamentals", "compare TCS and Infosys", "market cap of ITC"); // P5 2026-12-02: phrases the feature list found missing
        x("trader", "top gainers", "nifty expiry", "market holidays", "international gold price", "which sectors are strong", "tell me when Reliance crosses 3000", "dollar rate");
        x("trader", "position size", "SIP of 5000 at 12 percent for 10 years", "any IPO open", "log trade"); // P5 2026-12-02: phrases the feature list found missing
        x("markets", "today's breakouts", "breakout stocks in India", "US breakout stocks", "gold rate today in Dubai", "gold price in India", "silver rate in Dubai", "gold and silver rates in India today", "22 carat gold rate", "currency update", "rupee against the euro", "euro rate today", "refresh the market data", "stop the market scans");
        x("world", "know your world", "what's the breaking news", "news from Tamil Nadu", "Tamil Nadu news", "India news", "world news", "today's brief", "what happened today", "turn off breaking news alerts", "turn off the evening world brief");
        x("tamil-times", "what is the Tamil date today", "when is Rahu kalam", "Tamil Nadu holidays", "next holiday", "good time today");
        x("rain_alerts", "rain alerts on", "turn on rain alerts", "turn off rain alerts", "are rain alerts on");
        x("wishes", "whose birthday is today", "send Ravi a birthday wish", "upcoming birthdays", "send a birthday wish");
        x("birthdays", "when is Ravi's birthday", "priya's birthday", "what day is ravi's birthday");
        x("splitbill", "Ravi paid me back", "split 2400 between Ravi, Priya and me", "split the bill", "do I owe anyone");
        x("schemes", "best interest scheme", "my FD gives 6.5 percent", "where should I keep 1 lakh for 1 year", "best FD rates");
        x("invest", "how is Reliance doing", "add Infosys to my watchlist", "any dividends coming", "any investment ideas", "how is the market", "I bought 10 TCS at 3500");
        x("billplan", "plan my bills this month", "can I afford my bills", "my salary comes on the 1st", "which bill should I pay first");
        x("billcards", "any pending bills", "what bills are pending", "do I have any bills to pay", "show my unpaid bills", "which bills are unpaid",
                "any pending electricity bills", "bills to pay", "when is my recharge due", "is my recharge due", "when do I need to recharge",
                // P16a bills merge: one answer for every general bills phrase, with or without a time
                "any bills due", "my bills", "pay my bills", "upcoming bills", "bill due dates", "any bills due this week",
                "what bills are due this week", "what do I need to pay this week", "any bills due tomorrow", "what bills are due next week",
                "what bills are due this month", "any pending bills this week", "what do I have to pay");
        x("subscriptions", "what subscriptions do I have", "stop tracking Netflix", "how much do I spend on subscriptions", "my subscriptions", "I cancelled Spotify");
        x("billcheck", "did I pay the rent", "did I pay the EB bill", "did i pay my loan emi", "Did I pay the electricity bill");
        x("pay", "pay Ravi 200", "pay amma 250", "send ravi 200");
        x("payguard", "why can't I pay in GPay", "why cant i pay in phonepe", "payment app not working", "gpay not working",
                "why is paytm not working", "step aside for payment apps", "turn on step aside", "stop stepping aside",
                "is step aside on", "that app is a payment app", "why won't it let me pay on phonepe");
        x("perms", "fix my permissions", "check my permissions", "open the permissions centre", "which permissions are missing");
        x("payguard", "turn screen reading back on automatically", "dont turn screen reading back on automatically", "turn off automatic screen reading");
        x("companion", "turn on companion mode", "turn off companion mode", "companion report", "what came on Gmail", "SMS messages today",
                "check my WhatsApp new messages", "add this to promotional", "add Flipkart to promotional", "Flipkart is not promotional",
                "show my promotional messages", "stop saving my messages", "delete all my saved messages", "delete everything older than a week",
                "keep my messages for two weeks");
        x("companion", "turn on whatsapp delete", "turn off whatsapp delete", "is whatsapp delete on", "whatsapp delete on"); // batch 15 D6: off by default until phone-tested
        x("companion", "companion full report"); // P5: the dues report is spoken inside it ("full report" alone is companion's only while the mode is on)
        no("companion", "what do I need to pay this week", "billcards' one bills answer (P16a); dues are only spoken in the companion full report");
        x("plan", "what's my data balance", "how much data is left", "my talktime", "main balance", "my plan validity", "what's my talktime balance");
        x("ledger", "what's my balance", "show my messages", "sort my messages", "did my salary come", "open my money book", "any spam messages today",
                "check my money book", "any double entries");
        x("ledger", "show my last 5 transactions"); // P5 2026-12-02: phrases the feature list found missing
        x("sheets", "show my income and spends", "open my money sheet", "export my spends to Excel", "share my money sheet", "show my app usage hours", "export my app usage to Excel", "how many hours did I use Instagram this week");
        x("expenses", "where did my money go", "how much did I spend on food", "how much did I really spend this month", "spending summary", "am i overspending");
        x("billdue", "when is my emi due", "stop bill alerts", "when is my electricity bill due", "what's my electricity bill due date");
        x("sms", "bank messages", "add my bank payments to expenses", "import my expenses");
        x("delivery", "any deliveries today", "what's being delivered today", "where is my order", "track my Flipkart order", "delivery heads up at 8 am", "turn off delivery alerts");
        x("money", "I bought milk for 50 rupees", "I spent 250 rupees on lunch", "my salary is 60000", "my balance this month");
        x("widget", "add the Jarvis widget to my home screen", "add a widget", "refresh my widget", "remove the widget");
        x("wakeword", "reset my wake word", "train my wake word", "tune hey jarvis to my voice");
        x("search", "search my notes for passport", "what did i say about the car loan", "what did i tell you about the keys", "did i write anything about ravi's wedding");
        x("lists", "show me my lists", "what's on my list", "mark milk as done", "clear grocery list", "check off milk");
        x("memory", "where did I park", "forget my notes", "forget that my locker number is 42", "forget my locker number");
        x("ai", "download the ai", "set up on device ai", "install the offline ai model", "ask the ai write a birthday wish for my sister");
        x("inbox", "go through my WhatsApp messages", "open WhatsApp and go through my chats", "go through my Gmail", "go through my Telegram messages");
        x("mailsweep", "check my email", "check my emails", "check my mail", "read my emails", "check Gmail and Outlook", "any new email", "do I have any new mail", "sweep my inbox");
        x("whatsapp", "analyse my WhatsApp messages", "whatsapp summary", "what's on WhatsApp", "any new whatsapp messages");
        x("chatread", "read this chat", "read my WhatsApp chat with Ravi", "read the chat");
        x("readaloud", "read that email", "read my last WhatsApp message from Ravi", "read that message", "read the last text");
        x("screen", "read the screen", "read this page", "summarise this", "read it to me");
        x("diary", "read my diary", "how was my week", "start the journal", "dear diary today was good");
        x("morning", "stop the morning check in", "resume morning check ins", "no more morning greetings", "morning greetings on");
        x("wordquiz", "quiz me on my words", "word quiz", "revise my words", "vocabulary quiz");
        x("habits", "my habits", "habit tracker", "how are my habits going", "track a new habit walking");
        x("docscan", "create a pdf", "scan this to pdf", "scan this document and save it", "make a pdf of this page");
        x("onthisday", "on this day", "my memories from this day", "what was I doing this day last year", "stop the on this day mentions");
        x("photos", "photos of the beach", "find pictures of my dog", "show photos from last Sunday");
        x("vision", "translate this sign", "read this text", "scan a QR code", "scan and pay");
        x("translate", "translate this to tamil", "translate to Hindi", "how do I say thank you in Tamil");
        x("dictionary", "teach me a new word", "define ubiquitous", "spell necessary", "word of the day", "opposite of brave");
        x("leave", "when should I leave", "should i leave now", "when should i leave for the office");
        x("places", "where am I", "take me home", "navigate to Chennai airport", "atm near me");
        x("phonehealth", "how's my phone", "free up space", "what's draining my battery", "unused apps", "clear cache", "phone health check");
        x("irremote", "turn off the TV", "TV volume up", "turn off the AC", "does my phone have an IR blaster");
        x("device_status", "battery health", "network status", "is my phone hot", "stop dnd");
        x("phone", "order biryani on Swiggy", "book a cab", "nfc off", "turn on hotspot");
        x("media", "next song", "pause the music", "resume music", "previous song");
        x("voicetone", "speak in a deep voice", "use a female voice", "use a male voice", "sound more cheerful", "speak softly",
                "sound calm", "use the fast voice", "what voices do you have", "open voice tone settings");
        x("hud", "use the hud look", "use the friendly look", "switch to the technical look", "use the buddy look");
        x("music", "play song", "play a happy song", "play some sad songs", "play my workout songs", "play songs by Anirudh",
                "play Kadhal Kadhal on YouTube", "play ilaiyaraaja on youtube music");
        x("knowledge", "read it all", "tell me more", "keep going", "read more");
        x("recall", "what did i say", "what was my last question", "what did I ask you earlier");
        x("comms.contacts", "what's Amma's number", "what is Ravi's number", "save 98765 43210 as murugan");
        x("briefing", "brief me", "morning brief", "daily briefing", "what's my day like");
        x("builtin:notifications", "any new Telegram messages");
        x("talklevel", "talk less", "be more chatty", "normal talk level", "what's your talk level", "you talk too much",
                "set talk level to chatty", "open talk level settings"); // batch 17 (P16c): one talk level, quiet / normal / chatty
        x("ttsvoices", "open neural voices", "download tamil neural voice", "neural voice status", "use neural voice", "use system voice");
        x("builtin:voice", "talk normally"); // batch 17: speed reset, and the talk level back to normal (not talklevel)
        x("builtin:voice", "reset your voice", "change your voice"); // P5 2026-12-02: phrases the feature list found missing (built-in, not voicetone)
        x("health", "I'm stressed", "help me relax", "step count");
        x("device", "go back", "go home", "power menu", "screen off");
        x("tamil-wisdom", "next kural", "say a proverb", "Thirukkural 100", "kural number 391");
        x("games", "quiz me", "I'm feeling bored", "Tamil quiz", "roll a d20");
        x("practice", "practice english", "pronunciation practice", "improve my english", "speaking practice");
        x("media-play", "tamil fm", "Radio Mirchi", "kiss fm", "play tamil radio");
        x("flight", "what went wrong today", "that was wrong", "weekly usage report", "wipe all logs");
        // Batch 12 C4 (decision 17/18, owner NEEDS 2): the data review, registered before FriendFeature.
        x("datareview", "what do you remember about me", "what data do you have about me", "what have you saved about ravi",
                "forget everything about last week", "delete everything from yesterday", "forget the last 3 days", "delete my work log",
                "forget everything about me", "delete all my data", "what did you not understand this week", "teach this",
                "add this to the test list", "wipe the test list", "clear the misses", "how many phrases are in the test list",
                "can you read tamil", "can you understand tamil", "can you speak tamil", "do price alerts work");

        // ======== must-not-trigger: neighbours named in FeatureRegistry's notes and in the routing suites ========
        // Batch 12 C5 (decision 22, voice V7): the slow repeat route step
        bug("C5-slow", "say it again more slowly", "builtin:voice", "builtin:repeat");
        bug("C5-slow", "say that again slowly", "web", "builtin:repeat");
        no("builtin:repeat", "speak slower", "a lasting speed change, not a repeat");
        no("builtin:repeat", "what is a slow loris", "a question");
        no("datareview", "forget my locker number", "memory's");
        no("datareview", "what do you remember", "memory's");
        no("datareview", "forget everything", "memory's");
        no("datareview", "forget my interview", "friend's");
        no("datareview", "forget about my mother", "friend's");
        no("datareview", "forget everything about my life", "friend's");
        no("datareview", "what do you remember about my life", "friend's");
        no("datareview", "forget my blood group", "profile's");
        no("datareview", "forget all my price notes", "dayplan's");
        no("datareview", "forget my bike mileage", "dayplan's");
        no("datareview", "forget what i taught you", "understand's, BUG-29");
        no("datareview", "forget about the gym", "friend's, BUG-13");
        no("datareview", "forget the word kaushik", "vocabulary's");
        no("datareview", "forget the nickname amma", "nickname's");
        no("datareview", "delete all reminders", "reminder list");
        no("datareview", "delete the last expense", "money's");
        no("datareview", "clear my shopping list", "lists'");
        no("datareview", "delete my passport details", "vault's");
        no("datareview", "what did i miss", "missed");
        no("datareview", "what do you know about messi", "web");
        no("datareview", "what do you know about black holes", "web");
        no("survival", "phone health check", "stays the phone-health feature's (registry note)");
        no("friend", "I'm stressed", "registry note: never takes \"I'm stressed\"");
        no("friend", "I'm feeling bored", "registry note: never takes \"I'm feeling bored\"");
        no("friend", "what is the capital of France", "a fact question");
        no("dayplan", "brief me", "briefing's (registry note)");
        no("dayplan", "what is gst", "BUG pattern: a definition question is a web answer");
        no("dayplan", "18 percent of 2500", "plain arithmetic is a web answer");
        no("dayplan", "how much is 18 percent of 2500", "plain arithmetic is a web answer");
        no("shop", "order biryani on Swiggy", "stays the phone feature's (registry note)");
        no("shop", "what is a credit card", "a definition question");
        no("shop", "add 2 eggs to my shopping list", "lists: a number without 'to the cart' is a quantity");
        no("shop", "add milk to my shopping list", "lists");
        no("callanswer", "turn on whatsapp delete", "companion");
        no("shop", "turn on whatsapp delete", "companion");
        no("companion", "turn on add to cart", "shop");
        no("shop", "add milk to the cart", "no fresh search: the add-to-cart switch must not take item adds");
        no("companion", "delete my whatsapp chat with Ravi", "not a switch phrase: WhatsApp delete is only reached through the promotional flow");
        no("shop", "number 2", "a bare number is only an answer inside the shop's own question");
        no("persona", "I am a teacher", "not a persona");
        no("persona", "help me with my homework", "not the help screen");
        no("persona", "what do I say to my boss", "not \"how do I ask you\"");
        no("understand", "forget my locker number", "memory's (BUG-29 counterpart)");
        no("memory", "forget what I taught you", "BUG-29");
        no("memory", "forget about the gym", "BUG-13");
        no("learning", "teach me a new word", "dictionary's (registry note)");
        no("devkit", "start pomodoro", "bare pomodoro stays Focus's (registry note)");
        no("devkit", "add milk to my to do list", "to-do list phrases pass by (registry note)");
        no("devkit", "what is the time", "not a developer question");
        no("fundamentals", "how is TCS doing", "keeps invest (registry note)");
        no("fundamentals", "TCS share price", "keeps its owner (registry note)");
        no("fundamentals", "when are TCS results", "trader's (registry note)");
        no("trader", "tamil nadu holidays", "TamilTimes'");
        no("trader", "I bought milk for 50 rupees", "money's");
        no("markets", "gold rate today", "bare gold rate stays with the web answer (local shop rates)");
        no("markets", "gold price in Chennai", "city shop rates: web answer");
        no("markets", "international gold price", "trader: international spot");
        no("markets", "dollar rate", "trader (BUG-35)");
        no("markets", "how is the rupee doing", "trader: USD/INR");
        no("markets", "tell me when gold crosses 70000", "price alert: trader");
        no("markets", "convert 5 dollars to rupees", "web converter");
        no("markets", "what is a breakout", "knowledge question, not the scanner");
        no("markets", "I bought gold for 5000 rupees", "money / expense note");
        no("tamil-times", "market holidays", "BUG-pattern: must not become Tamil Nadu holidays (registry note)");
        no("tamil-times", "NSE holidays", "trader's");
        no("billplan", "any bills due this week", "billcards' one bills answer (P16a)");
        no("ledger", "what's my data balance", "BUG-26");
        no("ledger", "read my messages", "notification check (registry note)");
        no("ledger", "how much did I spend on food", "expenses' (registry note)");
        no("sheets", "how much did I spend on food", "expenses' phrase");
        no("sheets", "show my expenses", "money's report");
        no("sheets", "how many hours did I use instagram today", "health's screen time (today/yesterday)");
        no("sheets", "what is my screen time", "health");
        no("sheets", "open my money book", "ledger's screen");
        no("sheets", "export my contacts to excel", "not money or app usage");
        no("sheets", "how many hours did I sleep this week", "sleep coach");
        no("plan", "what's my balance", "BUG-26 counterpart: bank balance is ledger's");
        no("plan", "turn on mobile data", "the built-in data switch");
        no("money", "what's my talktime balance", "BUG-26");
        no("lists", "I bought milk for 50 rupees", "an expense (registry note)");
        no("phone", "volume up", "the built-in volume");
        no("irremote", "volume up", "plain volume stays the phone's (registry note)");
        no("inbox", "analyse my WhatsApp messages", "the WhatsApp round-up (registry note)");
        no("whatsapp", "go through my WhatsApp messages", "inbox opens WhatsApp (registry note)");
        no("comms.calllog", "did anyone call me while I was away", "BUG-22: missed");
        no("missed", "did anyone call me", "plain call-log question stays comms.calllog (BUG-22 note)");
        no("schedmsg", "remind me to call Amma at 6", "\"remind me\" is left alone (registry note)");
        no("alarms.list", "set an alarm for 6 am", "setting alarms stays built-in (registry note)");
        no("alarms.list", "cancel my 6 am alarm", "BUG-3/34: built-in alarm cancel");
        no("routines.list", "cancel my 6 am alarm", "BUG-34");
        no("health.reminders", "what alarms do I have", "BUG-34");
        no("games", "I'm stressed", "health's");
        no("health", "I'm feeling bored", "games'");
        no("media", "next channel on tv", "neighbour");
        no("media-play", "play the next song", "media control");
        no("mailsweep", "check my email from Ravi", "a sender: the built-in email reader");
        no("mailsweep", "read my latest email", "one email: the built-in email reader");
        no("mailsweep", "check my emails today", "a date range: the built-in email reader");
        no("mailsweep", "check my gmail", "one app named: the built-in email reader (asks which account)");
        no("mailsweep", "go through my gmail", "inbox's walk");
        no("mailsweep", "check my unreplied emails", "inbox's walk");
        no("mailsweep", "reply to Ravi's email saying ok", "email-compose / EmailFlow reply");
        no("mailsweep", "any new whatsapp messages", "whatsapp's");
        no("mailsweep", "read that email", "readaloud's");
        no("hud", "use a female voice", "voicetone");
        no("hud", "how do I look", "not a look setting");
        no("hud", "be friendly", "persona");
        no("hud", "the hud of the car is broken", "not a command");
        no("voicetone", "talk faster", "speed is owned by SpeechProcessor");
        no("voicetone", "speak slower", "speed is owned by SpeechProcessor");
        no("voicetone", "say that again slowly", "owned by ReplyPost/SpeechProcessor");
        no("voicetone", "speak normally", "speed reset is builtin:voice");
        no("talklevel", "be quiet", "a stop word (BargeInGuard), never a talk level");
        no("talklevel", "shut up", "a stop word");
        no("talklevel", "talk normally", "builtin:voice (speed reset; it also puts the talk level back to normal)");
        no("talklevel", "talk more about cricket", "a question, not a setting");
        no("talklevel", "speak softly", "voicetone preset");
        no("talklevel", "be more casual", "friend tone");
        no("talklevel", "tell me more", "knowledge");
        no("talklevel", "quieter", "volume");
        no("voicetone", "play a calm song", "music");
        no("voicetone", "play some soft songs", "music");
        no("voicetone", "learn my voice", "voiceid");
        no("voicetone", "record my voice", "recorder");
        no("voicetone", "send a voice message", "voicenote");
        no("ttsvoices", "install tamil voice", "system voice installer in SpeechProcessor");
        no("ttsvoices", "use a female voice", "voicetone");
        no("ttsvoices", "download the AI", "ai");
        no("music", "play tamil fm", "radio (media)");
        no("music", "play the news", "news");
        no("music", "play a quiz", "games");
        no("music", "play chess", "games");
        no("music", "play my voice note", "voice notes");
        no("music", "stop the radio", "radio (media)");
        no("music", "play anirudh songs on spotify", "named app (media)");
        no("music", "stop the stopwatch", "stopwatch");
        no("geo", "remind me to call Amma at 6", "timed reminder is built-in");
        no("routines.recurring", "remind me to call Amma at 6", "one-off reminder is built-in");
        no("nicknames", "call Ravi", "a call");
        no("groupmsg", "what's my blood group", "profile's");
        no("vault", "what's my locker number", "memory's");
        no("translate", "what does this message mean", "easy's");
        no("dictionary", "how do I say thank you in Tamil", "translation");
        no("knowledge", "tell me a joke", "the joke");
        no("places", "where did I park", "memory's");
        no("leave", "where am I", "places'");
        no("phonehealth", "how's the weather", "web");
        no("device_status", "what is my battery", "built-in battery");
        no("recall", "what did Ravi say on the call", "call notes");
        no("sms", "what's my balance", "ledger");
        no("billcards", "plan my bills this month", "billplan's");
        no("billcards", "can I afford my bills", "billplan's");
        no("billcards", "when does my recharge expire", "plan feature's validity answer");
        no("billcards", "what is my plan validity", "plan feature's");
        no("billcards", "when is my electricity bill due", "bill-due's one-bill date question");
        no("billcards", "when is my credit card bill due", "bill-due's");
        no("billcards", "did I pay the electricity bill", "billcheck's");
        bug("P22-bills-remind", "remind me to pay the pending bills", "sms", "billcards");
        no("billcards", "remind me to pay my bills tomorrow", "a timed reminder is the built-in's");
        no("billcards", "how much did I spend on bills", "expenses'");
        // P16a bills merge (batch 17): general bills phrases moved to billcards' one answer
        bug("P16a-bills", "any bills due", "sms", "billcards");
        bug("P16a-bills", "my bills", "sms", "billcards");
        bug("P16a-bills", "pay my bills", "sms", "billcards");
        bug("P16a-bills", "upcoming bills", "sms", "billcards");
        bug("P16a-bills", "any bills due this week", "billdue", "billcards");
        bug("P16a-bills", "bill due dates", "billdue", "billcards");
        bug("P16a-bills", "any bills due tomorrow", "billdue", "billcards");
        bug("P16a-bills", "what bills are due this week", "billplan", "billcards");
        bug("P16a-bills", "what do I need to pay this week", "billplan", "billcards");
        bug("P16a-bills", "what bills are due this month", "billplan", "billcards");
        no("sms", "any bills due", "billcards' one bills answer (P16a)");
        no("sms", "my bills", "billcards' (P16a)");
        no("sms", "pay my bills", "billcards' (P16a)");
        no("billdue", "any bills due this week", "billcards' (P16a); billdue keeps one named bill's date");
        no("billdue", "bill due dates", "billcards' (P16a)");
        no("billplan", "what bills are due this week", "billcards' (P16a); billplan keeps plan, afford, pay order, salary");
        no("billplan", "what do I need to pay this week", "billcards' (P16a)");
        no("billcards", "which bill should I pay first", "billplan's pay order");
        no("billcards", "what's my electricity bill due date", "bill-due's one-bill date question");
        no("billcards", "what bills did I pay last month", "a question about the past, not pending bills");
        no("dialer", "call Ravi", "a call");
        no("dialer", "open the camera", "an app open");
        no("dialer", "what is my phone number", "profile");
        no("dialer", "turn on call answering", "callanswer");
        no("callanswer", "make Jarvis my phone app", "dialer");
        no("callanswer", "answer the call", "the built-in call answer (singular)");
        no("callanswer", "take calls again", "autodecline");
        no("callanswer", "turn on call screening", "callscreen");
        no("callanswer", "what did Ravi say on the call", "callnotes");
        no("callanswer", "stop asking after calls", "callnotes");
        no("callanswer", "ask the caller who it is", "callscreen explains it can only text");
        no("callanswer", "pick up milk", "lists");
        no("delivery", "any bills due", "billcards' one bills answer (bills, not orders)");
        no("delivery", "order biryani on Swiggy", "shop / phone (ordering food is not tracking)");
        no("delivery", "where is my phone", "safety / find my phone");
        no("delivery", "track my steps", "health");
        no("delivery", "what's the delivery fee", "shop (a price question)");
        no("delivery", "any spam messages today", "ledger's money-book / promo count");
        no("delivery", "remind me to collect my parcel", "reminders");
        no("sms", "any deliveries today", "delivery (order tracking moved; SMS keeps bills and bank messages)");
        no("sms", "where is my order", "delivery (moved)");
        no("sms", "track my flipkart order", "delivery (moved)");
        no("expenses", "what's my balance", "ledger");
        no("splitbill", "split screen", "phone");
        no("pay", "pay attention", "not a payment");
        no("payguard", "pay Ravi 200", "a payment, UpiPayFeature's");
        no("payguard", "send money to Ravi", "UpiPayFeature's payment");
        no("payguard", "why cant i pay my electricity bill", "a bill question, not a payment app");
        no("payguard", "what is a payment app", "a definition, not the step-aside");
        no("payguard", "step aside", "bare phrase, not switched on by itself");
        no("payguard", "is github not working", "a status check, not a payment app");
        no("perms", "what is a permission", "a definition, not the centre");
        no("perms", "give me permission", "not about app permissions");
        no("perms", "turn on screen reading", "the accessibility switch, not the permissions list");
        no("payguard", "turn screen reading back on", "bare phrase, no automatic switch named");
        no("companion", "any new whatsapp messages", "WhatsApp round-up's");
        no("companion", "go through my gmail messages", "inbox walk-through's");
        no("companion", "what did i miss", "missed's");
        no("companion", "what's new", "the notification reader's unless companion mode is on");
        no("companion", "any new messages", "the notification reader's unless companion mode is on");
        no("companion", "how many promotional messages this week", "ledger's SMS promo count");
        no("companion", "any spam messages today", "ledger's");
        no("companion", "add milk to my shopping list", "lists");
        no("companion", "i need a companion", "friend / web");
        no("companion", "stop recording", "recorder");
        no("companion", "delete all my notes", "notes");
        no("callfollow", "stop asking after calls", "belongs to callnotes (after-call notes switch)");
        no("callfollow", "turn on call screening", "belongs to callscreen");
        no("callfollow", "block this number", "not a feature phrase: the block choice is only an answer to the after-call question");
        no("easy", "how do I make tea", "BUG-24: a how-to is a web answer");
        no("search", "what did I miss", "missed");
        no("briefing", "plan my day", "dayplan");
        no("world", "brief me", "briefing");
        no("world", "daily brief", "briefing");
        no("world", "morning brief", "briefing");
        no("world", "my brief", "briefing");
        no("world", "news", "web news answer");
        no("world", "today's news", "web news answer");
        no("world", "cricket news", "web news answer (topic)");
        no("world", "business news", "web news answer (topic)");
        no("world", "explain today's news simply", "learning");
        no("world", "what happened on this day", "knowledge history");
        no("world", "recap my day", "dayplan");
        no("world", "end of day summary", "dayplan");
        no("world", "breaking news about cricket", "topic search");
        no("world", "news brief", "briefing's topic rule");
        no("world", "tamil news", "web news answer");
        no("world", "what's the weather in Tamil Nadu", "web weather");
        no("voiceid", "what is my voice like", "neighbour");
        no("cards", "close the door", "no pop-up open");
        no("lockscreen", "lock the screen", "not the lock-screen setting");
        no("safety_sos", "what is an sos", "question");
        no("safety_torch_sos", "turn on the flashlight", "built-in torch");
        no("vocabulary", "learn my voice", "voice id");
        no("callscreen", "call Ravi", "a call");
        no("autodecline", "decline the invite", "not calls");
        no("focusfilter", "start pomodoro", "Focus");
        no("focus", "focus mode for 2 hours", "focus filter");
        no("stopwatch", "stop the music", "media");
        no("worldclock", "what time is it", "built-in local time");
        no("datemath", "what is the date", "built-in date");
        no("wishes", "when is Ravi's birthday", "birthdays");
        no("birthdays", "whose birthday is today", "wishes");

        // ======== fixed routing bugs (BUG-1..35, .jarvis-work/BUGS.md): the phrase, what it wrongly reached, where it goes now ========
        // Not routing bugs, so not here: BUG-2/8 (speed question answers), 7 (service stopped), 10 (time left: only while a timer runs),
        // 12/15 (reply content), 14/20/23/25/30/32 (modal and follow-up state), 19 (follow-up frame), 21/22 lock-screen halves (LockGate).
        bug("BUG-1", "speak normally", "web", "builtin:voice");
        bug("BUG-1", "normal speed", "web", "builtin:voice");
        bug("BUG-1", "reset your speed", "web", "builtin:voice");
        bug("BUG-3", "cancel my 6 am alarm", "alarms.list", "builtin:alarm");
        bug("BUG-3", "delete the 6 am alarm", "alarms.list", "builtin:alarm");
        bug("BUG-4", "cancel the reminder to drink water", "builtin:reminder", "health.reminders");
        bug("BUG-5", "cancel the timer", "builtin:openapp", "builtin:timer");
        bug("BUG-6", "any unread messages", "builtin:message", "builtin:notifications");
        bug("BUG-6", "do I have unread messages", "builtin:message", "builtin:notifications");
        bug("BUG-9", "any new text messages", "builtin:message", "builtin:notifications");
        bug("BUG-9", "check my texts", "web", "builtin:notifications");
        bug("BUG-11", "my tasks", "web", "devkit");
        bug("BUG-11", "what are my tasks", "web", "devkit");
        bug("BUG-11", "show my tasks", "web", "devkit");
        bug("BUG-13", "forget about the gym", "web", "friend");
        bug("BUG-13", "forget about the gym", "memory", "friend");
        bug("BUG-13", "forget about the release", "web", "friend");
        bug("BUG-16", "what can you do for my boss", "builtin:help", "persona");
        bug("BUG-17", "I don't need simple mode anymore", "web", "persona");
        bug("BUG-17", "turn off simple mode", "web", "easy");
        bug("BUG-17", "stop speaking simply", "web", "easy");
        bug("BUG-18", "forget the price of rice", "web", "dayplan");
        bug("BUG-18", "forget my bike mileage", "memory", "dayplan");
        bug("BUG-18", "forget the petrol price", "memory", "dayplan");
        bug("BUG-21", "show my messages", "builtin:notifications", "ledger");
        bug("BUG-21", "open my money book", "builtin:openapp", "ledger");
        bug("BUG-21", "any spam messages today", "builtin:notifications", "ledger");
        bug("BUG-22", "did anyone call me while I was away", "comms.calllog", "missed");
        bug("BUG-24", "how do I make tea", "easy", "web");
        bug("BUG-26", "what's my data balance", "web", "plan");
        bug("BUG-26", "my data balance", "ledger", "plan");
        bug("BUG-26", "how much data is left", "web", "plan");
        bug("BUG-26", "what's my talktime balance", "web", "plan");
        bug("BUG-26", "what's my balance", "plan", "ledger");
        bug("BUG-26", "balance in HDFC", "plan", "ledger");
        bug("BUG-26", "data usage", "plan", "phone");
        bug("BUG-27", "ring up Ravi", "web", "builtin:call");
        bug("BUG-27", "give Ravi a ring", "web", "builtin:call");
        bug("BUG-28", "call of duty release date", "builtin:call", "web");
        // A11: a name belongs to a call or a payment by its verb, never by the name alone.
        bug("A11", "call Ravi", "pay", "builtin:call");
        bug("A11", "pay Ravi 200", "builtin:message", "pay");
        bug("BUG-29", "forget what I taught you", "memory", "understand");
        bug("BUG-29", "forget my learned phrases", "memory", "understand");
        bug("BUG-29", "forget everything I taught you", "memory", "understand");
        bug("BUG-29", "forget my locker number", "understand", "memory");
        bug("BUG-31", "my balance this month", "plan", "money");
        bug("BUG-33", "my cvv is 123", "web", "secret");
        bug("BUG-33", "my card number is 4111 1111 1111 1111", "web", "secret");
        bug("BUG-34", "what alarms do I have", "web", "alarms.list");
        bug("BUG-34", "cancel my 6 am alarm", "routines.list", "builtin:alarm");
        bug("BUG-35", "dollar rate", "web", "trader");
        bug("BUG-35", "what is the dollar rate today", "tamil-times", "trader");

        // ======== open routing bugs R1-R5 found by this gate (batch 12), fixed in the batch-12 routing pass ========
        // R1-R4 are examples of their owner above (and pinned with bug() below); R5 stopped the nickname leak, but the
        // phrase is still not a friend feeling, so it honestly falls to the web instead of being saved as a nickname.
        bug("R1", "I'm sad", "builtin:smalltalk", "friend");
        bug("R2", "are you listening", "builtin:hearme", "survival");
        bug("R3", "any new Telegram messages", "web", "builtin:notifications");
        bug("R4", "my blood group is unknown", "groupmsg", "profile");
        no("nicknames", "my boss is difficult", "R5: a description, not a name");
        known("my boss is difficult", "friend", "web", "R5 fixed the nickname leak (no longer saves 'difficult' as the boss); the phrase is still not a friend feeling");
        // ======== BUG-B14-1 (batch 15, core): while a reply was being dictated, call-answering commands became the reply.
        // The fix is in Confirm.commandOrDraft (asks "command or reply?" when a feature claims the words); these rows pin
        // that the phrases stay the feature's own commands, and that plain replies never become call-answering commands.
        bug("B14-1", "answer everyone after 20 seconds", "web", "callanswer");
        bug("B14-1", "is call answering on", "web", "callanswer");
        no("callanswer", "tell him I'm on the way", "B14-1: a dictated reply, not a call-answering command");
        no("callanswer", "ok see you at 5", "B14-1: a dictated reply, not a call-answering command");
    }

    private static String key(String s) {
        return s.toLowerCase(Locale.ROOT).trim();
    }

    /** Every owner with examples or help lines (feature ids and pseudo owners). */
    public static Set<String> owners() {
        Set<String> out = new LinkedHashSet<>(EXAMPLES.keySet());
        for (Help h : HELP) out.add(h.owner);
        return out;
    }

    /** The phrases {@code id} must answer: its help lines first, then its table examples; open known bugs never count. */
    public static List<String> examples(String id) {
        Set<String> seen = new LinkedHashSet<>();
        List<String> out = new ArrayList<>();
        Set<String> broken = new LinkedHashSet<>();
        for (KnownBug k : KNOWN_BUGS) if (k.meant.equals(id)) broken.add(key(k.phrase));
        for (Help h : HELP) if (h.owner.equals(id) && !broken.contains(key(h.phrase)) && seen.add(key(h.phrase))) out.add(h.phrase);
        List<String> l = EXAMPLES.get(id);
        if (l != null) for (String p : l) if (!broken.contains(key(p)) && seen.add(key(p))) out.add(p);
        return out;
    }

    /** What {@code id} must not take. */
    public static List<MustNot> mustNot(String id) {
        List<MustNot> out = new ArrayList<>();
        for (MustNot m : MUST_NOT) if (m.owner.equals(id)) out.add(m);
        return out;
    }

    public static List<MustNot> allMustNot() {
        return Collections.unmodifiableList(MUST_NOT);
    }

    /** The help catalogue lines, in display order. */
    public static List<Help> help() {
        return Collections.unmodifiableList(HELP);
    }

    public static List<KnownBug> knownBugs() {
        return Collections.unmodifiableList(KNOWN_BUGS);
    }

    /** True for the router's own owners (built-ins, the safety band, the secret refusal, web answers): not registry features. */
    public static boolean isRouterOwner(String owner) {
        return owner.startsWith("builtin:") || owner.startsWith("guard:") || owner.equals("web") || owner.equals("secret");
    }
}
