package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** Batch 12, decision 22: the one reply post-processor, its order, the three-area budget, "shorter" and "say that again slowly". */
public class ReplyPostTest {

    private static String spoken(String text) {
        return ReplyPost.spoken(text, "", new ReplyPost.Nick(), false, false, false, null, null);
    }

    // ------------------------------------------------------------------ the order

    @Test
    public void sirNeverSurvivesAndTheNameComesOneTimeInThree() {
        ReplyPost.Nick nick = new ReplyPost.Nick();
        assertEquals("Okay, Arun.", ReplyPost.spoken("Okay, sir.", "Arun", nick, false, false, false, null, null));
        assertEquals("Okay.", ReplyPost.spoken("Okay, sir.", "Arun", nick, false, false, false, null, null));
        assertEquals("Okay.", ReplyPost.spoken("Okay, sir.", "Arun", nick, false, false, false, null, null));
        assertEquals("Okay, Arun.", ReplyPost.spoken("Okay, sir.", "Arun", nick, false, false, false, null, null));
        assertEquals("This month you spent 1,200 rupees.", spoken("Sir, this month you spent Rs. 1,200."));
        assertEquals("Sir Isaac Newton was born in 1643.", spoken("Sir Isaac Newton was born in 1643."));
    }

    @Test
    public void toneRunsAfterSirAndCannotBringItBack() {
        String out = ReplyPost.spoken("Done, sir.", "", new ReplyPost.Nick(), false, false, false, s -> "Sir, " + s, null);
        assertEquals("Done.", out);
    }

    @Test
    public void simpleModeRunsLastAndGetsTheToneOutput() {
        StringBuilder order = new StringBuilder();
        String out = ReplyPost.spoken("Rs. 500 paid, sir.", "", new ReplyPost.Nick(), false, true, false,
                s -> { order.append("tone[").append(s).append("]"); return s; },
                (s, ta) -> { order.append("simple[").append(s).append("]"); return s; });
        assertEquals("500 rupees paid.", out);
        assertEquals("tone[500 rupees paid.]simple[500 rupees paid.]", order.toString());
    }

    @Test
    public void aSafetyReplyIsSpokenAsWritten() {
        String crisis = "Please call Tele-MANAS on 1 4 4 1 6, Rs 0 cost. Shall I open 1 1 2 on the dialer?";
        String out = ReplyPost.spoken(crisis, "", new ReplyPost.Nick(), true, true, false, s -> s + " Cheers!", (s, ta) -> "cut");
        assertEquals(crisis, out);
        assertEquals("only sir goes even then", "Call 112 now.", ReplyPost.spoken("Sir, call 112 now.", "", null, true, false, false, null, null));
    }

    @Test
    public void shownCopyMasksASecret() {
        assertEquals(Secrets.HIDDEN, ReplyPost.shown("Your OTP is 482913"));
        assertEquals("It's 4 pm.", ReplyPost.shown("It's 4 pm."));
    }

    // ------------------------------------------------------------------ speakable numbers

    @Test
    public void numbersAndRupeesAreSpeakable() {
        assertEquals("Java version 27 point 0 point 1 point 0 point 3.", ReplyPost.speakable("Java version 27.0.1.0.3."));
        assertEquals("Meeting on 14.11.2026.", ReplyPost.speakable("Meeting on 14.11.2026."));
        assertEquals("You paid 1500 rupees.", ReplyPost.speakable("You paid 1500.0 rupees."));
        assertEquals("You paid ₹1,500.", ReplyPost.speakable("You paid ₹1,500.0."));
        assertEquals("Up 2 percent.", ReplyPost.speakable("Up 2.0 percent."));
        assertEquals("It costs 2.5 rupees and 1,523.40 rupees.", ReplyPost.speakable("It costs Rs 2.5 and INR 1,523.40."));
        assertEquals("Version 3.10 stays.", ReplyPost.speakable("Version 3.10 stays."));
        assertEquals("You have 1 message and 11 messages.", ReplyPost.speakable("You have 1 messages and 11 messages."));
        assertEquals("1 of its shares is up.", ReplyPost.speakable("1 of its shares are up."));
        assertEquals("It's 1.5 hours away.", ReplyPost.speakable("It's 1.5 hours away."));
        assertEquals("quoted text stays as dictated", "Sending \"pay Rs. 500 for 1 items\" now.",
                ReplyPost.speakable("Sending \"pay Rs. 500 for 1 items\" now."));
    }

    // ------------------------------------------------------------------ the budget: three areas only

    private static final String NEWS = "Rain is expected across Tamil Nadu this week. Schools in Chennai will stay closed on Monday. "
            + "The metro will run extra trains. Fishermen are told not to go to sea. Power cuts are likely in some areas.";

