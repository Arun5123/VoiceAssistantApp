package com.example.voiceassistant.features.understand;

import java.util.ArrayList;
import java.util.List;

/**
 * Real-sounding paraphrases of catalogue commands (fillers, word order, synonyms, question vs command form, Indian English,
 * half sentences, recogniser slips). Each row names the catalogue phrase it should behave like. Every fifth row (index % 5 == 4)
 * is held out: it is never printed while tuning, only counted, so the improvement is honest.
 */
final class ParaphraseSet {
    private ParaphraseSet() {}

    static final class Row {
        final String area, canonical, phrase;
        final boolean heldOut;

        Row(String area, String canonical, String phrase, boolean heldOut) {
            this.area = area;
            this.canonical = canonical;
            this.phrase = phrase;
            this.heldOut = heldOut;
        }
    }

    static final List<Row> ALL = new ArrayList<>();
    private static int n = 0;

    private static void r(String area, String canonical, String... phrases) {
        for (String p : phrases) ALL.add(new Row(area, canonical, p, n++ % 5 == 4));
    }

    static {
        r("DAY", "Brief me", "give me the morning briefing", "what's happening today brief me quickly", "morning update please", "tell me what my day looks like");
        r("DAY", "Plan the rest of my day", "help me plan what is left of the day", "organise my afternoon", "how should I spend the rest of today");
        r("DAY", "Plan tomorrow", "make a schedule for tomorrow", "plan for tomorrow please", "what is the plan for tomorrow");
        r("DAY", "What's next on my schedule", "what do I have next", "what is my next appointment", "what's coming up next");
        r("DAY", "What should I do now", "I am free now what should I do", "suggest something for me to do now");
        r("DAY", "Recap my day", "summarise my day", "how did my day go", "end of day recap");
        r("DAY", "Anything I forgot", "is there anything I have forgotten", "did I leave anything undone today", "any pending things I forgot");
        r("DAY", "What did I miss", "any missed calls or messages", "what have I missed", "did anyone call me while I was away");
        r("DAY", "Prep me for my next meeting", "get me ready for my next meeting", "prepare me for the next meeting", "meeting prep");
        r("DAY", "Give me a daily digest at 8 am", "send me a digest every day at 8 am", "daily summary at 8 am");
        r("TIME", "Set an alarm for 6 am", "wake me up at 6 am", "alarm at 6 in the morning", "can you set one alarm for 6 am", "put an alarm 6 am", "I need an alarm at 6 am");
        r("TIME", "Set a timer for 10 minutes", "start a 10 minute timer", "timer 10 minutes", "ten minutes timer");
        r("TIME", "Remind me to call Amma at 6", "remind me at 6 to call Amma", "set a reminder to call Amma at 6", "don't let me forget to call Amma at 6", "I need to call Amma at 6 remind me");
        r("TIME", "Remind me to buy milk when I reach home", "remind me about milk when I get home", "when I reach home remind me to buy milk", "tell me to buy milk when I reach home");
        r("TIME", "What am I waiting for", "what replies are pending", "who am I waiting on", "what follow ups do I have");
        r("TIME", "Focus mode for 2 hours", "let me concentrate for 2 hours", "start focus for 2 hours", "I want to focus for 2 hours");
        r("TIME", "What time is it in London", "current time in London", "London time now", "time in London");
        r("TIME", "Remind Ravi in 3 days about the payment", "in 3 days remind Ravi about the payment", "message Ravi after 3 days about the payment");
        r("CALLS", "Call Ravi", "ring up Ravi", "phone Ravi", "give Ravi a call", "can you get Ravi on the phone", "I want to talk to Ravi", "dial Ravi");
        r("CALLS", "Send a message to Ravi saying I'll be late", "text Ravi that I'll be late", "ping Ravi I'll be late", "tell Ravi I'll be late", "drop a message to Ravi saying I'll be late");
        r("CALLS", "Send an email to Ravi saying I'll be late", "mail Ravi that I'll be late", "write an email to Ravi saying I'll be late");
        r("CALLS", "Tell the family group I'll be late", "message the family group I'll be late", "inform the family group that I'll be late");
        r("CALLS", "Read my last WhatsApp message from Ravi", "what did Ravi send me on WhatsApp", "read Ravi's last WhatsApp message", "read out Ravi's last WhatsApp message");
        r("CALLS", "Go through my Telegram messages", "check my Telegram", "any new Telegram messages", "read my Telegram messages");
        r("CALLS", "Analyse my WhatsApp messages", "summarise my WhatsApp chats", "give me a summary of my WhatsApp messages");
        r("CALLS", "When did I last call Ravi", "when did I speak to Ravi last", "last time I called Ravi", "when was my last call with Ravi");
        r("CALLS", "Who haven't I called lately", "who have I not called in a while", "which family members should I call", "whom did I not talk to lately");
        r("CALLS", "Turn on call screening", "enable call screening", "start screening my calls", "screen unknown callers");
        r("CALLS", "Decline calls till 5 except Amma", "reject all calls until 5 except Amma", "don't take calls till 5 other than Amma");
        r("CALLS", "What did Ravi say on the call", "what did Ravi tell me during the call", "notes from my call with Ravi");
        r("MONEY", "I spent 250 rupees on lunch", "lunch cost me 250 rupees", "paid 250 rupees for lunch", "add an expense of 250 rupees for lunch", "spent 250 rupees on lunch today");
        r("MONEY", "How much did I spend on food", "what is my food expense", "how much have I spent on food this month", "food spending", "tell me my expenses on food");
        r("MONEY", "Plan my bills this month", "help me with my bills this month", "which bills should I pay first this month", "how to manage my bills this month");
        r("MONEY", "What subscriptions do I have", "list my subscriptions", "which subscriptions am I paying for", "what recurring payments do I have");
        r("MONEY", "Did I pay the electricity bill", "is the electricity bill paid", "have I paid the electricity bill", "was the electricity bill paid");
        r("MONEY", "Split 2400 between Ravi, Priya and me", "divide 2400 among Ravi, Priya and me", "split the bill of 2400 with Ravi and Priya");
        r("MONEY", "Add 18 percent GST to 5000", "5000 plus 18 percent GST", "what is 5000 with 18 percent GST", "GST 18 percent on 5000");
        r("MONEY", "Remove GST from 1180", "1180 without GST", "take out GST from 1180", "before GST price of 1180");
        r("MONEY", "30 percent off 1200", "1200 with 30 percent discount", "discount of 30 percent on 1200", "what is 1200 after 30 percent off");
        r("MONEY", "Tip on 850 at 10 percent", "10 percent tip on 850", "how much tip for 850 at 10 percent", "tip of 10 percent for a bill of 850");
        r("MONEY", "What did I pay for rice last time", "last time what was the price of rice", "how much was rice the last time I bought it");
        r("MONEY", "How much petrol for 120 km", "petrol cost for 120 km", "fuel needed for 120 km", "how much fuel will 120 km take");
        r("MONEY", "Best interest scheme", "which saving scheme gives the most interest", "where should I deposit for best interest", "best FD or post office scheme");
        r("HEALTH", "Did I take my medicines today", "have I taken my tablets today", "did I have my pills today", "medicine taken today");
        r("HEALTH", "Remind me to drink water", "remind me to have water", "water reminder", "make me drink water regularly");
        r("HEALTH", "Add my BP tablet at 8 am every day", "I take my BP tablet at 8 am daily", "remind me about my BP tablet at 8 every morning");
        r("MEMORY", "What's my PAN number", "tell me my PAN number", "what is my PAN", "read out my PAN card number");
        r("MEMORY", "When does my car insurance expire", "car insurance expiry date", "when is my car insurance due", "when should I renew my car insurance");
        r("MEMORY", "Where did I park", "where is my car parked", "where did I leave my car", "I forgot where I parked");
        r("MEMORY", "Save my PAN card", "store my PAN card", "keep my PAN card details safe", "add my PAN card to the vault");
        r("MEMORY", "Learn the name Kaushik", "remember the name Kaushik", "learn how to say Kaushik");
        r("ANSWERS", "Teach me a Tamil word", "tell me a new Tamil word", "word of the day in Tamil", "give me a Tamil word to learn");
        r("ANSWERS", "Quiz me on my words", "test me on my words", "quiz on the words I learned", "word quiz");
        r("ANSWERS", "Explain today's news simply", "give me today's news in simple words", "tell me the news in an easy way");
        r("TAMIL", "What is the Tamil date today", "today's Tamil date", "Tamil panchangam today", "what's today's panchang");
        r("TAMIL", "When is Rahu kalam", "rahu kalam time today", "what time is rahukalam", "tell me Rahu kalam");
        r("TAMIL", "Tamil Nadu holidays", "list of Tamil Nadu holidays", "upcoming holidays in Tamil Nadu", "when is the next Tamil Nadu holiday");
        r("PHONE", "Turn on the flashlight", "switch on the torch", "flashlight on", "put on the torch", "light on please");
        r("PHONE", "How's my phone", "how is my phone doing", "check my phone health", "is my phone okay");
        r("PHONE", "What's draining my battery", "which app is using my battery", "why is my battery draining fast", "what is eating my battery");
        r("PHONE", "Free up space", "clean up my phone storage", "my phone storage is full clear it", "I need more space on my phone");
        r("PHONE", "Turn off the TV", "switch off the TV", "TV off", "put off the television");
        r("PHONE", "Read the screen", "read what's on the screen", "read my screen aloud", "tell me what is on the screen");
        r("PLACES", "When should I leave", "what time should I leave", "when do I need to start", "when should I leave for my meeting");
        r("PLACES", "Navigate to Chennai airport", "take me to Chennai airport", "directions to Chennai airport", "how to go to Chennai airport", "route to Chennai airport");
        r("PLACES", "Where am I", "what is my current location", "which place am I in", "tell me where I am");
        r("PLACES", "Take me home", "navigate home", "I want to go home", "directions to my home", "start navigation to home");
        r("SAFETY", "Learn my voice", "train my voice", "remember my voice", "register my voice");
        r("SAFETY", "Silence spam calls", "block spam calls", "stop spam callers", "mute spam calls");
        r("MEDIA", "On this day", "photos from this day", "show me my memories of today");
        r("MEDIA", "Play Ilaiyaraaja on YouTube", "play songs of Ilaiyaraaja on YouTube", "put on some Ilaiyaraaja on YouTube");
        r("MEDIA", "Pause the music", "pause the song", "stop the music for now", "hold the music");
        r("FRIEND", "I'm sad", "I am feeling sad", "feeling low today", "I feel very down");
        r("FRIEND", "Talk to me", "can we talk", "I want to chat with you", "chat with me");
        r("FRIEND", "I have an interview tomorrow", "my interview is tomorrow", "got an interview tomorrow");
        r("FRIEND", "I got promoted", "I have got a promotion", "they promoted me today");
        r("FRIEND", "Cheer me up", "make me feel better", "say something to cheer me up");
        r("FRIEND", "Be more casual", "talk to me more casually", "speak casually");
        r("FRIEND", "Call me Chief", "address me as Chief", "my nickname is Chief");
        r("FRIEND", "What's going on in my life", "what do you remember about my life", "what events do you know about me");
        r("DEV", "Log work: fixed the login bug", "note in my work log that I fixed the login bug", "add to work log fixed the login bug");
        r("DEV", "Give me my stand-up", "prepare my standup", "what's my standup", "stand up report");
        r("DEV", "What's on my plate", "what tasks do I have", "show my open tasks", "list my pending tasks");
        r("DEV", "What is HTTP 502", "meaning of HTTP 502", "explain HTTP error 502", "HTTP 502 means what");
        r("DEV", "Git command to undo the last commit", "how do I undo the last commit in git", "git undo last commit");
        r("DEV", "Convert 255 to hex", "255 in hexadecimal", "hex of 255");
        r("DEV", "Is GitHub down", "is GitHub working", "GitHub status");
        r("DEV", "Latest version of okhttp", "what is the newest okhttp version", "okhttp latest release");
        r("DEV", "Start a pomodoro on the login bug", "pomodoro for the login bug", "begin a pomodoro on login bug");
        r("DEV", "End my work day", "I'm done for the day", "wrap up my work day");
        r("TRADE", "How is Reliance doing", "Reliance share price", "what's Reliance trading at", "how's Reliance stock", "Reliance stock status", "show me Reliance price");
        r("TRADE", "How is the market", "how is the stock market today", "market status");
        r("TRADE", "Top gainers and losers", "which stocks are up and down today", "biggest movers today", "top gainers today");
        r("TRADE", "Tell me when Reliance crosses 3000", "alert me when Reliance goes above 3000", "notify me if Reliance crosses 3000");
        r("TRADE", "Which sectors are strong today", "which sectors are doing well today", "strongest sector today");
        r("TRADE", "International gold price", "gold price in the world market", "global gold rate");
        r("TRADE", "What is my win rate", "what's my trading win percentage", "win rate of my trades");
        r("TRADE", "SIP of 5000 a month at 12 percent for 10 years", "if I invest 5000 monthly at 12 percent for 10 years", "5000 per month SIP at 12 percent for 10 years what will I get");
        r("TRADE", "NSE holidays", "when is the market closed", "stock market holidays");
        r("TRADE", "When is the Nifty expiry", "Nifty expiry date", "next Nifty expiry");
        r("TRADE", "Add Infosys to my watchlist", "put Infosys on my watchlist", "watch Infosys for me", "add Infosys to watch list");
        r("TRADE", "I bought 10 TCS at 3500", "bought 10 shares of TCS at 3500", "I purchased 10 TCS for 3500");
        r("TRADE", "Any dividends coming", "which stocks will give dividend soon", "upcoming dividends");
        r("EASY", "Speak simply", "talk in simple words", "use easy words", "explain in simple language always");
        r("EASY", "Show big buttons", "make the buttons big", "large buttons please");
        r("EASY", "Explain this letter", "read this letter and explain", "what does this letter say");
        r("EASY", "Is this message a scam", "is this SMS fake", "is this a fraud message", "check if this message is a scam");
        r("EASY", "How do I send money", "how to send money through GPay", "teach me to send money");
        r("EASY", "How do I get a ration card", "how can I apply for a ration card", "steps to get a ration card");
        r("EASY", "Emergency numbers", "police and ambulance numbers", "emergency phone numbers", "helpline numbers");
        r("EASY", "Who sent the last message", "who messaged me last", "who was the last message from");
    }
}
