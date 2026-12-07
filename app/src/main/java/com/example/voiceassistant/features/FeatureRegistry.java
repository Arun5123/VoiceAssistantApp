package com.example.voiceassistant.features;

import android.util.Log;

import com.example.voiceassistant.utils.Conversation;

import java.util.AbstractList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

/**
 * All pluggable features, in priority order (earlier entries win when several match).
 *
 * <p>The table holds FACTORIES ({@code Name::new}); a feature object is built the first time the router reaches that entry, not
 * when this class loads, so the cold start no longer builds (and class-loads) every feature up front. The order, and the two
 * passes, are exactly the table's order. To add a feature, append one line {@code pkg.Name::new} where its priority belongs
 * (no trailing comma on the last line). A constructor must stay cheap: no receivers, file reads or model loads in it; do that
 * on first {@code handle()}.
 */
public final class FeatureRegistry {
    private static final String TAG = "FeatureRegistry";

    private static final List<Supplier<Feature>> FACTORIES = Arrays.<Supplier<Feature>>asList(
            // ---- EARLY pass (overridesBuiltIns() == true), most specific first ----
            // Emergency first: "cancel" during an SOS countdown must reach it, never the stop built-in.
            com.example.voiceassistant.features.safety.SosFeature::new,
            com.example.voiceassistant.features.safety.TorchSosFeature::new,
            com.example.voiceassistant.features.survival.SurvivalFeature::new, // "are you listening", "is the wake word working", "Jarvis health check", "run a health check", "why did you stop", "when did you stop" (whole-sentence phrases only; "phone health check" stays the phone-health feature's)
            com.example.voiceassistant.features.flight.FlightFeature::new, // flight recorder: "what went wrong today", "that was wrong", "that was annoying", "log: it didn't hear me at market open", "weekly usage report", "wipe all logs", "turn on/off debug text" (whole sentences about Jarvis only; "log work/trade/500 for lunch", "my boss is annoying" pass by); after SOS/survival, before FriendFeature
            com.example.voiceassistant.features.voiceid.VoiceIdFeature::new, // voice lock: "learn my voice", "turn off voice lock" before vocabulary/memory/stop
            com.example.voiceassistant.features.cards.CardsFeature::new, // "close it" (only while a pop-up is open), "show that again", "show me the details", "stop showing pop-ups", "show pop-ups again", "show my portfolio in detail", "watchlist details" (whole-sentence phrases only)
            com.example.voiceassistant.features.datareview.DataReviewFeature::new, // "what do you remember about me", "what have you saved about Ravi", "forget Ravi", "delete my work log", "forget everything about last week", "forget everything about me", "what did you not understand", "teach this", "add this to the test list", "wipe the test list", "can you read Tamil"; a plain "forget X" YIELDS to any other feature whose matches() is true, so it only takes what nobody else claims (before FriendFeature, after the safety lines)
            com.example.voiceassistant.features.friend.FriendFeature::new, // "I'm sad", "I'm worried about my exam tomorrow", "I want to die" (helplines), "I have an interview tomorrow", "I got promoted", "talk to me", "I'm bored", "be more casual", "call me Chief", "stop friend nudges" right after SOS, before lockscreen/memory/games/web (never takes "I'm stressed" or "I'm feeling bored")
            com.example.voiceassistant.features.easy.EasyFeature::new, // "explain this letter/bill/medicine", "what does this message mean", "is this message a scam", "someone asked for my OTP", "speak simply", "how do I send money / recharge / book gas", "change for 500 if the bill is 380", "ration card", "emergency numbers", "who sent the last message", "show big buttons"; time/date/battery in simple words only while simple mode is on (every phrase is anchored)
            com.example.voiceassistant.features.persona.PersonaFeature::new, // "I'm a developer", "I'm a trader", "keep it simple", "give me a tour", "what can you do", "what can you do for trading", "show me something new", "tip of the day", "how do I ask you to log my work" (whole-sentence phrases only) before profile/memory and the built-in help line
            com.example.voiceassistant.features.dayplan.DayPlanFeature::new, // "plan the rest of my day", "plan tomorrow", "what's next on my schedule", "what should I do now", "recap my day", "anything I forgot"; "add 18 percent GST to 5000", "30 percent off 1200", "tip on 850", "note the price of rice 62 rupees a kilo", "what did I pay for rice last time", "how much petrol for 120 km" (never "plan my day"/"brief me": briefing's)
            com.example.voiceassistant.features.shop.ShopFeature::new, // "I need to purchase a Poco M8 phone", "compare prices for X", "cheapest X", "order X from Flipkart", "I want a burger", "best biryani near me", "what offers on Swiggy", "buy my grocery list on Blinkit", "how much will my shopping list cost", "I have an HDFC credit card ending 1234", "my cards", "which card should I use", and (right after a search only) "sort by price", "search another one", "add it to my cart"; reads other apps through accessibility, never presses Buy/Pay (every phrase needs a shopping app, food word, card word or a fresh search; "order <dish>" / "order biryani on Swiggy" stay the phone feature's)
            com.example.voiceassistant.features.lockscreen.LockScreenFeature::new, // "read messages on the lock screen", "stop reading messages on the lock screen", "what can you do on the lock screen"
            com.example.voiceassistant.features.shortcuts.ShortcutsFeature::new, // "when I say good night, turn on DND and set an alarm for 6", saved phrases ("good night" only after the user agreed to override), "what shortcuts do I have", "delete/change the good night shortcut"
            // Teaching names ("learn the name Kaushik", "remember how to spell X") before nicknames and memory.
            com.example.voiceassistant.features.understand.UnderstandFeature::new, // BUG-29: moved up so "forget what I taught you" / "forget my learned phrases" reach it before memory's forget: "forget what i taught you", "what have you learned", "stop guessing what I mean", "start guessing" (whole-sentence phrases only)
            com.example.voiceassistant.features.vocabulary.VocabularyFeature::new,
            com.example.voiceassistant.features.vault.VaultFeature::new, // "save my PAN card", "what's my PAN number", "when does my car insurance expire", "delete my passport details" before profile/memory/bills/docscan
            com.example.voiceassistant.features.profile.ProfileFeature::new, // owner's number/email/blood group etc. before memory and notes
            // "call Lakshmi Kumar as Amma" is a nickname, not a call; nicknames before memory/call log.
            com.example.voiceassistant.features.lists.NicknameFeature::new,
            com.example.voiceassistant.features.dialer.DialerFeature::new, // batch 14h: "make Jarvis my phone app", "switch back to Samsung phone", "is Jarvis my phone app", "open the dialer" (before callanswer)
            com.example.voiceassistant.features.callanswer.CallAnswerFeature::new, // batch 14g: "turn on call answering", "stop answering calls", "answer unknown calls for me after 20 seconds", "answer everyone except favourites", "can you answer calls for me", "how did the last answered call go", "what did the last caller say" (before callnotes and callscreen)
            com.example.voiceassistant.features.callnotes.CallNotesFeature::new, // "what did Ravi say on the call", "add a note from my last call", "stop asking after calls" before call log/notes/memory
            com.example.voiceassistant.features.callfollow.CallFollowFeature::new, // batch 14b: "turn off/on unknown caller questions", "stop asking me about unknown numbers" (the after-call save/block/skip question)
            com.example.voiceassistant.features.groupmsg.GroupMsgFeature::new, // "tell the family group I'll be late", "family group means Kutty Family" before family/messaging
            com.example.voiceassistant.features.callguard.AutoDeclineFeature::new, // "if anyone calls in the next hour text them I'm in a meeting", "decline calls till 5 except Amma", "stop declining"
            com.example.voiceassistant.features.callguard.CallScreenFeature::new, // "turn on call screening", "silence spam calls", "that was spam", "can you answer calls for me" (honest no)
            com.example.voiceassistant.features.family.FamilyFeature::new, // "remind me if I haven't called Amma in 3 days", "check in with Appa every week", "who haven't I called lately" before reminders/call log
            // Anchored call-log questions ("when did I last call Ravi") before the call built-in.
            com.example.voiceassistant.features.comms.CallLogFeature::new,
            com.example.voiceassistant.assist.EmailFeature::new, // "send an email to Ravi ...", "reply to this email" (writing; reading the inbox stays a built-in)
            // Whole-utterance "what did I miss" / "catch me up" after the call-log questions, before web search.
            com.example.voiceassistant.features.missed.MissedFeature::new,
            com.example.voiceassistant.features.world.WorldFeature::new, // "know your world", "what's the breaking news", "Tamil Nadu news" / "India news" / "world news", "today's brief"; never plain "news" (web), "brief me" (briefing), "recap my day" (dayplan)
            com.example.voiceassistant.features.digest.DigestFeature::new, // "give me a daily digest at 8 am", "digest now", "stop the digest"
            com.example.voiceassistant.features.meetingprep.MeetingPrepFeature::new, // "prep me for my next meeting", "turn off meeting prep"
            com.example.voiceassistant.features.learning.LearningFeature::new, // "teach me a (Tamil) word", "daily word at 8", "quick quiz", "explain today's news simply" (not "teach me a new word": dictionary)
            com.example.voiceassistant.features.comms.OtpFeature::new,
            com.example.voiceassistant.features.autoreply.AutoReplyFeature::new, // "auto reply to Amma and Ravi while I'm driving" before plain driving mode
            com.example.voiceassistant.features.schedmsg.SchedMsgFeature::new, // "remind Ravi in 3 days about the payment" before reminders ("remind me" is left alone)
            com.example.voiceassistant.features.triggers.TriggersFeature::new, // "remind me to buy milk when I connect to the car Bluetooth", "which Bluetooth devices do I have", "this is my car Bluetooth", "when I connect to my car start driving mode" before driving mode, geo and the Bluetooth built-in
            com.example.voiceassistant.features.comms.DrivingModeFeature::new,
            com.example.voiceassistant.features.focusfilter.FocusFilterFeature::new, // "focus mode for 2 hours", "only important notifications", "stop focus mode" (while on) before the pomodoro's stop
            com.example.voiceassistant.features.voicenote.VoiceNoteFeature::new, // "send Amma a good-night voice message on Telegram" (Jarvis's voice) before the recorder and messaging
            com.example.voiceassistant.features.recorder.RecorderFeature::new,
            com.example.voiceassistant.features.followups.FollowUpFeature::new, // "remind me if Ravi doesn't send the document by Friday", "what am I waiting for" before reminders
            // "remind me to X when I reach home" before health, meds, routines and timed reminders.
            com.example.voiceassistant.features.geo.GeoFeature::new,
            com.example.voiceassistant.features.devkit.DevkitFeature::new, // "log work: fixed the login bug", "what did I do yesterday", "give me my stand-up", "add task: review Ravi's PR, high priority, by Friday", "what's on my plate", "git command to undo the last commit", "what is HTTP 502", "255 to hex", "explain cron 0 9 * * 1-5", "search Stack Overflow for ...", "is GitHub down", "latest version of Spring Boot", "pomodoro on the login bug", "end my work day", "deploy at 4 pm", "I'm on call this week" before the reminders ("remind me to take breaks every 50 minutes", "cancel the deploy reminder"), world clock, Focus (bare "start pomodoro" stays Focus's) and the lists; every phrase needs a developer word, "my to do list" phrases pass by
            // Water / eye-break / bedtime reminders before the generic recurring reminders.
            com.example.voiceassistant.features.hud.HudFeature::new, // "use the HUD look", "use the friendly look", "switch to the technical look" (whole phrases with look/hud/buddy/mascot)
            com.example.voiceassistant.features.voicetone.VoiceToneFeature::new, // "speak in a deeper voice", "use a female voice", "use a male voice", "sound more cheerful", "speak softly", "sound calm", "what voices do you have", "reset your voice", "change your voice"; speed phrases stay with SpeechProcessor/ReplyPost
            com.example.voiceassistant.features.sheets.SheetsFeature::new, // "show my income and spends", "open my money sheet", "export my spends to Excel", "share my money sheet", "show my app usage hours", "export my app usage to Excel", "how many hours did I use Instagram this week" (whole sentences; "show my expenses", "screen time", "how long did I use X today" keep their owners); before ledger/money/expenses/health
            com.example.voiceassistant.features.health.HealthReminderFeature::new,
            com.example.voiceassistant.features.routines.HourlyTimeFeature::new,
            com.example.voiceassistant.features.alarms.AlarmListFeature::new, // "what alarms do I have", "when is my next alarm" (whole sentences; setting and cancelling alarms stay built-in)
            com.example.voiceassistant.features.routines.ReminderListFeature::new,
            com.example.voiceassistant.features.routines.RecurringReminderFeature::new,
            // Medicine tracker after routines ("remind me to take my BP tablet every day" stays there),
            // before money, lists and habits; MedsParser leaves their phrases alone.
            com.example.voiceassistant.features.meds.MedsFeature::new,
            // Time tools before media so "stop/pause the stopwatch" never reaches the music controls.
            com.example.voiceassistant.features.timetools.WorldClockFeature::new,
            com.example.voiceassistant.features.timetools.DateMathFeature::new,
            com.example.voiceassistant.features.timetools.StopwatchFeature::new,
            com.example.voiceassistant.features.timetools.FocusFeature::new,
            com.example.voiceassistant.features.fundamentals.FundFeature::new, // "analyse TCS", "fundamentals of Infosys", "tell me everything about ITC", "PE of Infosys", "is TCS expensive", "profit of Reliance last quarter", "is Tata Power's debt high", "promoter holding in Adani Ports", "did FIIs buy or sell HDFC Bank", "is any promoter share pledged in X", "market cap of ITC", "EPS/ROE/book value of X", "compare TCS and Infosys", "analyse my portfolio", "which of my stocks is most expensive" before the trader and share features and the web answers (facts only); each phrase needs a fundamentals word and a known company or "share/stock", so "how is TCS doing", "TCS share price", "dividend yield of X", "when are TCS results" keep their owners
            com.example.voiceassistant.features.markets.MarketsFeature::new, // "today's breakouts", "gold rate in Dubai", "gold and silver rates in India today", "currency update", "rupee against the euro"; information only; bare "gold rate today" etc. keep old owners
            com.example.voiceassistant.features.trader.TraderFeature::new, // "tell me when Reliance crosses 3000", "top gainers", "which sectors are strong", "international gold price", "log trade: bought 50 Tata Power at 410", "position size ...", "SIP of 5000 at 12 percent for 10 years", "NSE holidays", "nifty expiry", "when are TCS results", "any IPO open" before TamilTimes ("market holidays" must not become Tamil Nadu holidays); needs a market word in every phrase, so invest/schemes/lists/money phrases pass by (information only, never trades)
            com.example.voiceassistant.features.tamil.TamilTimesFeature::new,
            com.example.voiceassistant.features.briefing.RainAlertFeature::new,
            com.example.voiceassistant.features.wishes.WishesFeature::new, // "whose birthday is today", "send Ravi a birthday wish" (personal drafts, calendar too) before BirthdayFeature
            com.example.voiceassistant.features.briefing.BirthdayFeature::new,
            // Money needs an amount; before lists so "I bought milk for 50 rupees" is an expense.
            com.example.voiceassistant.features.splitbill.SplitBillFeature::new, // "split 2400 between Ravi, Priya and me", "who owes me", "Ravi paid me back" before pay/money
            com.example.voiceassistant.features.schemes.SchemesFeature::new, // "best interest scheme", "PPF interest rate", "where should I keep 1 lakh for 1 year", "my FD gives 6.5 percent" before invest/memory/money
            com.example.voiceassistant.features.invest.InvestFeature::new, // "how is Reliance doing", "add Infosys to my watchlist", "I bought 10 TCS at 3500", "any dividends coming", "any investment ideas" before lists/money/web answers (never trades)
            com.example.voiceassistant.features.billcards.BillCardsFeature::new, // "any pending bills", "what bills are pending", "do I have any bills to pay", "show my unpaid bills", "when is my recharge due", "mark it paid" (only after a card opened a payment app); pop-up bill cards with Pay-with buttons. P16a: the ONE answer for every general bills phrase ("any bills due", "my bills", "pay my bills", "what bills are due this week", "what do I need to pay this week"); narrow ones stay with billdue / billplan / billcheck / plan / expenses
            com.example.voiceassistant.features.billplan.BillPlanFeature::new, // "plan my bills this month", "can I afford my bills", "which bill should I pay first", "my salary comes on the 1st" (general "what bills are due ..." is billcards')
            com.example.voiceassistant.features.subscriptions.SubscriptionsFeature::new, // "what subscriptions do I have", "how much do I spend on subscriptions", "stop tracking Netflix" before expenses
            com.example.voiceassistant.features.billcheck.BillCheckFeature::new, // "did I pay the EB bill / rent / credit card" (payment SMS) before expenses' card answer and bill-due
            com.example.voiceassistant.features.pay.UpiPayFeature::new,
            com.example.voiceassistant.features.payguard.PayGuardFeature::new, // "why can't I pay in gpay", "payment app not working", "step aside for payment apps", "stop stepping aside", "that app is a payment app"
            com.example.voiceassistant.features.perms.PermsFeature::new, // batch 14k: "fix my permissions", "check my permissions", "which permissions are missing": opens the Permissions centre
            com.example.voiceassistant.features.plan.PlanFeature::new, // BUG-26: "what's my data balance", "how much data is left", "my talktime", "main balance", "my plan validity" (whole sentences; operator SMS or the USSD code; bank "my balance" stays ledger's)
            com.example.voiceassistant.features.mailsweep.MailSweepFeature::new, // "check my email", "check my mail", "read my emails", "check Gmail and Outlook", "any new email", "sweep my inbox": opens Gmail (each account) + Outlook itself, memorises the mail; NOT "check my Gmail" / "go through my Gmail" (inbox/EmailFlow), NOT "what came on Gmail" (companion)
            com.example.voiceassistant.features.companion.CompanionFeature::new, // "turn on companion mode", "companion report", "what came on Gmail", "check my WhatsApp new messages", "SMS messages today", "add this to promotional", "Flipkart is not promotional", "show my promotional messages" (then "Shall I delete them?"), "stop saving my messages", "delete all my saved messages"; "what's new" / "any new messages" / "full report" ONLY while companion mode is on; before ledger (it owned "show my promotional messages")
            com.example.voiceassistant.features.ledger.LedgerFeature::new, // "what's my balance", "balance in HDFC", "how much do I have in all accounts", "what was credited today", "what was debited from SBI yesterday", "who paid me this month", "show my last 5 transactions", "total credited and debited this month", "did my salary come", "any spam messages today", "how many promotional messages this week", "sort my messages", "the account ending 1234 is my salary account", "tell me my balance after every transaction", "show my messages", "open my money book" before expenses/money (spending, bills, "read my messages" and the phone's data balance keep their owners)
            com.example.voiceassistant.features.expenses.ExpensesFeature::new, // "how much did I spend on food", "where did my money go", credit card bills, before bill-due/SMS/money
            // One named bill's date ("when is my EMI due") and bill alerts; general bills phrases are billcards'.
            com.example.voiceassistant.features.billdue.BillDueFeature::new,
            com.example.voiceassistant.features.delivery.DeliveryFeature::new, // "any deliveries today", "what's being delivered today", "where is my order", "track my Flipkart order", "delivery heads up at 8 am", "turn off delivery alerts"
            com.example.voiceassistant.features.sms.SmsFeature::new,
            com.example.voiceassistant.features.money.MoneyFeature::new,
            // "add the Jarvis widget to my home screen" before lists and the add/note built-ins.
            com.example.voiceassistant.features.widget.WidgetFeature::new,
            com.example.voiceassistant.features.wakeword.WakeTrainingFeature::new,
            com.example.voiceassistant.features.search.PersonalSearchFeature::new,
            com.example.voiceassistant.features.lists.ListsFeature::new,
            com.example.voiceassistant.features.lists.MemoryFeature::new,
            // Camera translate ("translate this sign") before word translation.
            com.example.voiceassistant.features.ai.AskAiFeature::new,
            com.example.voiceassistant.features.inbox.InboxFeature::new, // "go through my Telegram/Gmail/Teams messages", "open WhatsApp and go through my chats" (before the WhatsApp round-up: "go through my WhatsApp messages" opens WhatsApp; "analyse" stays a summary)
            com.example.voiceassistant.features.whatsapp.WhatsAppFeature::new, // "analyse my WhatsApp messages"
            // "read this chat" / "read my WhatsApp chat with Ravi" before the general screen reader.
            com.example.voiceassistant.features.chatread.ChatReadFeature::new,
            com.example.voiceassistant.features.readaloud.ReadAloudFeature::new, // "read my last WhatsApp message from Ravi", "read that email", "read it again", "summarise it" (after a read only) before the screen reader and knowledge "read it all"
            com.example.voiceassistant.features.screen.ScreenFeature::new,
            com.example.voiceassistant.features.diary.DiaryFeature::new,
            // Bare "good morning" before noon and the morning check-in toggles, before the greeting built-in.
            com.example.voiceassistant.features.morning.MorningFeature::new,
            // "quiz me on my words" before the dictionary and the games quiz (normal pass).
            com.example.voiceassistant.features.wordquiz.WordQuizFeature::new,
            com.example.voiceassistant.features.habits.HabitFeature::new,
            com.example.voiceassistant.features.docscan.DocScanFeature::new,
            com.example.voiceassistant.features.photos.OnThisDayFeature::new, // "on this day", "my memories from this day", "what was I doing this day last year", "stop the on this day mentions" (not "in history") before photo search and knowledge
            com.example.voiceassistant.features.photos.PhotoSearchFeature::new,
            com.example.voiceassistant.features.vision.VisionFeature::new,
            com.example.voiceassistant.features.language.TranslateFeature::new,
            com.example.voiceassistant.features.language.DictionaryFeature::new,
            com.example.voiceassistant.features.places.LeaveFeature::new,
            com.example.voiceassistant.features.places.PlacesFeature::new,
            com.example.voiceassistant.features.phonehealth.PhoneHealthFeature::new, // "how's my phone", "free up space", "what's draining my battery", "unused apps", "clear cache" (all apps) before device/phone
            com.example.voiceassistant.features.irremote.IrRemoteFeature::new, // "turn off the TV", "TV volume up", "turn off the AC", "does my phone have an IR blaster" (anchored; plain "volume up" stays the phone's) before device/volume built-ins
            com.example.voiceassistant.features.device.DeviceEarlyFeature::new,
            com.example.voiceassistant.features.karaoke.KaraokeFeature::new, // batch 18: "download the karaoke model", "karaoke status", "clear karaoke cache", "make karaoke version of this song"; turning karaoke on/off is music's
            com.example.voiceassistant.features.musicui.MusicScreenFeature::new, // batch 18: "open music player", "open my songs", "open play groups", "open equalizer"; never "play ..."
            com.example.voiceassistant.features.playlists.PlaylistFeature::new, // batch 18 play groups: "create a group called Workout", "list my groups", "add this song to Workout", "play Workout", "play Kadhal from Workout"; only when the group exists; before music
            com.example.voiceassistant.features.phone.PhoneFeature::new, // hotspot/NFC/airplane switches, settings pages, rotate, timeout, volume levels, camera, split screen, apps, data usage, clipboard, cab, food (anchored phrases only)
            com.example.voiceassistant.features.music.MusicFeature::new, // "play a happy song", "play some sad songs", "play songs by Anirudh", "play X on YouTube", "tag this song as happy", next/pause/stop/what song is this while Jarvis's own music plays; radio always wins; before media's early "play ... song" rule
            com.example.voiceassistant.features.media.MediaControlFeature::new,
            com.example.voiceassistant.features.knowledge.KnowledgeFeature::new,

            // ---- NORMAL pass (after the built-ins, before open-app and web answers) ----
            com.example.voiceassistant.features.lists.RecallFeature::new,
            com.example.voiceassistant.features.comms.ContactInfoFeature::new,
            com.example.voiceassistant.features.briefing.BriefingFeature::new,
            com.example.voiceassistant.features.health.HealthFeature::new,
            com.example.voiceassistant.features.device.DeviceFeature::new,
            com.example.voiceassistant.features.tamil.TamilWisdomFeature::new,
            com.example.voiceassistant.features.games.GamesFeature::new,
            com.example.voiceassistant.features.practice.PronunciationFeature::new,
            com.example.voiceassistant.features.talklevel.TalkLevelFeature::new, // "talk less", "be more chatty", "normal talk level", "what's your talk level" (whole sentences; "be quiet"/"shut up" stay stop words, "talk normally" stays builtin:voice)
            com.example.voiceassistant.features.tts.TtsVoicesFeature::new,
            // Broad "play <anything>" last.
            com.example.voiceassistant.features.media.MediaPlayFeature::new
    );