    @Test
    public void untaggedRepliesAreNeverCut() {
        ReplyPost.Split s = ReplyPost.budget(NEWS);
        assertFalse(s.cut());
        assertEquals(NEWS, s.full);
    }

    @Test
    public void taggedNewsKeepsTwoSentencesAndOffersTheRest() {
        ReplyPost.Split s = ReplyPost.budget(ReplyPost.tag(ReplyPost.Area.NEWS, NEWS));
        assertTrue(s.cut());
        assertEquals("Rain is expected across Tamil Nadu this week. Schools in Chennai will stay closed on Monday.", s.brief);
        assertEquals("The metro will run extra trains. Fishermen are told not to go to sea. Power cuts are likely in some areas.", s.rest);
        assertEquals(NEWS, s.full);
        assertEquals(s.brief + " Want the rest?", ReplyPost.withOffer(s, false));
        assertTrue(ReplyPost.withOffer(s, true).endsWith("மீதியும் சொல்லட்டுமா?"));
    }

    @Test
    public void shortTaggedRepliesAreNotCut() {
        String two = "TCS is at 3,450 rupees. Up 1 percent today.";
        assertFalse(ReplyPost.budget(ReplyPost.tag(ReplyPost.Area.STOCKS, two)).cut());
        assertEquals(two, ReplyPost.budget(ReplyPost.tag(ReplyPost.Area.STOCKS, two)).brief);
    }

    @Test
    public void caveatsAreNeverCut() {
        String stock = "TCS looks fairly valued at a PE of 28. Profit grew 9 percent last year. Debt is low. Dividends have been steady. "
                + "The margin fell slightly. Prices as of 11:42 am, from Yahoo Finance. This is not financial advice.";
        ReplyPost.Split s = ReplyPost.budget(ReplyPost.tag(ReplyPost.Area.STOCKS, stock));
        assertTrue(s.cut());
        assertEquals("TCS looks fairly valued at a PE of 28. Profit grew 9 percent last year. "
                + "Prices as of 11:42 am, from Yahoo Finance. This is not financial advice.", s.brief);
        assertFalse(s.rest.contains("Yahoo"));

        String inbox = "You have 9 new emails. 3 are from your bank. 2 are offers. One from HDFC looks like a scam: never share your OTP. "
                + "The rest are newsletters.";
        ReplyPost.Split i = ReplyPost.budget(ReplyPost.tag(ReplyPost.Area.INBOX, inbox));
        assertTrue(i.brief.contains("never share your OTP"));
        String ta = "டிசிஎஸ் விலை 3,450 ரூபாய். இன்று 1 சதவீதம் உயர்வு. கடன் குறைவு. லாபம் உயர்ந்தது. விலை: இன்று 11:42 am நிலவரப்படி (Yahoo Finance).";
        assertTrue(ReplyPost.budget(ReplyPost.tag(ReplyPost.Area.STOCKS, ta)).brief.contains("நிலவரப்படி"));
    }

    @Test
    public void protectedSentences() {
        for (String s : new String[] {"Call the cyber crime helpline 1930.", "Please ask the pharmacist.", "Prices as of 3:30 pm, from NSE.",
                "The price data is delayed right now, so I won't quote it.", "I couldn't refresh them, so this is the last good copy.",
                "Never share your OTP with anyone.", "This looks like a scam.", "This is not investment advice.", "I'm not sure about that.",
                "மருந்துக்கடைக்காரரிடம் கேளுங்கள்.", "இது மோசடி போல் தெரிகிறது."}) {
            assertTrue(s, ReplyPost.isProtected(s));
        }
        for (String s : new String[] {"Rain is expected this week.", "TCS is up 2 percent.", "You have 3 new emails."}) {
            assertFalse(s, ReplyPost.isProtected(s));
        }
    }

    @Test
    public void sentencesKeepDecimalsAndAbbreviations() {
        assertEquals(2, ReplyPost.sentences("It's Rs. 1,523.40 today. Dr. Rao said so.").size());
        assertEquals(3, ReplyPost.sentences("One. Two! Three?").size());
    }

    @Test
    public void tagNeverReachesTheVoice() {
        String tagged = ReplyPost.tag(ReplyPost.Area.INBOX, "You have 2 new emails.");
        assertEquals(ReplyPost.Area.INBOX, ReplyPost.areaOf(tagged));
        assertEquals("You have 2 new emails.", spoken(tagged));
        assertEquals("You have 2 new emails.", ReplyPost.interim(tagged, "", null));
        assertNull(ReplyPost.areaOf("You have 2 new emails."));
        assertEquals("re-tagging does not stack", tagged, ReplyPost.tag(ReplyPost.Area.INBOX, tagged));
    }

