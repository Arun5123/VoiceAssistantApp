package com.example.voiceassistant.features.understand;

import java.util.ArrayList;
import java.util.List;

/**
 * A second set of paraphrases written after the matcher existed, in the looser way people really talk (word order flipped,
 * half sentences, Indian English, recogniser slips). Measured once before any tuning, then only used as a floor.
 */
final class BlindSet {
    private BlindSet() {}

    static final List<String[]> ROWS = new ArrayList<>();

    private static void r(String area, String canonical, String... phrases) {
        for (String p : phrases) ROWS.add(new String[] {area, canonical, p});
    }

    static {
        r("DAY", "Brief me", "any updates for me this morning", "tell me the headlines of my day");
        r("DAY", "Plan tomorrow", "tomorrow's plan", "set up my tomorrow");
        r("DAY", "What did I miss", "who called me", "did I get any calls");
        r("DAY", "Anything I forgot", "check whether I forgot something");
        r("DAY", "Recap my day", "give me a quick recap of the day");
        r("DAY", "What's next on my schedule", "next meeting what is it");
        r("TIME", "Set an alarm for 6 am", "wake me up tomorrow at 6 am", "alaram for 6 am", "I want to get up at 6 am set alarm");
        r("TIME", "Set a timer for 10 minutes", "set timer 10 minutes", "give me a 10 minutes countdown");
        r("TIME", "Remind me to call Amma at 6", "remind me that I have to call Amma at 6", "please remind me call Amma at 6");
        r("TIME", "Focus mode for 2 hours", "no disturbance for 2 hours focus mode");
        r("CALLS", "Call Ravi", "make a call to Ravi", "phone Ravi please", "I need to speak with Ravi", "get me Ravi");
        r("CALLS", "Send a message to Ravi saying I'll be late", "send Ravi a text I'll be late", "message Ravi I'll be late");
        r("CALLS", "Send an email to Ravi saying I'll be late", "send mail to Ravi I'll be late");
        r("CALLS", "Read my last WhatsApp message from Ravi", "what did Ravi last message me on WhatsApp");
        r("CALLS", "When did I last call Ravi", "when I last spoke with Ravi");
        r("CALLS", "Turn on call screening", "screen the calls for me");
        r("MONEY", "How much did I spend on food", "food expenses this month", "how much money went on food");
        r("MONEY", "What subscriptions do I have", "show me all my subscriptions");
        r("MONEY", "Add 18 percent GST to 5000", "calculate 5000 plus GST at 18 percent", "5000 with GST 18 percent");
        r("MONEY", "30 percent off 1200", "1200 rupees 30 percent discount price");
        r("MONEY", "How much petrol for 120 km", "petrol required for a 120 km trip");
        r("MONEY", "Best interest scheme", "which scheme has the best interest");
        r("MONEY", "Did I pay the electricity bill", "electricity bill paid or not");
        r("MONEY", "I spent 250 rupees on lunch", "250 rupees for lunch spent");
        r("MONEY", "Split 2400 between Ravi, Priya and me", "split 2400 among Ravi Priya and me");
        r("HEALTH", "Did I take my medicines today", "did I take today's medicines");
        r("HEALTH", "Remind me to drink water", "remind me for drinking water");
        r("MEMORY", "When does my car insurance expire", "my car insurance when is it expiring");
        r("MEMORY", "Where did I park", "where have I parked my car");
        r("MEMORY", "What's my PAN number", "my PAN number what is it");
        r("ANSWERS", "Teach me a Tamil word", "teach me one new Tamil word");
        r("ANSWERS", "Explain today's news simply", "simple explanation of today's news");
        r("TAMIL", "What is the Tamil date today", "what's the Tamil date");
        r("TAMIL", "When is Rahu kalam", "rahu kaalam now", "what is the rahu kalam time");
        r("TAMIL", "Tamil Nadu holidays", "TN government holidays list");
        r("PHONE", "How's my phone", "what is the health of my phone");
        r("PHONE", "What's draining my battery", "battery is draining too fast why");
        r("PHONE", "Free up space", "my storage is full");
        r("PHONE", "Turn off the TV", "can you turn the TV off");
        r("PHONE", "Turn on the flashlight", "I need the flashlight on");
        r("PHONE", "Read the screen", "read out the screen");
        r("PLACES", "When should I leave", "when do I have to leave for the meeting");
        r("PLACES", "Navigate to Chennai airport", "guide me to Chennai airport");
        r("PLACES", "Where am I", "where exactly am I right now");
        r("PLACES", "Take me home", "go back home navigation");
        r("SAFETY", "Silence spam calls", "block the spam callers");
        r("SAFETY", "Learn my voice", "teach you my voice");
        r("MEDIA", "Pause the music", "can you pause the music");
        r("MEDIA", "Play Ilaiyaraaja on YouTube", "YouTube Ilaiyaraaja songs play");
        r("FRIEND", "I'm sad", "I am so sad today");
        r("FRIEND", "Talk to me", "talk with me for a while");
        r("FRIEND", "I got promoted", "I got the promotion today");
        r("DEV", "Convert 255 to hex", "what is 255 in hex");
        r("DEV", "Give me my stand-up", "I need my standup notes");
        r("DEV", "What's on my plate", "what tasks are pending for me");
        r("TRADE", "How is Reliance doing", "Reliance price now", "tell me Reliance share rate", "how is Reliance share today");
        r("TRADE", "Add Infosys to my watchlist", "I want to watch Infosys");
        r("TRADE", "How is the market", "what's the market doing today");
        r("TRADE", "Any dividends coming", "any dividend announcements soon");
        r("TRADE", "International gold price", "gold rate worldwide");
        r("TRADE", "NSE holidays", "list of NSE holidays this year");
        r("TRADE", "I bought 10 TCS at 3500", "I bought ten shares TCS 3500");
        r("EASY", "Speak simply", "please speak in simple english");
        r("EASY", "Emergency numbers", "give me police ambulance number");
        r("EASY", "Is this message a scam", "is this a scam sms");
        r("EASY", "How do I get a ration card", "how to get ration card");
        r("EASY", "Who sent the last message", "last message who sent");
    }
}
