package com.example.voiceassistant.features.lockscreen;

import static org.junit.Assert.assertEquals;

import com.example.voiceassistant.features.lockscreen.LockPolicy.Verdict;

import org.junit.Test;

public class LockPolicyTest {

    private static void check(Verdict expected, boolean readOnLock, String... commands) {
        for (String c : commands) {
            assertEquals(c, expected, LockPolicy.classify(c, readOnLock));
        }
    }

    @Test
    public void safeQuestionsAnswerWhileLocked() {
        check(Verdict.SAFE, false,
                "what time is it", "what's the time", "what is the date today", "what day is it",
                "what's the weather", "will it rain tomorrow", "is the sky clear today", "how hot is it in chennai",
                "what is 25 times 4", "what's 15 percent of 2400", "convert 100 dollars to rupees",
                "who is the prime minister of india", "how far is the moon", "what is the capital of france",
                "tell me a joke", "tell me a story", "how do you say good night in french",
                "what's my battery", "battery level", "how much charge is left",
                "what's the cricket score", "what's in the news today", "what is term insurance",
                "good morning", "thank you", "stop", "forget it", "never mind", "where am i",
                "what is the pin code of chennai", "how many planets are there");
    }

    @Test
    public void alarmsTimersRemindersAndControlsAreSafe() {
        check(Verdict.SAFE, false,
                "set an alarm for 6 am", "wake me up at 5 30", "what alarms do i have", "when is my next alarm",
                "turn off my alarm", "snooze", "set a timer for 10 minutes", "how much time is left on the timer",
                "start the stopwatch", "stop the stopwatch", "remind me to call ravi at 5", "remind me to send the report tomorrow",
                "set a reminder to pay the eb bill", "turn on the torch", "torch off",
                "pause", "next song", "volume up", "turn it down", "mute", "play the radio",
                "speak slower", "reply in tamil", "talk in english");
    }

    @Test
    public void emergenciesAreAlwaysAllowed() {
        check(Verdict.SAFE, false,
                "sos", "emergency", "help me", "i need help", "call an ambulance", "call the police", "call 112",
                "dial 108", "find my phone", "i have fallen");
    }

    @Test
    public void messageQuestionsGiveOnlyCountAndNames() {
        check(Verdict.MESSAGE_COUNT, false,
                "any messages", "any new messages", "any messages from amma", "do i have any messages",
                "did i get any whatsapp messages", "how many unread messages", "who messaged me", "did amma message me",
                "has ravi replied", "did priya reply", "any emails", "did i get any email from hdfc", "what did i miss",
                "catch me up", "notifications", "what are my notifications", "is there anything from ravi");
    }

    @Test
    public void callQuestionsAreSafe() {
        check(Verdict.SAFE, false, "any missed calls", "who called me", "did ravi call", "did amma call me");
    }

    @Test
    public void readingContentNeedsUnlock() {
        check(Verdict.UNLOCK, false,
                "read my messages", "read my last whatsapp message from ravi", "read the message from amma",
                "read that email", "read my latest email", "read it again", "read it", "summarise it", "summarize that email",
                "give me the gist", "what did ravi say", "what did amma say on whatsapp", "what does the message say",
                "go through my whatsapp messages", "check my email", "open my inbox", "play the voice message from ravi",
                "read this chat", "read my chat with ravi", "what emails did i get today");
    }

    @Test
    public void lockScreenReadingSettingAllowsChatContentOnly() {
        check(Verdict.SAFE, true,
                "read my messages", "read my last whatsapp message from ravi", "any messages from amma",
                "read this chat", "what did ravi say on whatsapp");
        check(Verdict.UNLOCK, true, "read that email", "read my latest email", "check my email", "send a message to ravi");
        check(Verdict.MESSAGE_COUNT, true, "any emails", "did i get any email from hdfc");
    }

    @Test
    public void sendingAndCallingNeedUnlock() {
        check(Verdict.UNLOCK, false,
                "send a message to ravi saying i'm late", "message amma i'll be late", "text priya", "whatsapp ravi",
                "reply to ravi", "tell the family group i'll be late", "tell ravi i'm coming", "email my boss",
                "write an email to hr", "send amma a good night voice message", "remind ravi in 3 days about the payment",
                "wish priya happy birthday", "share my location with amma", "forward this to ravi",
                "call ravi", "call amma", "video call priya", "dial 9876543210", "call him back", "ring appa",
                "text ravi to set an alarm");
    }

    @Test
    public void appsMoneyPrivateAndSettingsNeedUnlock() {
        check(Verdict.UNLOCK, false,
                "open whatsapp", "launch youtube", "take a selfie", "take a screenshot", "navigate to the airport",
                "book a cab to work", "play ilaiyaraaja songs", "play arr songs on spotify", "read the screen",
                "pay ravi 500", "send 200 rupees to amma", "what's my bank balance", "how much did i spend on food",
                "did i pay the eb bill", "split 2400 between ravi priya and me", "what are my subscriptions",
                "read my notes", "take a note buy milk", "what's on my shopping list", "open my diary", "what's my pan number",
                "when does my car insurance expire", "what's on my calendar today", "when is my next meeting",
                "what's ravi's number", "show me my photos", "what did i tell you about the keys", "where did i park",
                "turn on wifi", "turn off bluetooth", "turn on do not disturb", "enable airplane mode", "increase brightness",
                "delete my notes", "uninstall facebook", "turn off voice lock", "read messages on the lock screen");
    }

    @Test
    public void lockScreenHelpAndTurningReadingOffAreSafe() {
        check(Verdict.SAFE, false, "turn off reading messages on the lock screen", "what can you do on the lock screen");
    }

    @Test
    public void emptyAndNullAreSafe() {
        assertEquals(Verdict.SAFE, LockPolicy.classify(null, false));
        assertEquals(Verdict.SAFE, LockPolicy.classify("  ", false));
    }
}
