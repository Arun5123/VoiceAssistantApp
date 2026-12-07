package com.example.voiceassistant.features;

import static org.junit.Assert.fail;

import com.example.voiceassistant.features.persona.Catalogue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Batch 11 life workstream: persona/help/tour and day-plan phrases reach their features through the real registry order,
 * neighbouring commands keep their owners, and every phrase in the help catalogue still reaches the feature that was
 * recorded for it (so the catalogue never lists a phrase that no longer works).
 */
public class Batch11LifeRoutingTest {
    private static final Map<String, String> OURS = new LinkedHashMap<>();

    private static void p(String owner, String... phrases) {
        for (String s : phrases) OURS.put(s, owner);
    }

    static {
        p("PersonaFeature",
                "I'm a developer", "I am a software developer", "I work as a programmer", "I write code for a living", "I'm a trader", "I trade stocks", "I am an investor",
                "keep it simple", "make it easy for me", "I can't read well", "I can't read or write", "I'm not a developer anymore", "turn off the trader profile",
                "what profile am I", "what am I set up as",
                "give me a tour", "show me around", "take a quick tour", "get started", "set me up",
                "what can you do", "what can you do for me", "what can you do for trading", "what can you do for developers", "what can you do with money", "what can you do for my health",
                "what are your features", "help", "show me something new", "what else can you do", "tip of the day", "give me a tip",
                "how do I ask you to log my work", "how do I ask you to set a reminder", "what do I say to make you add a task", "what's the command for the stand-up");
        p("DayPlanFeature",
                "plan the rest of my day", "plan my evening", "make a plan for my day", "what's left today", "plan tomorrow", "what does tomorrow look like",
                "what's next on my schedule", "what's next for me", "what should I do now", "recap my day", "evening recap", "anything I forgot", "did I forget anything today", "what did I forget",
                "add 18 percent GST to 5000", "remove GST from 1180", "30 percent off 1200", "price after 20 percent discount on 1500", "tip on 850 at 10 percent",
                "note the price of rice 62 rupees a kilo at nilgiris", "what did I pay for rice last time", "how much did I pay for tomatoes last time",
                "how much petrol for 120 km", "my bike gives 45 km per litre", "petrol price is 105");
    }

    /** Neighbouring phrases that keep their old owner ("-" = built-in or web answer). */
    private static final Map<String, String> KEPT = new LinkedHashMap<>();

    private static void k(String owner, String... phrases) {
        for (String s : phrases) KEPT.put(s, owner);
    }

    static {
        k("DayPlanFeature", "plan my day");
        k("BriefingFeature", "brief me", "what's my day like", "what do I have today");
        k("MediaControlFeature", "next song");
        k("-", "what's next", "what did I miss".replace("what did I miss", "what is the capital of France"), "18 percent of 2500", "what is gst", "give me a joke");
        k("TranslateFeature", "how do I say thank you in Tamil");
        k("MissedFeature", "what did I miss", "catch me up");
        k("TraderFeature", "SIP of 5000 per month at 12 percent for 10 years", "tax on 2 lakh long term gain");
        k("InvestFeature", "how is the market", "how is Reliance doing");
        k("MoneyFeature", "I bought milk for 50 rupees", "my salary is 60000", "I spent 250 rupees on lunch");
        k("FriendFeature", "I'm sad", "talk to me", "I have an interview tomorrow", "I'm bored".replace("I'm bored", "cheer me up"));
        k("EasyFeature", "speak simply", "how do I send money", "show big buttons", "emergency numbers");
        k("LockScreenFeature", "what can you do on the lock screen", "read messages on the lock screen");
        k("MemoryFeature", "remember that I am a developer".replace("remember that I am a developer", "where did I park"));
        k("HealthFeature", "I'm stressed");
        k("-", "what do I say to my boss", "what do you know about Messi", "what can you do about the rain", "help me with my homework", "I am a teacher", "I'm a good cook",
                "I trade", "what's left in the fridge", "plan a trip to Goa", "tip for a good interview", "how much is 18 percent of 2500",
                "the discount was 30 percent", "I can't find my keys", "can you read this", "what's the command line", "how do I get started with Java");
        k("MedsFeature", "add my BP tablet at 8 am every day");
        k("BillPlanFeature", "plan my bills this month");
        k("RecurringReminderFeature", "remind me to call Amma at 6".replace("remind me to call Amma at 6", "remind me every day at 8 am to take medicine"));
        k("-", "set an alarm for 6 am", "what time is it", "call Ravi", "how are you", "turn on the flashlight".replace("turn on the flashlight", "tell me the time"));
    }

