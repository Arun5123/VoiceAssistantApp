package com.example.voiceassistant.features;

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.example.voiceassistant.answers.QueryRewriter;
import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Routing across every registered feature: for each package's spoken test phrases, the first
 * matching feature in registry order (early pass first, then normal pass) must be the intended one.
 * Phrases meant for a built-in command must not be claimed by an early-pass feature, and ordinary
 * questions must not be claimed by any feature.
 *
 * <p>Expected owner values: a feature class simple name (several separated by '|' when either is
 * fine), {@link #BUILTIN} (no early-pass feature may match; a built-in command handles it) or
 * {@link #NONE} (no feature may match; it goes to help, open-app or the web answers).
 */
public class RoutingTest {

    private static final String BUILTIN = "<built-in>";
    private static final String NONE = "<none>";

    /** Same steps as SpeechProcessor before routing: normalize, " dot " to ".", then clean. */
    static String prepare(String spoken) {
        String normalized = TextMatcher.normalize(spoken.replaceAll("(?<=\\d),(?=\\d)", "")).replace(" dot ", ".");
        return QueryRewriter.clean(normalized);
    }

    /** Simple class name of the first feature that matches, early pass before normal pass; null if none. */
    static String firstMatch(String command, boolean earlyOnly) {
        for (boolean early : new boolean[] {true, false}) {
            if (!early && earlyOnly) break;
            for (Feature f : FeatureRegistry.all()) {
                if (f.overridesBuiltIns() != early) continue;
                if (f.matches(command)) return f.getClass().getSimpleName();
            }
        }
        return null;
    }

    private static final Map<String, String> PHRASES = new LinkedHashMap<>();

    private static void p(String owner, String... phrases) {
        for (String s : phrases) PHRASES.put(s, owner);
    }

    static {
        // lists
        p("ListsFeature", "add milk and bread to my shopping list", "what's on my shopping list",
                "create a list called packing", "what lists do I have", "clear my shopping list");
        p("MemoryFeature", "remember that my car is parked on level 2 slot 14", "where did I park",
                "remember my locker number is 4521", "what do you remember",
                "forget my locker number");
        p(BUILTIN, "note down buy milk");
        p("NicknameFeature|ContactInfoFeature", "my wife is Priya", "who is my wife");
        p("RecallFeature", "what did I ask you earlier");

        // money
        p("ExpensesFeature", "how much did I spend today", "how much did I spend on food this month",
                "when is my credit card bill due");
        p("MoneyFeature", "I spent 250 rupees on lunch", "got 5000 salary", "my balance this month",
                "set my monthly budget to 20000", "delete the last expense");
        p(NONE, "how much is 50 euros in rupees");

        // routines
        p("ReminderListFeature", "what are my reminders", "delete all reminders");
        p("ReminderListFeature|RecurringReminderFeature", "cancel the BP tablet reminder");
        p("RecurringReminderFeature", "remind me to take my BP tablet every day at 8 am",
                "remind me every 3 hours to stand up", "remind me every month on the 5th to pay rent");
        p(BUILTIN, "remind me to call Ravi at 6 pm");
        p("HourlyTimeFeature", "announce the time every hour", "stop hourly announcements");

        // briefing
        p("BriefingFeature", "brief me", "what's my day like");
        p("WishesFeature", "whose birthday is today", "any birthdays this week", "send Ravi a birthday wish");
        p("BirthdayFeature", "when is Ravi's birthday");
        p("RainAlertFeature", "are rain alerts on", "turn on rain alerts");

        // timetools
        p("WorldClockFeature", "what time is it in London", "time difference between India and USA",
                "what time is it in Reykjavik");
        p("DateMathFeature", "how many days until Christmas", "how many days until Diwali",
                "what day is 15 August 2027", "what's the date 45 days from today",
                "how old will I be in 2030 if I was born in 1995");
        p(BUILTIN, "what's the date");
        p("StopwatchFeature", "start a stopwatch", "stop the stopwatch");
        p("FocusFeature", "start a focus session", "stop focus mode");

        // tamil
        p("TamilTimesFeature", "when is rahu kalam today", "is it rahu kalam now", "yamagandam tomorrow",
                "good time today", "what time is sunset", "sunrise in madurai tomorrow",
                "what is the Tamil date today", "next holiday", "when is Pongal holiday");
        p("TamilWisdomFeature", "Thirukkural 100", "a kural about friendship", "tell me a Tamil proverb");

        // language
        p("TranslateFeature", "translate good morning to Hindi", "how do you say thank you in Malayalam",
                "translate where is the bus stand to Tamil", "translate to Hindi");
        p("DictionaryFeature", "meaning of serendipity", "what does procrastinate mean", "synonyms for happy",
                "opposite of brave", "spell necessary", "how do you pronounce Worcestershire", "word of the day");
        p(NONE, "what's the news in Tamil");

        // vision
        p("VisionFeature", "scan a QR code", "scan this barcode", "scan the wifi qr code", "read this text",
                "read the text in front of me", "read this document", "translate this sign board",
                "read this tamil text");
        p(BUILTIN, "read my messages");
        p(NONE, "what is a qr code");

        // places
        p("PlacesFeature", "where am I", "how far is Madurai", "distance from Chennai to Bangalore",
                "how long to drive to Pondicherry", "nearest hospital", "ATM near me", "navigate to Chennai airport",
                "set my home to Anna Nagar Chennai", "take me home", "share my location with Ravi");

        // safety
        p("SosFeature", "emergency", "send sos", "call for help", "I need help urgently");
        p(NONE, "help me");
        p("PersonaFeature", "what can you do", "help"); // batch 11: the help catalogue replaces the built-in one-line answer
        p("TorchSosFeature", "flash SOS with the torch");

        // device: phrases that a built-in would take (battery, wifi, ring, silent...) must be early.
        p("DeviceEarlyFeature", "battery health", "battery temperature", "which wifi am I on",
                "ring mode", "are battery alerts on",
                "turn off battery alerts", "am I connected to the internet");
        p("DeviceEarlyFeature|DeviceFeature", "how much storage is left", "how much RAM", "phone info",
                "which android version", "network status", "put my phone on silent", "is my phone on silent", "what's my IP", "what is the brightness",
                "vibrate mode", "turn on do not disturb", "brightness 50 percent", "increase brightness",
                "turn on auto brightness", "take a screenshot", "lock my phone", "go home", "open quick settings",
                "power menu", "why is my phone so hot");

        // media
        p("MediaControlFeature", "what song is playing", "what song is this", "pause the music", "next song",
                "next station", "stop the radio");
        // explicit "play X on <app>" is early on purpose (same handler).
        p("MediaControlFeature|MediaPlayFeature", "play anirudh songs on spotify");
        // owner 2026-12-01: bare "play song" / "play music" shuffles the phone's own songs.
        p("MusicFeature", "play music", "play song", "play songs", "play my songs");
        p("MusicFeature", "play ilaiyaraaja on youtube"); // batch 14: music owns "play X on YouTube"
        p("MediaPlayFeature", "play tamil fm", "play bbc world service");
        p("GamesFeature", "play a quiz");
        p(NONE, "i want to hear the news");

        // comms
        p("CallLogFeature", "any missed calls", "who called me today", "read my call log",
                "when did I last talk to Amma", "how many times did Amma call today", "call back the last missed call");
        p("OtpFeature", "what's my OTP", "repeat the OTP");
        p("ContactInfoFeature", "what's Amma's number", "save a new contact Ravi 98765 43210");
        p("DrivingModeFeature", "I'm driving", "I'm in a meeting until 4 pm", "is driving mode on", "driving mode off");

        // health
        p("HealthFeature|HealthReminderFeature", "I drank a glass of water", "how much water did I drink today");
        p("HealthFeature", "calculate my BMI I am 70 kg and 175 cm", "how many steps today", "what is my BMI",
                "I'm stressed");
        // Screen time is early on purpose: the time and email built-ins would take "time on Gmail".
        p("HealthReminderFeature", "how long did I use my phone today", "how much time on WhatsApp today");
        p("HealthReminderFeature", "remind me to drink water every 2 hours", "stop water reminders",
                "remind me to rest my eyes", "stop eye break reminders", "remind me to sleep at 11 pm",
                "stop the bedtime reminder");
        p("HealthReminderFeature|HealthFeature", "what's my bedtime");
        p(BUILTIN, "remind me to drink water in 30 minutes");

        // games
        p("GamesFeature", "flip a coin", "roll a dice", "roll two dice", "random number between 1 and 50",
                "pick one: tea or coffee", "tell me a riddle", "let's play a quiz", "Tamil quiz",
                "let's play guess the number", "rock paper scissors", "tell me a story", "tell me a fun fact",
                "quote of the day", "I'm feeling bored");

        // recorder
        p("RecorderFeature", "list my voice notes", "take a long note", "stop recording", "record a voice note",
                "play my last voice note", "delete the last voice note");

        // knowledge
        p("KnowledgeFeature", "tell me more", "read the full article", "what happened on this day",
                "what happened on 15th august in history", "how is the air quality in Chennai",
                "is the air clean today", "tell me more about the chola dynasty");

        // ---- batch 5 ----
        // missed: whole-utterance catch-up; call-log questions and longer web questions stay where they were
        p("MissedFeature", "what did I miss", "catch me up", "what have I missed today",
                "did I miss anything important", "fill me in", "bring me up to speed",
                "what happened while I was away");
        p("CallLogFeature", "did I miss any calls");
        p(NONE, "what did I miss in the match");

        // geo: place reminders
        p("GeoFeature", "remind me to buy milk when I reach home", "remind me to call amma when I leave the office",
                "when I get to the office remind me to submit the report", "what are my place reminders",
                "save this place as office", "on reaching Chennai remind me to call Ravi");
        p(BUILTIN, "remind me to buy milk at 6 pm");

        // morning (the bare "good morning" depends on the hour; see goodMorningDependsOnTheHour)
        p("MorningFeature", "stop the morning check-in", "turn on the morning check-in", "no more morning greetings");
        p(NONE, "send good morning to ravi");

        // meds
        p("MedsFeature", "add my BP tablet at 8 am every day", "I take vitamin D at 9 pm daily", "list my medicines",
                "remove the vitamin D medicine", "did I take my medicines today", "I took my BP tablet",
                "how regular have I been with my medicines this week", "what time do I take my BP tablet",
                "did I take my BP tablet yesterday");
        p("HabitFeature", "track a new habit vitamins");
        p("ListsFeature", "add paracetamol to my medicine list");
        p("MoneyFeature", "add expense 500 for tablets");

        // P16a bills merge: general bills phrases -> billcards; billdue keeps one named bill and alerts
        p("BillCardsFeature", "any bills due this week", "any bills due next week", "is any bill due today", "any bills due", "my bills");
        p("BillDueFeature", "when is my electricity bill due", "stop bill alerts");
        p("BillCheckFeature", "did I pay my electricity bill");

        // chatread before the screen reader
        p("ChatReadFeature", "read this chat", "read my WhatsApp chat with Ravi", "what did Ravi say on WhatsApp",
                "read the conversation", "read Ravi's chat");
        p("ScreenFeature", "read this screen");
        p(BUILTIN, "read my whatsapp messages", "read my whatsapp notifications");

        // whatsapp round-up (the plain "read my WhatsApp messages" above stays with the notification reader)
        p("WhatsAppFeature", "analyse my WhatsApp messages", "analyze my whatsapp messages", "summarise my WhatsApp messages",
                "sort my WhatsApp messages", "group my WhatsApp messages", "organise my WhatsApp messages",
                "what's on WhatsApp", "any important WhatsApp messages",
                "who messaged me on WhatsApp", "summarize my WhatsApp Business messages", "what's new on WhatsApp Business",
                "any WhatsApp messages", "WhatsApp summary", "do I have any important messages on WhatsApp");
        // the user asked for "go through my messages" to open the app and walk through unreplied chats
        p("InboxFeature", "go through my WhatsApp messages", "go through my Telegram messages", "go through my Gmail");
        p(BUILTIN, "send a whatsapp message to amma", "any new notifications on whatsapp");

        // wordquiz before the dictionary and games
        p("WordQuizFeature", "quiz me on my words", "test my vocabulary", "how many words have I learned",
                "which words have I learned", "stop the evening word quiz");
        p("DictionaryFeature", "word of the day", "teach me a new word");
        p("GamesFeature", "quiz me");

        // vocabulary
        p("VocabularyFeature", "learn the name Thiruvalluvar", "remember how to spell Kaushik",
                "what words have you learned", "forget the word Kaushik");

        // widget
        p("WidgetFeature", "add the Jarvis widget to my home screen", "put Jarvis on my home screen",
                "refresh my widget");
    }

    /** Built-in commands that no early-pass feature may claim. */
    private static final List<String> BUILT_INS = Arrays.asList(
            "call ravi", "message priya saying i will be late", "what time is it", "what's the date", "battery",
            "torch on", "volume up", "open wifi", "remind me to call amma at 6 pm", "set an alarm for 6 am",
            "timer for 10 minutes", "note down buy milk", "read my whatsapp notifications", "read my notes", "read my notifications",
            "read my emails from today", "what's on my calendar today", "stop", "thank you", "speak in tamil",
            // more everyday built-ins
            "call amma", "dial 9876543210", "send a whatsapp message to ravi", "set a timer for 5 minutes",
            "wake me up at 6", "turn on wifi", "turn off bluetooth", "turn on mobile data", "volume down", "mute",
            "battery percentage", "what day is it", "today's date", "current time", "turn off the torch",
            "flashlight on", "cancel", "bye", "thanks", "remind me in 10 minutes to check the oven",
            "take a note buy eggs", "clear notes", "schedule a meeting tomorrow at 10 am", "check my inbox",
            "any new notifications", "speak slower", "change your voice", "repeat that", "who are you",
            "how are you", "good night", "open google.com");

    /** Ordinary questions and commands that no feature may claim. */
    private static final List<String> QUESTIONS = Arrays.asList(
            "who is the prime minister of india", "what is photosynthesis", "weather in chennai", "today's news",
            "dollar rate", "how old is narendra modi", "who invented the telephone", "open youtube",
            "tell me a joke",
            // more everyday questions and commands
            "what is the capital of france", "what's the weather today", "will it rain tomorrow",
            "convert 10 km to miles", "what is 25 times 4", "search for biryani recipe", "open camera",
            "open whatsapp", "launch spotify", "hello",
            "who is ar rahman", "what is the population of tamil nadu", "gold rate today", "cricket score",
            "how far is the moon", "what is the time in the song", "news in tamil", "tell me about chennai",
            "how do i make tea", "what is my name");

    @Test
    public void registryIsComplete() {
        assertTrue(FeatureRegistry.all().size() >= 36);
    }

    @Test
    public void featurePhrasesReachTheirFeature() {
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, String> e : PHRASES.entrySet()) {
            String command = prepare(e.getKey());
            String expected = e.getValue();
            String got;
            try {
                got = firstMatch(command, expected.equals(BUILTIN));
            } catch (RuntimeException ex) {
                problems.add("'" + command + "': matches() threw " + ex);
                continue;
            }
            boolean ok;
            if (expected.equals(BUILTIN) || expected.equals(NONE)) {
                ok = got == null;
            } else {
                ok = got != null && Arrays.asList(expected.split("\\|")).contains(got);
            }
            if (!ok) problems.add("'" + command + "': expected " + expected + " but got " + (got == null ? "nothing" : got));
        }
        if (!problems.isEmpty()) fail(problems.size() + " routing problems:\n" + String.join("\n", problems));
    }

    /**
     * Phrases a feature claims only in a given state (an item on a list, a stored memory, a running
     * stopwatch or torch SOS). Stateless, no other feature may claim them; the feature's own pure
     * parser must recognise them for the active state.
     */
    @Test
    public void stateDependentPhrases() {
        Map<String, Boolean> parsed = new LinkedHashMap<>();
        com.example.voiceassistant.features.lists.ListCommand bought =
                com.example.voiceassistant.features.lists.ListsParser.parse(prepare("I bought milk"));
        parsed.put("i bought milk", bought != null && bought.onlyIfListed);
        com.example.voiceassistant.features.lists.MemoryParser.Parsed locker =
                com.example.voiceassistant.features.lists.MemoryParser.parse(prepare("what is my locker number"));
        parsed.put("what is my locker number", locker != null
                && locker.kind == com.example.voiceassistant.features.lists.MemoryParser.Kind.RECALL_IF_KNOWN);
        parsed.put("how long has it been",
                com.example.voiceassistant.features.timetools.StopwatchState.parse(prepare("how long has it been"), true) != null);
        parsed.put("stop flashing",
                com.example.voiceassistant.features.safety.SafetyText.isStopTorchSos(prepare("stop flashing")));
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, Boolean> e : parsed.entrySet()) {
            if (!e.getValue()) problems.add("'" + e.getKey() + "' not recognised by its feature's parser");
            String got = firstMatch(prepare(e.getKey()), false);
            if (got != null) problems.add("'" + e.getKey() + "' claimed by " + got + " without the state");
        }
        if (!problems.isEmpty()) fail(String.join("\n", problems));
    }

    /** A bare "good morning" starts the morning check-in before noon and is the plain hello after. */
    @Test
    public void goodMorningDependsOnTheHour() {
        int hour = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Kolkata"))
                .get(java.util.Calendar.HOUR_OF_DAY);
        String got = firstMatch(prepare("good morning"), false);
        if (hour >= 4 && hour < 12) assertTrue("got " + got, "MorningFeature".equals(got));
        else assertTrue("got " + got, got == null);
    }

    @Test
    public void builtInsAreNotStolenByEarlyFeatures() {
        List<String> problems = new ArrayList<>();
        for (String phrase : BUILT_INS) {
            String command = prepare(phrase);
            String got = firstMatch(command, true);
            if (got != null) problems.add("'" + command + "' claimed by " + got);
        }
        if (!problems.isEmpty()) fail(String.join("\n", problems));
    }

    @Test
    public void ordinaryQuestionsAreNotClaimed() {
        List<String> problems = new ArrayList<>();
        for (String phrase : QUESTIONS) {
            String command = prepare(phrase);
            String got = firstMatch(command, false);
            if (got != null) problems.add("'" + command + "' claimed by " + got);
        }
        if (!problems.isEmpty()) fail(String.join("\n", problems));
    }
}