    /** The live list: element i is built on first access and kept. Same size and order as the table. */
    public static final class Lazy extends AbstractList<Feature> {
        private final Feature[] built = new Feature[FACTORIES.size()];

        private Lazy() {}

        @Override
        public Feature get(int i) {
            Feature f = built[i];
            if (f == null) {
                synchronized (built) {
                    f = built[i];
                    if (f == null) {
                        f = FACTORIES.get(i).get();
                        built[i] = f;
                    }
                }
            }
            return f;
        }

        @Override
        public int size() {
            return built.length;
        }

        public int builtCount() {
            int n = 0;
            synchronized (built) {
                for (Feature f : built) if (f != null) n++;
            }
            return n;
        }
    }

    private static final Lazy FEATURES = new Lazy();

    private FeatureRegistry() {}

    /** A fresh lazy list (tests only). */
    static Lazy newLazy() {
        return new Lazy();
    }

    /** How many feature objects exist so far (tests and the perf report). */
    public static int builtCount() {
        return FEATURES.builtCount();
    }

    /** Number of registered features, without building any. */
    public static int size() {
        return FACTORIES.size();
    }

    /**
     * Routes the command to the first matching feature.
     *
     * @param early true for the pass before built-in commands (only features that override them)
     * @return true when a feature handled it
     */
    public static boolean dispatch(Conversation c, String command, boolean early) {
        for (Feature f : FEATURES) {
            if (f.overridesBuiltIns() != early) continue;
            boolean match;
            try {
                match = f.matches(command);
            } catch (RuntimeException e) {
                Log.e(TAG, f.id() + ".matches failed", e);
                continue;
            }
            if (!match) continue;
            // Batch 12 (decision 9): which feature claimed it, early or normal pass.
            com.example.voiceassistant.features.flight.Flight.claim(f.id(),
                    early ? com.example.voiceassistant.features.flight.FlightRecord.EARLY : com.example.voiceassistant.features.flight.FlightRecord.NORMAL);
            try {
                f.handle(c, command);
            } catch (RuntimeException e) {
                com.example.voiceassistant.features.flight.Flight.outcome(com.example.voiceassistant.features.flight.FlightRecord.ERROR);
                Log.e(TAG, f.id() + ".handle failed", e);
                c.reply(c.t("மன்னிக்கவும், அதில் ஒரு பிழை ஏற்பட்டது.", "Sorry, something went wrong with that."));
            }
            return true;
        }
        return false;
    }

    /** True when any feature (early or normal pass) would handle the command. Never handles it. */
    public static boolean matchesAny(String command) {
        for (Feature f : FEATURES) {
            try {
                if (f.matches(command)) return true;
            } catch (RuntimeException e) {
                Log.e(TAG, f.id() + ".matches failed", e);
            }
        }
        return false;
    }

    public static List<Feature> all() {
        return FEATURES;
    }
}
