package com.example.voiceassistant.features.understand;

import java.util.ArrayList;
import java.util.List;

/**
 * The commands the intent matcher knows, by area. Each is the exact canonical command a feature already handles plus the
 * different ways people ask for it. Flag "s" = only reads or computes (may run at once on a very close match); "b" = a
 * built-in of the command router. Any other template is only proposed with "Did you mean ...?".
 * Every canonical command is checked against the real registry by a test, and again at run time before it is ever offered.
 */
final class Templates {
    private Templates() {}

    static final List<Template> ALL = new ArrayList<>();

    private static void t(String ref, String canonical, String flags, String... variants) {
        ALL.add(new Template(ref, canonical, flags, variants));
    }

    static {
        // ---- your day
        t("Brief me", "brief me", "s", "give me my briefing", "morning briefing", "morning update", "what is happening today", "update me on today", "brief me on the day", "tell me the headlines of my day", "headlines for my day");
        t("Plan the rest of my day", "plan the rest of my day", "s", "plan what is left of today", "organise my afternoon", "organise my evening",
                "how should I spend the rest of today", "help me plan the remaining day", "schedule the rest of my day", "plan my evening");
        t("Plan tomorrow", "plan tomorrow", "s", "make a schedule for tomorrow", "schedule tomorrow for me", "what should tomorrow look like", "organise tomorrow",
                "plan for tomorrow", "prepare a plan for tomorrow", "arrange my tomorrow", "set up tomorrow", "set up my tomorrow");
        t("What's next on my schedule", "what's next on my schedule", "s", "what is my next appointment", "what comes next", "what is coming up next", "next thing on my agenda",
                "what do I have next", "what is next in my calendar", "what is my next event");
        t("What should I do now", "what should I do now", "s", "I am free what should I do", "suggest something to do", "I have free time what can I do", "I am free now", "I am free what can I do now");
        t("Recap my day", "recap my day", "s", "summarise my day", "how was my day", "how did my day go", "end of day summary", "review my day", "wrap up my day");
        t("Anything I forgot", "anything I forgot", "s", "is there anything I have forgotten", "did I forget something", "any pending things I forgot", "anything left undone", "did I leave anything undone today", "check if I forgot anything", "check whether I forgot something");
        t("What did I miss", "what did I miss", "s", "any missed calls", "what have I missed", "did anyone call me", "missed calls and messages", "catch me up on what I missed", "anyone called while I was away", "who called me", "did I get any calls", "any calls for me", "any calls or messages while I was out");
        t("Prep me for my next meeting", "prep me for my next meeting", "s", "prepare me for the next meeting", "get me ready for my next meeting", "meeting preparation", "meeting prep", "ready me for the meeting");
        t("Give me a daily digest at 8 am", "give me a daily digest at {time}", "", "send me a digest at {time}", "daily summary at {time}", "every day at {time} give me a digest", "digest daily at {time}");
        // ---- alarms, reminders, timers
        t("Set an alarm for 6 am", "set an alarm for {time}", "b", "wake me up at {time}", "alarm at {time}", "set one alarm for {time}", "I need an alarm at {time}", "put an alarm at {time}", "alarm for {time}", "wake me at {time}");
        t("Set a timer for 10 minutes", "set a timer for {time}", "b", "start a {time} timer", "timer for {time}", "count down {time}", "countdown {time}", "{time} timer", "start timer for {time}");
        t("Remind me to call Amma at 6", "remind me to {thing} at {time}", "b", "remind me at {time} to {thing}", "set a reminder to {thing} at {time}", "do not let me forget to {thing} at {time}",
                "reminder to {thing} at {time}", "I should {thing} at {time} remind me");
        t("Remind me to buy milk when I reach home", "remind me to {thing} when I reach home", "", "remind me about {thing} when I get home", "when I reach home remind me to {thing}",
                "tell me to {thing} when I reach home", "when I get home remind me to {thing}");
        t("What am I waiting for", "what am I waiting for", "s", "what replies are pending", "who am I waiting on", "what follow ups do I have", "any follow ups pending", "pending follow ups");
        t("Focus mode for 2 hours", "focus mode for {time}", "", "let me concentrate for {time}", "start focus for {time}", "I want to focus for {time}", "focus for {time}", "I need to focus for {time}", "no disturbance for {time}", "do not disturb me for {time}");
        t("What time is it in London", "what time is it in {place}", "s", "current time in {place}", "{place} time now", "time in {place}", "what is the time in {place}", "what is the time now in {place}");
        t("Remind Ravi in 3 days about the payment", "remind {name} in {time} about {thing}", "", "in {time} remind {name} about {thing}", "message {name} after {time} about {thing}", "after {time} tell {name} about {thing}");
        // ---- calls, messages, email
        t("Call Ravi", "call {name}", "b", "ring up {name}", "phone {name}", "give {name} a call", "get {name} on the phone", "I want to talk to {name}", "I want to speak to {name}", "dial {name}",
                "make a call to {name}", "call up {name}", "connect me to {name}", "can you call {name}");
        t("Send a message to Ravi saying I'll be late", "send a message to {name} saying {text}", "b", "text {name} that {text}", "ping {name} {text}",
                "drop a message to {name} {text}", "message {name} {text}", "send {name} a message {text}", "inform {name} that {text}", "message {name} that {text}", "send a text to {name} {text}");
        t("Send an email to Ravi saying I'll be late", "send an email to {name} saying {text}", "", "mail {name} that {text}", "write an email to {name} {text}", "email {name} saying {text}",
                "send a mail to {name} saying {text}", "email {name} that {text}");
        t("Tell the family group I'll be late", "tell the {name} group {text}", "", "message the {name} group {text}", "inform the {name} group that {text}", "send to the {name} group {text}", "tell {name} group {text}");
        t("Read my last WhatsApp message from Ravi", "read my last whatsapp message from {name}", "s", "what did {name} send me on whatsapp", "read {name} last whatsapp message", "read out {name} last whatsapp",
                "read the last whatsapp from {name}", "last whatsapp message of {name}");
        t("Go through my Telegram messages", "go through my telegram messages", "s", "check my telegram", "any new telegram messages", "read my telegram messages", "telegram messages", "check telegram messages");
        t("Analyse my WhatsApp messages", "analyse my whatsapp messages", "s", "summarise my whatsapp chats", "summary of my whatsapp messages", "give me a whatsapp summary", "analyse my whatsapp chats", "whatsapp analysis");
        t("When did I last call Ravi", "when did I last call {name}", "s", "when did I speak to {name} last", "last time I called {name}", "when was my last call with {name}", "when did I last talk to {name}", "when I last spoke with {name}", "when did I last speak with {name}");
        t("Who haven't I called lately", "who haven't I called lately", "s", "who have I not called in a while", "which family members should I call", "whom did I not talk to lately", "who should I call", "who have I not spoken to");
        t("Turn on call screening", "turn on call screening", "", "enable call screening", "start screening my calls", "screen unknown callers", "screen my calls");
        t("Decline calls till 5 except Amma", "decline calls till {time} except {name}", "", "reject all calls until {time} except {name}", "do not take calls till {time} other than {name}", "block calls till {time} except {name}");
        t("What did Ravi say on the call", "what did {name} say on the call", "s", "what did {name} tell me during the call", "notes from my call with {name}", "what did {name} say in the call");
        // ---- money
        t("I spent 250 rupees on lunch", "I spent {num} rupees on {thing}", "", "{thing} cost me {num} rupees", "paid {num} rupees for {thing}", "add an expense of {num} rupees for {thing}", "spent {num} on {thing}",
                "I paid {num} for {thing}", "bought {thing} for {num} rupees");
        t("How much did I spend on food", "how much did I spend on {thing}", "s", "what is my {thing} expense", "how much have I spent on {thing} this month", "{thing} spending", "my expenses on {thing}",
                "spending on {thing}", "{thing} expenses", "tell me my expenses on {thing}", "how much money went on {thing}", "{thing} expenses this month");
        t("Plan my bills this month", "plan my bills this month", "s", "help me with my bills this month", "which bills should I pay first", "how to manage my bills", "organise my bills", "bill plan", "plan my bills");
        t("What subscriptions do I have", "what subscriptions do I have", "s", "list my subscriptions", "which subscriptions am I paying for", "what recurring payments do I have", "my subscriptions", "show subscriptions");
        t("Did I pay the electricity bill", "did I pay the {thing} bill", "s", "is the {thing} bill paid", "have I paid the {thing} bill", "was the {thing} bill paid", "{thing} bill paid or not");
        t("Split 2400 between Ravi, Priya and me", "split {num} between {thing}", "s", "divide {num} among {thing}", "split the bill of {num} with {thing}");
        t("Add 18 percent GST to 5000", "add {pct} percent GST to {amt}", "s", "{amt} plus {pct} percent GST", "{amt} with {pct} percent GST", "GST {pct} percent on {amt}", "what is {amt} including {pct} percent GST");
        t("Remove GST from 1180", "remove GST from {amt}", "s", "{amt} without GST", "take out GST from {amt}", "before GST price of {amt}", "exclude GST from {amt}", "{amt} excluding GST", "price before GST {amt}");
        t("30 percent off 1200", "{pct} percent off {amt}", "s", "{amt} with {pct} percent discount", "discount of {pct} percent on {amt}", "{amt} after {pct} percent off", "{pct} percent discount on {amt}", "{amt} rupees {pct} percent discount price");
        t("Tip on 850 at 10 percent", "tip on {amt} at {pct} percent", "s", "{pct} percent tip on {amt}", "how much tip for {amt} at {pct} percent", "tip of {pct} percent for a bill of {amt}", "tip {pct} percent {amt}");
        t("What did I pay for rice last time", "what did I pay for {thing} last time", "s", "last time what was the price of {thing}", "how much was {thing} the last time", "what was the price of {thing} last time I bought");
        t("How much petrol for 120 km", "how much petrol for {num} km", "s", "petrol cost for {num} km", "fuel needed for {num} km", "how much fuel will {num} km take", "fuel for {num} km", "petrol required for a {num} km trip", "how much petrol do I need for {num} km");
        t("Best interest scheme", "best interest scheme", "s", "which saving scheme gives the most interest", "where should I deposit for best interest", "best fd scheme", "best savings scheme", "which scheme gives best interest");
        // ---- health
        t("Did I take my medicines today", "did I take my medicines today", "s", "have I taken my tablets today", "did I have my pills today", "medicine taken today", "did I take my medicine", "have I taken my medicines");
        t("Remind me to drink water", "remind me to drink water", "", "remind me to have water", "water reminder", "make me drink water regularly", "keep reminding me to drink water");
        t("Add my BP tablet at 8 am every day", "add my {thing} tablet at {time} every day", "", "I take my {thing} tablet at {time} daily", "remind me about my {thing} tablet at {time} every morning", "add {thing} tablet at {time} daily");
        // ---- memory
        for (String doc : new String[] {"PAN", "Aadhaar"}) {
            t("What's my PAN number", "what's my " + doc + " number", "s", "tell me my " + doc + " number", "what is my " + doc, "read out my " + doc + " number", "my " + doc + " number please");
            t("Save my PAN card", "save my " + doc + " card", "", "store my " + doc + " card", "keep my " + doc + " card details safe", "add my " + doc + " card to the vault", "save " + doc + " card details");
        }
        t("When does my car insurance expire", "when does my car insurance expire", "s", "car insurance expiry date", "when is my car insurance due", "when should I renew my car insurance", "car insurance renewal date", "when does my car insurance end");
        t("Where did I park", "where did I park", "s", "where is my car parked", "where did I leave my car", "I forgot where I parked", "where is my car", "where did I park my car");
        t("Learn the name Kaushik", "learn the name {name}", "", "remember the name {name}", "learn how to say {name}", "learn the name {name} spelling");
        // ---- answers and learning
        t("Teach me a Tamil word", "teach me a Tamil word", "s", "tell me a new Tamil word", "word of the day in Tamil", "give me a Tamil word to learn", "new Tamil word", "Tamil word of the day");
        t("Quiz me on my words", "quiz me on my words", "s", "test me on my words", "quiz on the words I learned", "word quiz", "quiz me on words I learned", "test my vocabulary");
        t("Explain today's news simply", "explain today's news simply", "s", "give me today's news in simple words", "tell me the news in an easy way", "simple news", "news in simple language", "explain the news simply");
        t("Translate this sign", "translate this sign", "s", "what does this sign say", "translate what the camera sees", "translate this board");
        // ---- Tamil calendar
        t("What is the Tamil date today", "what is the Tamil date today", "s", "today's Tamil date", "Tamil panchangam today", "what is today's panchang", "Tamil calendar today", "panchangam for today", "Tamil date");
        t("When is Rahu kalam", "when is Rahu kalam", "s", "Rahu kalam time today", "what time is rahukalam", "tell me Rahu kalam", "Rahu kalam today");
        t("Tamil Nadu holidays", "Tamil Nadu holidays", "s", "list of Tamil Nadu holidays", "upcoming holidays in Tamil Nadu", "when is the next Tamil Nadu holiday", "TN holidays", "next holiday in Tamil Nadu");
        // ---- phone
        t("Turn on the flashlight", "turn on the flashlight", "b", "switch on the torch", "flashlight on", "put on the torch", "torch on", "enable flashlight", "turn the torch on");
        t(null, "turn off the flashlight", "b", "switch off the torch", "flashlight off", "torch off", "put off the torch", "turn the torch off");
        t("How's my phone", "how's my phone", "s", "how is my phone doing", "check my phone health", "is my phone okay", "phone health", "how is my phone", "what is the health of my phone");
        t("What's draining my battery", "what's draining my battery", "s", "which app is using my battery", "why is my battery draining fast", "what is eating my battery", "battery draining reason", "which app uses most battery");
        t("Free up space", "free up space", "", "clean up my phone storage", "my phone storage is full", "I need more space on my phone", "clear space on my phone", "free some storage");
        t("Turn off the TV", "turn off the TV", "", "switch off the TV", "TV off", "put off the television", "turn the TV off", "shut the TV");
        t("Read the screen", "read the screen", "s", "read what is on the screen", "read my screen aloud", "tell me what is on the screen", "read screen", "what does the screen say");
        // ---- places
        t("When should I leave", "when should I leave", "s", "what time should I leave", "when do I need to start", "when should I leave for my meeting", "when do I have to leave", "what time do I need to leave");
        t("Navigate to Chennai airport", "navigate to {place}", "", "take me to {place}", "directions to {place}", "how to go to {place}", "route to {place}", "how do I reach {place}", "drive me to {place}", "guide me to {place}", "navigation to {place}", "get me directions to {place}");
        t("Where am I", "where am I", "s", "what is my current location", "which place am I in", "tell me where I am", "my location", "current location", "where exactly am I right now", "where am I right now");
        t("Take me home", "take me home", "", "navigate home", "I want to go home", "directions to my home", "start navigation to home", "route home", "go home");
        // ---- safety
        t("Learn my voice", "learn my voice", "", "train my voice", "remember my voice", "register my voice", "enroll my voice", "voice training");
        t("Silence spam calls", "silence spam calls", "", "block spam calls", "stop spam callers", "mute spam calls", "no more spam calls", "stop spam calls");
        // ---- media
        t("On this day", "on this day", "s", "photos from this day", "show me my memories of today", "memories from this day", "what happened on this day in my photos", "on this day in my photos", "my memories today");
        t("Play Ilaiyaraaja on YouTube", "play {thing} on YouTube", "", "play songs of {thing} on YouTube", "put on some {thing} on YouTube", "play {thing} songs on YouTube", "I want to listen to {thing} on YouTube", "YouTube play {thing}");
        t("Pause the music", "pause the music", "s", "pause the song", "stop the music for now", "hold the music", "pause music", "pause the track");
        // ---- friend
        t("I'm sad", "I'm sad", "s", "I am feeling sad", "feeling low today", "I feel very down", "I am feeling low", "I feel sad", "feeling depressed", "I am unhappy");
        t("Talk to me", "talk to me", "s", "can we talk", "I want to chat with you", "chat with me", "let us talk", "let us chat", "I want to talk to you", "talk with me for a while", "talk with me");
        t("I have an interview tomorrow", "I have an interview tomorrow", "s", "my interview is tomorrow", "got an interview tomorrow", "tomorrow I have an interview", "I have a job interview tomorrow");
        t("I got promoted", "I got promoted", "s", "I have got a promotion", "they promoted me today", "I got a promotion", "my promotion came through", "I was promoted", "good news I got promoted");
        t("Cheer me up", "cheer me up", "s", "make me feel better", "say something to cheer me up", "I need cheering up", "make me happy", "lift my mood", "cheer me");
        t("Be more casual", "be more casual", "", "talk to me more casually", "speak casually", "be casual with me", "be less formal", "talk like a friend");
        t("Call me Chief", "call me {name}", "", "address me as {name}", "my nickname is {name}", "call me by the name {name}", "you can call me {name}");
        t("What's going on in my life", "what's going on in my life", "s", "what do you remember about my life", "what events do you know about me", "what is happening in my life", "what do you know about my life");
        // ---- developer
        t("Log work: fixed the login bug", "log work: {text}", "", "note in my work log that {text}", "add to work log {text}", "log my work {text}", "work log {text}");
        t("Give me my stand-up", "give me my stand-up", "s", "prepare my standup", "what is my standup", "standup report", "standup update", "my standup", "I need my standup notes", "standup notes");
        t("What's on my plate", "what's on my plate", "s", "what tasks do I have", "show my open tasks", "list my pending tasks", "my pending tasks", "what work is pending");
        t("What is HTTP 502", "what is HTTP {num}", "s", "meaning of HTTP {num}", "explain HTTP error {num}", "HTTP {num} means what", "what does HTTP {num} mean", "HTTP status {num}");
        t("Git command to undo the last commit", "git command to undo the last commit", "s", "how do I undo the last commit in git", "git undo last commit", "undo last commit git", "revert my last git commit");
        t("Convert 255 to hex", "convert {num} to hex", "s", "{num} in hexadecimal", "hex of {num}", "{num} to hex", "convert {num} to hexadecimal", "hexadecimal of {num}");
        t("Is GitHub down", "is GitHub down", "s", "is GitHub working", "GitHub status", "is GitHub up", "GitHub outage", "is GitHub not working");
        t("Latest version of okhttp", "latest version of {thing}", "s", "what is the newest {thing} version", "{thing} latest release", "newest version of {thing}", "latest {thing} version", "current version of {thing}");
        t("Start a pomodoro on the login bug", "start a pomodoro on {thing}", "", "pomodoro for {thing}", "begin a pomodoro on {thing}", "start pomodoro {thing}", "pomodoro on {thing}");
        t("End my work day", "end my work day", "", "I am done for the day", "wrap up my work day", "finish my work day", "end of work day", "close my work day");
        // ---- trader
        t("How is Reliance doing", "how is {co} doing", "s", "{co} share price", "what is {co} trading at", "how is {co} stock", "{co} stock status", "show me {co} price", "{co} stock price", "price of {co}", "{co} quote", "what is the price of {co} share");
        t("How is the market", "how is the market", "s", "how is the stock market today", "market status", "how is the stock market", "how is nifty doing", "how is sensex", "stock market update", "market update", "what is the market doing today", "how is the market doing today");
        t("Top gainers and losers", "top gainers and losers", "s", "which stocks are up and down today", "biggest movers today", "top gainers today", "top losers today", "stocks that moved most today", "market movers");
        t("Tell me when Reliance crosses 3000", "tell me when {co} crosses {amt}", "", "alert me when {co} goes above {amt}", "notify me if {co} crosses {amt}", "let me know when {co} reaches {amt}", "alert me if {co} touches {amt}", "set a price alert for {co} at {amt}");
        t("Which sectors are strong today", "which sectors are strong today", "s", "which sectors are doing well today", "strongest sector today", "best performing sectors today", "sector performance today", "which sector is strong");
        t("International gold price", "international gold price", "s", "gold price in the world market", "global gold rate", "world gold price", "gold price globally", "gold price in dollars", "gold rate worldwide", "gold price worldwide");
        t("What is my win rate", "what is my win rate", "s", "what is my trading win percentage", "win rate of my trades", "my win rate", "how many of my trades won", "trading win rate");
        t("SIP of 5000 a month at 12 percent for 10 years", "SIP of {amt} a month at {pct} percent for {yrs} years", "s", "if I invest {amt} monthly at {pct} percent for {yrs} years", "{amt} per month SIP at {pct} percent for {yrs} years what will I get", "monthly SIP {amt} {pct} percent {yrs} years");
        t("NSE holidays", "NSE holidays", "s", "when is the market closed", "stock market holidays", "market holidays", "NSE holiday list", "which days is the market closed", "trading holidays");
        t("When is the Nifty expiry", "when is the Nifty expiry", "s", "Nifty expiry date", "next Nifty expiry", "when does Nifty expire", "Nifty expiry day", "when is the next Nifty expiry");
        t("Add Infosys to my watchlist", "add {co} to my watchlist", "", "put {co} on my watchlist", "watch {co} for me", "add {co} to watch list", "track {co} for me", "follow {co} stock", "I want to watch {co}", "keep an eye on {co}");
        t("I bought 10 TCS at 3500", "I bought {num} {co} at {amt}", "", "bought {num} shares of {co} at {amt}", "I purchased {num} {co} for {amt}", "bought {num} {co} shares at {amt}");
        t("Any dividends coming", "any dividends coming", "s", "which stocks will give dividend soon", "upcoming dividends", "any dividend soon", "dividends this month", "which companies are paying dividend");
        // ---- simple mode
        t("Speak simply", "speak simply", "", "talk in simple words", "use easy words", "explain in simple language always", "speak in simple language", "talk simply", "use simple language");
        t("Show big buttons", "show big buttons", "", "make the buttons big", "large buttons please", "bigger buttons", "use large buttons", "big button mode");
        t("Explain this letter", "explain this letter", "s", "read this letter and explain", "what does this letter say", "tell me what this letter says", "read this letter");
        t("Is this message a scam", "is this message a scam", "s", "is this SMS fake", "is this a fraud message", "check if this message is a scam", "is this message fraud", "is this message genuine", "is this SMS a scam");
        t("How do I send money", "how do I send money", "s", "how to send money through GPay", "teach me to send money", "how to pay using UPI", "how can I send money", "steps to send money");
        t("How do I get a ration card", "how do I get a ration card", "s", "how can I apply for a ration card", "steps to get a ration card", "how to apply for ration card", "ration card application", "process of getting ration card");
        t("Emergency numbers", "emergency numbers", "s", "police and ambulance numbers", "emergency phone numbers", "helpline numbers", "emergency helpline", "number for police", "ambulance number");
        t("Who sent the last message", "who sent the last message", "s", "who messaged me last", "who was the last message from", "last message sender", "who texted me last", "who sent me the last SMS");
        // ---- targets of the ledger and cards workstreams (offered only when a registered feature takes the canonical command)
        t(null, "what's my balance", "s", "how much cash do I have", "how much money do I have", "what's my bank balance", "check my balance", "balance enquiry", "how much is in my account", "tell me my balance");
        t(null, "how much money do I have in all accounts", "s", "total balance in all my accounts", "balance of all accounts", "how much do I have in all accounts", "my total money across accounts");
    }
}