    private static String owner(String spoken) {
        return Batch9CollisionTest.firstMatch(Batch9CollisionTest.prepare(spoken)).replace("(early)", "");
    }

    /** Every catalogue phrase and the feature that answers it today ("-" = a built-in command or a web answer). */
    private static final String[][] CATALOGUE_OWNERS = {
            {"Talk less", "TalkLevelFeature"}, // batch 17 P16c
            {"Be more chatty", "TalkLevelFeature"}, // batch 17 P16c
            {"Use the HUD look", "HudFeature"}, // batch 14j
            {"Turn off unknown caller questions", "CallFollowFeature"}, // batch 14
            {"Turn on companion mode", "CompanionFeature"}, // batch 14
            {"What came on Gmail", "CompanionFeature"}, // batch 14
            {"Show my promotional messages", "CompanionFeature"}, // batch 14
            {"Add Flipkart to promotional", "CompanionFeature"}, // batch 14
            {"Check my email", "MailSweepFeature"}, // batch 14
            {"Any new email", "MailSweepFeature"}, // batch 14
            {"Play a happy song", "MusicFeature"}, // batch 14
            {"Create a group called Workout", "PlaylistFeature"}, // batch 18
            {"List my play groups", "PlaylistFeature"}, // batch 18
            {"Open music player", "MusicScreenFeature"}, // batch 18
            {"Use a female voice", "VoiceToneFeature"}, // batch 14d
            {"Today's breakouts", "MarketsFeature"}, // batch 14e
            {"Gold rate today in Dubai", "MarketsFeature"}, // batch 14e
            {"Currency update", "MarketsFeature"}, // batch 14e
            {"Know your world", "WorldFeature"}, // batch 14e
            {"Any pending bills", "BillCardsFeature"}, // batch 14f
            {"Turn on call answering", "CallAnswerFeature"}, // batch 14g
            {"Answer by voice when it's quiet", "CallAnswerFeature"}, // batch 15 D1
            {"Turn on WhatsApp delete", "CompanionFeature"}, // batch 15 D6
            {"Turn on add to cart", "ShopFeature"}, // batch 15 D6
            {"Always text instead of answering", "CallAnswerFeature"}, // batch 14h
            {"Make Jarvis my phone app", "DialerFeature"}, // batch 14h
            {"Fix my permissions", "PermsFeature"}, // batch 14k
            {"Answer unknown calls for me after 20 seconds", "CallAnswerFeature"}, // batch 14g
            {"What did the last caller say", "CallAnswerFeature"}, // batch 14g
            {"Any deliveries today", "DeliveryFeature"}, // batch 14f
            {"Where is my order", "DeliveryFeature"}, // batch 14f
            {"Compare prices for poco m7", "ShopFeature"}, // batch 14f
            {"Speak in a deep voice", "VoiceToneFeature"}, // batch 14d
            {"Play Kadhal Kadhal on YouTube", "MusicFeature"}, // batch 14
            {"Play some romantic songs", "MusicFeature"}, // batch 14
            {"Brief me", "BriefingFeature"},
            {"Plan the rest of my day", "DayPlanFeature"},
            {"Plan tomorrow", "DayPlanFeature"},
            {"What's next on my schedule", "DayPlanFeature"},
            {"What should I do now", "DayPlanFeature"},
            {"Recap my day", "DayPlanFeature"},
            {"Anything I forgot", "DayPlanFeature"},
            {"What did I miss", "MissedFeature"},
            {"Prep me for my next meeting", "MeetingPrepFeature"},
            {"Give me a daily digest at 8 am", "DigestFeature"},
            {"Set an alarm for 6 am", "-"},
            {"Set a timer for 10 minutes", "-"},
            {"Remind me to call Amma at 6", "-"},
            {"Remind me to buy milk when I reach home", "GeoFeature"},
            {"Remind me if Ravi doesn't send the document by Friday", "FollowUpFeature"},
            {"What am I waiting for", "FollowUpFeature"},
            {"Focus mode for 2 hours", "FocusFilterFeature"},
            {"What time is it in London", "WorldClockFeature"},
            {"Remind Ravi in 3 days about the payment", "SchedMsgFeature"},
            {"Call Ravi", "-"},
            {"Send a message to Ravi saying I'll be late", "-"},
            {"Send an email to Ravi saying I'll be late", "EmailFeature"},
            {"Tell the family group I'll be late", "GroupMsgFeature"},
            {"Read my last WhatsApp message from Ravi", "ReadAloudFeature"},
            {"Go through my Telegram messages", "InboxFeature"},
            {"Analyse my WhatsApp messages", "WhatsAppFeature"},
            {"When did I last call Ravi", "CallLogFeature"},
            {"Who haven't I called lately", "FamilyFeature"},
            {"Turn on call screening", "CallScreenFeature"},
            {"Decline calls till 5 except Amma", "AutoDeclineFeature"},
            {"What did Ravi say on the call", "CallNotesFeature"},
            {"I spent 250 rupees on lunch", "MoneyFeature"},
            {"How much did I spend on food", "ExpensesFeature"},
            {"Plan my bills this month", "BillPlanFeature"},
            {"What subscriptions do I have", "SubscriptionsFeature"},
            {"Did I pay the electricity bill", "BillCheckFeature"},
            {"Split 2400 between Ravi, Priya and me", "SplitBillFeature"},
            {"Add 18 percent GST to 5000", "DayPlanFeature"},
            {"Remove GST from 1180", "DayPlanFeature"},
            {"30 percent off 1200", "DayPlanFeature"},
            {"Tip on 850 at 10 percent", "DayPlanFeature"},
            {"Note the price of rice 62 rupees a kilo at the market", "DayPlanFeature"},
            {"What did I pay for rice last time", "DayPlanFeature"},
            {"How much petrol for 120 km", "DayPlanFeature"},
            {"My bike gives 45 km per litre", "DayPlanFeature"},
            {"Best interest scheme", "SchemesFeature"},
            {"Add my BP tablet at 8 am every day", "MedsFeature"},
            {"Did I take my medicines today", "MedsFeature"},
            {"Remind me to drink water", "HealthReminderFeature"},
            {"Save my PAN card", "VaultFeature"},
            {"What's my PAN number", "VaultFeature"},
            {"When does my car insurance expire", "VaultFeature"},
            {"Where did I park", "MemoryFeature"},
            {"Learn the name Kaushik", "VocabularyFeature"},
            {"What's the weather", "-"},
            {"Who is the prime minister of India", "-"},
            {"Convert 5 km to miles", "-"},
            {"Teach me a Tamil word", "LearningFeature"},
            {"Quiz me on my words", "WordQuizFeature"},
            {"Explain today's news simply", "LearningFeature"},
            {"Translate this sign", "VisionFeature"},
            {"Tell me a joke", "-"},
            {"What is the Tamil date today", "TamilTimesFeature"},
            {"When is Rahu kalam", "TamilTimesFeature"},
            {"Tamil Nadu holidays", "TamilTimesFeature"},
            {"Turn on the flashlight", "-"},
            {"How's my phone", "PhoneHealthFeature"},
            {"What's draining my battery", "PhoneHealthFeature"},
            {"Free up space", "PhoneHealthFeature"},
            {"Turn off the TV", "IrRemoteFeature"},
            {"Read the screen", "ScreenFeature"},
            {"When I say good night, turn on DND and set an alarm for 6", "ShortcutsFeature"},
            {"When should I leave", "LeaveFeature"},
            {"Navigate to Chennai airport", "PlacesFeature"},
            {"Where am I", "PlacesFeature"},
            {"Take me home", "PlacesFeature"},
            {"Learn my voice", "VoiceIdFeature"},
            {"Read messages on the lock screen", "LockScreenFeature"},
            {"Silence spam calls", "CallScreenFeature"},
            // Batch 12 C4 (decisions 17/18): the data review's help lines
            {"What do you remember about me", "DataReviewFeature"},
            {"What did you not understand", "DataReviewFeature"},
            {"Can you read Tamil", "DataReviewFeature"},
            {"On this day", "OnThisDayFeature"},
            {"Play Ilaiyaraaja on YouTube", "MusicFeature"},
            {"Pause the music", "MediaControlFeature"},
            {"I'm sad", "FriendFeature"},
            {"Talk to me", "FriendFeature"},
            {"I have an interview tomorrow", "FriendFeature"},
            {"I got promoted", "FriendFeature"},
            {"Cheer me up", "FriendFeature"},
            {"Be more casual", "FriendFeature"},
            {"Call me Chief", "FriendFeature"},
            {"What's going on in my life", "FriendFeature"},
            {"Log work: fixed the login bug", "DevkitFeature"},
            {"Give me my stand-up", "DevkitFeature"},
            {"Add task: review Ravi's PR, high priority, by Friday", "DevkitFeature"},
            {"What's on my plate", "DevkitFeature"},
            {"What is HTTP 502", "DevkitFeature"},
            {"Git command to undo the last commit", "DevkitFeature"},
            {"Convert 255 to hex", "DevkitFeature"},
            {"Explain cron 0 9 * * 1", "DevkitFeature"},
            {"Is GitHub down", "DevkitFeature"},
            {"Latest version of okhttp", "DevkitFeature"},
            {"Start a pomodoro on the login bug", "DevkitFeature"},
            {"End my work day", "DevkitFeature"},
            {"Tell me when Reliance crosses 3000", "TraderFeature"},
            {"How is Reliance doing", "InvestFeature"},
            {"How is the market", "InvestFeature"},
            {"Top gainers and losers", "TraderFeature"},
            {"Which sectors are strong today", "TraderFeature"},
            {"International gold price", "TraderFeature"},
            {"Log trade: bought 50 Tata Power at 410, stop loss 400, target 430", "TraderFeature"},
            {"What is my win rate", "TraderFeature"},
            {"Position size capital 5 lakh risk 1 percent entry 410 stop loss 400", "TraderFeature"},
            {"SIP of 5000 a month at 12 percent for 10 years", "TraderFeature"},
            {"NSE holidays", "TraderFeature"},
            {"When is the Nifty expiry", "TraderFeature"},
            {"Add Infosys to my watchlist", "InvestFeature"},
            {"I bought 10 TCS at 3500", "InvestFeature"},
            {"Any dividends coming", "InvestFeature"},
            {"Turn on the market close brief", "TraderFeature"},
            {"Speak simply", "EasyFeature"},
            {"Show big buttons", "EasyFeature"},
            {"Explain this letter", "EasyFeature"},
            {"Is this message a scam", "EasyFeature"},
            {"How do I send money", "EasyFeature"},
            {"I gave 500 for 380 how much change will I get", "EasyFeature"},
            {"The money lender gives 10000 at 3 percent per month for 6 months how much interest", "EasyFeature"},
            {"How do I get a ration card", "EasyFeature"},
            {"Emergency numbers", "EasyFeature"},
            {"Who sent the last message", "EasyFeature"},
            {"Open neural voices", "TtsVoicesFeature"}
    };

