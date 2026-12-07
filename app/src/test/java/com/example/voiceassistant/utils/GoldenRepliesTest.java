package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.lockscreen.LockPolicy;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Batch 12, decision 22: golden spoken replies. The ~50 most common answers (time, date, alarms, timers, battery, greetings, the lock
 * screen, money and stock lines, confirmations, refusals) as the router fills them in, and exactly what the voice says after the one
 * post-processor. A wording change that alters any of them fails here, on purpose: update the golden only when the new words are wanted.
 * Default settings: no owner name, no tone, simple mode off; one case each for simple mode, the nickname and a safety reply.
 */
public class GoldenRepliesTest {

    private static final class G {
        final String in;
        final String out;
        final boolean tamil;

        G(String in, String out, boolean tamil) {
            this.in = in;
            this.out = out;
            this.tamil = tamil;
        }
    }

    private static final List<G> GOLDEN = new ArrayList<>();

    private static void same(String text) {
        GOLDEN.add(new G(text, text, false));
    }

    private static void sameTa(String text) {
        GOLDEN.add(new G(text, text, true));
    }

    private static void spoken(String in, String out) {
        GOLDEN.add(new G(in, out, false));
    }

    static {
        // time, date, battery, device
        same("It's 4:35 PM.");
        sameTa("இப்போது நேரம் 4:35 PM");
        same("Today is Tuesday, 17 November 2026.");
        same("Your battery is at 64 percent and charging.");
        same("Wi-Fi is on.");
        same("Torch on.");
        // alarms, timers, reminders
        same("Alarm set for 6:00 AM tomorrow.");
        same("Timer set for 10 minutes. I'll let the clock ring when it's done.");
        sameTa("10 நிமிடங்கள் டைமர் தொடங்கிவிட்டது.");
        spoken("Timer set for 1 minutes. I'll let the clock ring when it's done.", "Timer set for 1 minute. I'll let the clock ring when it's done.");
        same("Okay, I'll remind you to call Ravi at 5 PM today.");
        spoken("You have 1 reminders today: pay the EB bill.", "You have 1 reminder today: pay the EB bill.");
        same("Okay, I've asked the clock to turn off your 6:00 AM alarm. It's open so you can check.");
        // small talk
        same("You're welcome!");
        same("Anytime!");
        same("Glad to help.");
        sameTa("பரவாயில்லை!");
        same("Good morning! What can I do for you?");
        same("I haven't said anything yet. What can I do for you?");
        same("Let's leave that for now. Anything else I can do?");
        same("Sure, I'll speak in English from now on.");
        sameTa("சரி, இனி தமிழில் பேசுகிறேன்.");
        same("Okay, back to my normal speed.");
        // answers
        same("I'm offline right now, so I can't look that up. Calls, alarms, reminders and notes still work without internet.");
        same("I couldn't find a clear answer to that. Shall I search Google for it?");
        same("I don't have good steps for that. Shall I search Google?");
        same("Opening Google for that.");
        same("Sorry, I couldn't open that on this phone.");
        spoken("You are running Java version 27.0.1.0.3.", "You are running Java version 27 point 0 point 1 point 0 point 3.");
        same("It's 31 degrees and sunny in Chennai, with a light breeze.");
        same("100 US dollars is about 8,350 rupees.");
        // money and stocks (the honesty sentence stays word for word)
        spoken("Sir, this month you spent Rs. 12,450.", "This month you spent 12,450 rupees.");
        spoken("Your balance is ₹45,210.0, from the HDFC SMS at 9:10 AM.", "Your balance is ₹45,210, from the HDFC SMS at 9:10 AM.");
        same("TCS is at 3,450 rupees, up 1.2 percent today. Prices as of 11:42 am, from Yahoo Finance.");
        spoken("1 of its shares are up.", "1 of its shares is up.");
        spoken("Your portfolio is up 2.0 percent today.", "Your portfolio is up 2 percent today.");
        same("The price data is delayed right now, so I won't quote it. Please check your broker app.");
        // messages, calls, confirmations (quoted words stay exactly as dictated)
        same("Here's your message to Amma on WhatsApp: \"I paid Rs. 1500, sir\". Shall I send it?");
        same("Okay, I won't call.");
        same("Okay, I won't send it.");
        same("That question has timed out, so I didn't do it.");
        same("You have 3 new messages: 2 from Amma and 1 from Ravi.");
        spoken("You have 1 messages from Ravi.", "You have 1 message from Ravi.");
        same("Ravi called at 4:10 PM.");
        same("I kept that on the phone: I didn't send it anywhere or save it. Please don't say secret numbers like that aloud.");
        // the lock screen (from the table itself)
        same(LockPolicy.decide("what's my bank balance", false).unlockLine(false));
        same(LockPolicy.decide("send a message to ravi", false).unlockLine(false));
        same(LockPolicy.decide("read my messages", false).unlockLine(false));
        sameTa(LockPolicy.decide("call ravi", false).unlockLine(true));
        same("Unlocked, doing it now.");
        // easy mode and medicine
        same("This is a medicine strip. I cannot tell you when or how much to take. Please ask the pharmacist.");
        // nickname and sir
        spoken("Okay sir.", "Okay.");
        spoken("Sorry sir, I couldn't find Ravi in your contacts.", "Sorry, I couldn't find Ravi in your contacts.");
        spoken("சார், உங்கள் பேட்டரி 64 சதவீதம்.", "உங்கள் பேட்டரி 64 சதவீதம்.");
    }

    @Test
    public void theFiftyMostCommonAnswersAreSpokenExactlyAsPinned() {
        assertTrue("about fifty goldens", GOLDEN.size() >= 50);
        StringBuilder bad = new StringBuilder();
        for (G g : GOLDEN) {
            String got = ReplyPost.spoken(g.in, "", new ReplyPost.Nick(), false, false, g.tamil, null, null);
            if (!g.out.equals(got)) bad.append("\n  in:   ").append(g.in).append("\n  want: ").append(g.out).append("\n  got:  ").append(got);
        }
        assertEquals("golden spoken replies changed:" + bad, "", bad.toString());
    }

    @Test
    public void goldensAreIdempotent() {
        // "say that again" speaks the last (already processed) reply through the pipeline a second time: nothing may change.
        for (G g : GOLDEN) {
            assertEquals(g.out, ReplyPost.spoken(g.out, "", new ReplyPost.Nick(), false, false, g.tamil, null, null));
        }
    }

    @Test
    public void ownerNameOnceInThree() {
        ReplyPost.Nick nick = new ReplyPost.Nick();
        assertEquals("Done, Arun.", ReplyPost.spoken("Done, sir.", "Arun", nick, false, false, false, null, null));
        assertEquals("Done.", ReplyPost.spoken("Done, sir.", "Arun", nick, false, false, false, null, null));
    }

    @Test
    public void aSafetyReplyIsUntouched() {
        String sos = "I'm calling 112 now. Stay on the line.";
        assertEquals(sos, ReplyPost.spoken(sos, "", null, true, true, false, s -> s + " Cheers!", (s, ta) -> "cut"));
    }
}