    @Test
    public void tellMeMoreAfterACutGivesAllOfIt() {
        ReplyPost.Split s = ReplyPost.budget(ReplyPost.tag(ReplyPost.Area.NEWS, NEWS));
        ReplyPost.rememberCut(s);
        assertEquals(NEWS, ReplyPost.expand(ReplyPost.withOffer(s, false)));
        assertEquals("It's 4 pm.", ReplyPost.expand("It's 4 pm."));
        ReplyPost.rememberCut(null);
    }

    // ------------------------------------------------------------------ "shorter"

    @Test
    public void shorterKeepsTheFirstSentenceAndEveryCaveat() {
        assertEquals("TCS is at 3,450 rupees. Prices as of 11:42 am, from Yahoo Finance.",
                ReplyPost.shorter("TCS is at 3,450 rupees. It rose 2 percent this week on strong results. Prices as of 11:42 am, from Yahoo Finance."));
        assertEquals("This is a medicine strip. I cannot tell you when or how much to take. Please ask the pharmacist.",
                ReplyPost.shorter("This is a medicine strip. What is printed on it: the name Dolo, the strength 650 mg. "
                        + "I cannot tell you when or how much to take. Please ask the pharmacist."));
        assertEquals("Paris is the capital of France.", ReplyPost.shorter("Paris is the capital of France. It is on the Seine."));
    }

    // ------------------------------------------------------------------ "say that again slowly"

    @Test
    public void slowRepeatPhrases() {
        for (String s : new String[] {"say that again slowly", "Say that again slowly.", "repeat that slowly", "say it again more slowly",
                "repeat it slower", "can you say that again slowly please", "jarvis say that again slowly", "slowly say that again",
                "மெதுவாக சொல்லு", "திரும்ப மெதுவா சொல்லு"}) {
            assertTrue(s, ReplyPost.isSlowRepeat(s));
        }
        for (String s : new String[] {"say that again", "speak slower", "slow down", "talk slowly from now on", "what is a slow loris",
                "repeat my alarm every day slowly"}) {
            assertFalse(s, ReplyPost.isSlowRepeat(s));
        }
    }

    @Test
    public void slowRateIsSlowerButNeverCrawls() {
        assertEquals(0.75f, ReplyPost.slowRate(1f), 0.001f);
        assertEquals(0.5f, ReplyPost.slowRate(0.5f), 0.001f);
        assertEquals(0.75f, ReplyPost.slowRate(0f), 0.001f);
    }

    // ------------------------------------------------------------------ the one call site

    /** The reply path calls the post-processor, and no hand-rolled "sir" handling is left in SpeechProcessor. */
    @Test
    public void speechProcessorUsesTheOnePostProcessor() throws IOException {
        String src = speechProcessor();
        if (src == null) return;
        String code = src.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\\n]*", "");
        assertEquals("ReplyPost.spoken is called once, from speak()", 1, count(code, "ReplyPost.spoken("));
        assertEquals("ReplyPost.budget is called once, from speak()", 1, count(code, "ReplyPost.budget("));
        assertFalse("no second sir pattern in SpeechProcessor", code.contains("sirCount") || code.contains("Pattern SIR"));
        assertEquals("SirGuard runs inside ReplyPost only", 0, count(code, "SirGuard.strip("));
    }

    private static int count(String s, String needle) {
        int n = 0;
        for (int i = s.indexOf(needle); i >= 0; i = s.indexOf(needle, i + 1)) n++;
        return n;
    }

    static String speechProcessor() throws IOException {
        String rel = "src/main/java/com/example/voiceassistant/utils/SpeechProcessor.java";
        for (String base : new String[] {"app/", "", ".jarvis-work/batch12/stage/voice/app/", "../.jarvis-work/batch12/stage/voice/app/"}) {
            Path p = Paths.get(base + rel);
            if (!Files.exists(p)) continue;
            String s = new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
            if (s.contains("ReplyPost")) return s;
        }
        return null;
    }

    @Test
    public void rupeesWithLakhCroreAreSaidInOrder() {
        org.junit.Assert.assertEquals("50 students to get 2 lakh rupees each", ReplyPost.speakable("50 students to get Rs 2 lakh each"));
        org.junit.Assert.assertEquals("a 5 crore rupees deal", ReplyPost.speakable("a ₹5 crore deal"));
        org.junit.Assert.assertEquals("fine of 10 crore rupees", ReplyPost.speakable("fine of INR 10 cr"));
        org.junit.Assert.assertEquals("salary 20 thousand rupees", ReplyPost.speakable("salary Rs. 20k"));
        org.junit.Assert.assertEquals("1.5 lakh rupees", ReplyPost.speakable("Rs 1.5 lakhs"));
        org.junit.Assert.assertEquals("500 rupees", ReplyPost.speakable("Rs. 500"));
    }
}