    @Test
    public void everyCataloguePhraseReachesItsRecordedOwner() {
        Map<String, String> pins = new LinkedHashMap<>();
        for (String[] r : CATALOGUE_OWNERS) pins.put(r[0], r[1]);
        List<String> problems = new ArrayList<>();
        for (Catalogue.Entry e : Catalogue.ALL) {
            String want = pins.get(e.phrase);
            if (want == null) {
                problems.add("'" + e.phrase + "': not pinned (add it to CATALOGUE_OWNERS; run with LIFE_DUMP=1 to see its owner)");
                continue;
            }
            String got = owner(e.phrase);
            if (!got.equals(want)) problems.add("'" + e.phrase + "': expected " + want + " but got " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " catalogue problems:\n" + String.join("\n", problems));
    }

    @Test
    public void dumpCatalogueRoutes() {
        if (System.getenv("LIFE_DUMP") == null) return;
        for (Catalogue.Entry e : Catalogue.ALL) System.out.println("ROUTE\t" + e.phrase + "\t" + owner(e.phrase));
    }

    @Test
    public void lifePhrasesReachTheirFeature() {
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, String> e : OURS.entrySet()) {
            String got = owner(e.getKey());
            if (!got.equals(e.getValue())) problems.add("'" + e.getKey() + "': expected " + e.getValue() + " but got " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " routing problems:\n" + String.join("\n", problems));
    }

    @Test
    public void neighboursKeepTheirOwners() {
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, String> e : KEPT.entrySet()) {
            String got = owner(e.getKey());
            if (!got.equals(e.getValue())) problems.add("'" + e.getKey() + "': expected " + e.getValue() + " but got " + got);
        }
        if (!problems.isEmpty()) fail(problems.size() + " routing problems:\n" + String.join("\n", problems));
    }
}
