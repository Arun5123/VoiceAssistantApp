package com.example.voiceassistant.assist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Suggested replies to realistic WhatsApp messages, the AI output cleaner and the Tamil rules. */
public class ReplyWriterTest {

    private static List<String> w(String message, String sender) {
        List<String> r = ReplyWriter.write(message, sender, new ArrayList<>());
        checkShape(message, r);
        return r;
    }

    /** Every reply set: 2-3 different, tidy, full sentences. */
    private static void checkShape(String message, List<String> replies) {
        assertTrue(message + " -> " + replies, replies.size() >= 2 && replies.size() <= 3);
        List<String> keys = new ArrayList<>();
        for (String r : replies) {
            String ctx = message + " -> " + r;
            int words = r.trim().split("\\s+").length;
            assertTrue(ctx, words >= 3 && words <= 25);
            assertTrue(ctx, r.matches(".*[.!?]$"));
            assertTrue(ctx, Character.isUpperCase(r.charAt(0)));
            assertFalse(ctx, r.matches(".*([.!?,])\\1.*") || r.contains(" ,") || r.contains("  ") || r.contains(",."));
            assertFalse(ctx, r.matches("(?i).*\\b(i are|i is|you am|i did \\w+ed|i has|your's)\\b.*"));
            assertFalse(ctx, r.contains("sir"));
            String key = r.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
            assertFalse(ctx, keys.contains(key));
            keys.add(key);
        }
    }

    private static boolean any(List<String> replies, String regex) {
        for (String r : replies) if (r.matches("(?is).*(" + regex + ").*")) return true;
        return false;
    }

    private static String all(List<String> replies) {
        return String.join(" | ", replies);
    }

    // ------------------------------------------------------------------ questions

    @Test public void areYouComingAcceptsDeclinesAndHedges() {
        List<String> r = w("Are you coming tonight?", "Ravi Kumar");
        assertTrue(all(r), r.get(0).startsWith("Yes, Ravi") && r.get(0).contains("coming tonight"));
        assertTrue(all(r), any(r, "can't make it tonight"));
        assertTrue(all(r), any(r, "not sure"));
    }

    @Test public void areYouFreeAsksForThePlan() {
        List<String> r = w("are u free this weekend?", "Priya");
        assertTrue(all(r), r.get(0).contains("I'm free"));
        assertTrue(all(r), any(r, "\\?"));
    }

    @Test public void areYouThereMeansAvailable() {
        List<String> r = w("Are you there?", "Ravi");
        assertTrue(all(r), r.get(0).contains("I'm here"));
        assertFalse(all(r), any(r, "be there"));
    }

    @Test public void areYouOkay() {
        List<String> r = w("Are you okay?", "Divya");
        assertTrue(all(r), r.get(0).contains("I'm fine"));
    }

    @Test public void canYouPickMeUpEchoesWithPronounSwap() {
        List<String> r = w("Can you pick me up from the station?", "Priya");
        assertEquals("Sure, Priya, I'll pick you up from the station.", r.get(0));
        assertTrue(all(r), any(r, "what time"));
    }

    @Test public void canYouWithATimeDoesNotAskTheTimeOrSayRightNow() {
        List<String> r = w("Can you pick me up at 6?", "Priya");
        assertFalse(all(r), any(r, "what time|at 6 right now"));
    }

    @Test public void canYouDoMeAFavour() {
        List<String> r = w("Can you do me a favour?", "Ravi");
        assertTrue(all(r), r.get(0).contains("tell me what you need"));
        assertFalse(all(r), any(r, "do you a favour"));
    }

    @Test public void didYouUsesThePastTense() {
        assertEquals("Yes, Priya, I saw your message.", w("Did you see my message?", "Priya").get(0));
        assertEquals("Yes, Amma, I took my medicine.", w("Did you take your medicine?", "Amma").get(0));
        List<String> bill = w("Did you pay the electricity bill?", "Amma");
        assertEquals("Yes, Amma, I paid the electricity bill.", bill.get(0));
        assertTrue(all(bill), any(bill, "I'll pay it soon"));
        assertTrue(w("Did you call him?", "Amma").get(1).contains("I'll call him"));
    }

    @Test public void didYouReach() {
        List<String> r = w("Did you reach?", "Amma");
        assertEquals("Yes, Amma, I reached safely.", r.get(0));
        assertTrue(all(r), any(r, "on the way"));
    }

    @Test public void haveYouUsesTheRightBaseForms() {
        List<String> r = w("Have you completed the form?", "Ravi");
        assertEquals("Yes, Ravi, I've completed the form.", r.get(0));
        assertTrue(all(r), any(r, "I'll complete it"));
        assertTrue(all(w("Have you submitted the assignment?", "Ravi")), any(w("Have you submitted the assignment?", "Ravi"), "I'll submit it"));
        List<String> eaten = w("Have you eaten?", "Amma");
        assertEquals("Yes, Amma, I've eaten.", eaten.get(0));
        assertTrue(all(eaten), any(eaten, "I'll eat soon"));
    }

    @Test public void haveYouSeenOffersToCheck() {
        List<String> r = w("Have you seen my email?", "Client");
        assertTrue(all(r), r.get(0).startsWith("Yes, I've seen your email"));
        assertTrue(all(r), any(r, "check it"));
    }

    @Test public void willYouComeToMyWeddingIsWarmNotBlunt() {
        List<String> r = w("Will you come to my wedding?", "Ravi");
        assertEquals("Yes, Ravi, I'll come to your wedding.", r.get(0));
        assertFalse(all(r), any(r, "probably not"));
    }

    @Test public void whatTimeIsThePartyIsAQuestionNotAnInvitation() {
        List<String> r = w("What time is the party?", "Ravi");
        assertFalse(all(r), any(r, "count me in"));
        assertTrue(all(r), any(r, "time"));
    }

    @Test public void whenShallWeMeet() {
        List<String> r = w("When shall we meet?", "Ravi");
        assertTrue(all(r), any(r, "works for you"));
    }

    @Test public void doYouKnowWhere() {
        assertTrue(any(w("Do you know where my keys are?", "Wife"), "not sure|no idea"));
    }

    @Test public void whereAreYouAndEta() {
        assertTrue(w("Where are you da", "Karthik").get(0).contains("on my way"));
        assertTrue(any(w("When will you reach?", "Divya"), "on my way"));
        assertTrue(any(w("Mom is asking when you will come home", "Akka"), "on my way"));
    }

    // ------------------------------------------------------------------ requests

    @Test public void sendRequestsEchoWhatToSend() {
        List<String> r = w("Can you send me the report by EOD?", "Suresh (Office)");
        assertEquals("Sure, Suresh, I'll send the report by EOD.", r.get(0));
        assertTrue(w("Send me the photos from the trip", "Ravi").get(0).contains("send the photos from the trip"));
        assertTrue(w("Can you send me your address?", "Ravi").get(0).contains("send my address"));
    }

    @Test public void callMe() {
        List<String> r = w("Call me when you're free", "Anitha");
        assertTrue(r.get(0), r.get(0).contains("I'll call you"));
        assertTrue(any(w("Please call me back, urgent", "Dr. Rao"), "Dr. Rao"));
    }

    @Test public void moneyNeverPromisesAnAmount() {
        List<String> r = w("Pay me back the 500 I lent you bro", "Vijay");
        assertFalse(all(r), any(r, "\\d|rupees|rs"));
        assertTrue(all(r), any(r, "sort it out|take care of it"));
    }

    @Test public void imperativeRequestBeatsOnTheWay() {
        List<String> r = w("Bring milk on the way home", "Wife");
        assertEquals("Sure, I'll bring milk on the way home.", r.get(0));
        assertFalse(all(r), any(r, "drive safe"));
    }

    // ------------------------------------------------------------------ feelings and occasions

    @Test public void condolences() {
        List<String> r = w("My grandfather passed away this morning", "Ravi");
        assertTrue(r.get(0), r.get(0).contains("sorry about your grandfather"));
        assertFalse(all(r), any(r, "congrat|great|!"));
        assertTrue(any(w("RIP uncle, funeral is at 4", "Cousin Group: Meena"), "sorry"));
    }

    @Test public void sickRelative() {
        List<String> r = w("My mom is not well, admitted in hospital", "Ravi");
        assertTrue(r.get(0), r.get(0).contains("your mom gets well soon"));
        assertTrue(all(r), any(r, "How are they doing"));
    }

    @Test public void goodNewsAndCongratulations() {
        assertTrue(w("I got the job!!", "Sanjay").get(0).startsWith("Congratulations, Sanjay"));
        assertTrue(w("I passed my exam!", "Ravi").get(0).startsWith("Congratulations"));
        List<String> thanks = w("Congrats on the new job!", "Arjun");
        assertTrue(thanks.get(0).startsWith("Thank you"));
        assertTrue(any(w("All the best for your interview tomorrow", "Ravi"), "do my best"));
    }

    @Test public void birthdayAndFestivalWishes() {
        assertTrue(w("Happy birthday!! Have a great year", "Meena").get(0).startsWith("Thank you so much, Meena"));
        List<String> d = w("Happy Diwali to you and family", "Ravi");
        assertTrue(all(d), any(d, "happy Diwali too"));
    }

    @Test public void thanksAndApologies() {
        assertTrue(w("Thank you so much for the help yesterday", "Ravi").get(0).startsWith("You're welcome"));
        assertTrue(w("Sorry I missed your call", "Ravi").get(0).startsWith("No worries"));
    }

    @Test public void greetings() {
        assertTrue(w("Good morning", "Family: Ravi").get(0).startsWith("Good morning, Ravi"));
        assertTrue(w("gn", "Priya").get(0).startsWith("Good night"));
        assertTrue(w("Hi", "Ravi").get(0).startsWith("Hi, Ravi"));
        assertTrue(any(w("How are you?", "Ravi"), "doing well"));
        assertTrue(any(w("wyd", "Ravi"), "Nothing much"));
    }

    // ------------------------------------------------------------------ updates and plans

    @Test public void reachedHome() {
        assertEquals("Great, glad you reached safely, Amma!", w("Reached home", "Amma").get(0));
    }

    @Test public void runningLateAndOnTheWay() {
        assertTrue(w("Running late, stuck in traffic", "Ravi").get(0).contains("take your time"));
        assertTrue(any(w("On my way, 10 mins", "Ravi"), "drive safe|see you soon"));
    }

    @Test public void invitationAcceptsDeclinesAndAsksWhatIsMissing() {
        List<String> r = w("Let's have dinner tomorrow at 8", "Priya");
        assertTrue(r.get(0).contains("Count me in"));
        assertTrue(all(r), any(r, "can't make it tomorrow"));
        assertTrue(all(r), any(r, "Where are we meeting"));
        assertTrue(any(w("Shall we go for a movie?", "Ravi"), "What time"));
    }

    @Test public void workUpdatesArePolite() {
        List<String> r = w("The meeting is moved to 3pm", "Manager");
        assertTrue(r.get(0), r.get(0).startsWith("Noted"));
        assertFalse(all(r), any(r, "Manager|!"));
        List<String> inv = w("I have sent the invoice, please check", "Accounts Team");
        assertTrue(all(inv), inv.get(0).startsWith("Thank you"));
    }

    @Test public void plainOkayAcknowledges() {
        assertTrue(any(w("ok", "Ravi"), "Got it"));
    }

    @Test public void smartReplyIdeasAreWrittenOut() {
        List<String> r = ReplyWriter.write("The plumber is coming at 5", "Ravi", Arrays.asList("Okay", "Sounds good"));
        checkShape("plumber", r);
        assertEquals("Okay, sounds good. Thanks for letting me know!", ReplyWriter.expand("ok", ""));
        assertEquals("Yes, Ravi, definitely.", ReplyWriter.expand("Yes", ", Ravi"));
    }

    // ------------------------------------------------------------------ helpers

    @Test public void firstNames() {
        assertEquals("Ravi", ReplyWriter.firstName("Family: Ravi Kumar"));
        assertEquals("Mr. Sharma", ReplyWriter.firstName("Mr. Sharma"));
        assertEquals("", ReplyWriter.firstName("+91 98765 43210"));
        assertEquals("", ReplyWriter.firstName("Wife"));
        assertEquals("", ReplyWriter.firstName("Accounts Team"));
        assertEquals("Suresh", ReplyWriter.firstName("Suresh (Office)"));
    }

    @Test public void baseForms() {
        assertEquals("complete", ReplyWriter.baseForm("completed"));
        assertEquals("submit", ReplyWriter.baseForm("submitted"));
        assertEquals("finish", ReplyWriter.baseForm("finished"));
        assertEquals("send", ReplyWriter.baseForm("sent"));
        assertEquals("reply", ReplyWriter.baseForm("replied"));
        assertEquals("call", ReplyWriter.baseForm("called"));
        assertEquals("agree", ReplyWriter.baseForm("agreed"));
        assertEquals("book", ReplyWriter.baseForm("booked"));
    }

    @Test public void pronounSwap() {
        assertEquals("send you my photos", ReplyWriter.swap("send me your photos"));
        assertEquals("tell you what you should do", ReplyWriter.swap("tell me what I should do"));
    }

    @Test public void tidyFixesPunctuation() {
        assertEquals("Okay, see you!", ReplyWriter.tidy("okay ,see you!!"));
        assertEquals("I'll check.", ReplyWriter.tidy("i'll check.."));
    }

    // ------------------------------------------------------------------ AI output cleaner

    @Test public void cleanAiStripsLabelsQuotesEmojisAndMarkdown() {
        List<String> r = ReplyWriter.cleanAi("1. \"Yes Ravi, I'll be there tonight! 😀\"\n2) **What time does it start?**\n- Sorry, can't make it tonight, have fun!",
                "Are you coming tonight?", "Ravi");
        assertEquals(Arrays.asList("Yes Ravi, I'll be there tonight!", "What time does it start?", "Sorry, can't make it tonight, have fun!"), r);
    }

    @Test public void cleanAiDropsInventedFacts() {
        List<String> r = ReplyWriter.cleanAi("Sure, I'll be there at 7 pm.\nI'll send you 500 rupees tomorrow.\nSure, I'll be there soon!",
                "Are you coming?", "Ravi");
        assertEquals(Arrays.asList("Sure, I'll be there soon!"), r);
        assertEquals(1, ReplyWriter.cleanAi("See you at 7!\nSee you at 8 then.", "Dinner at 7?", "Ravi").size());
    }

    @Test public void cleanAiDropsChatterEchoesRepeatsAndBadLengths() {
        String raw = "As an AI language model, I can't reply.\nHere are three replies:\nAre you coming tonight?\nOk\n"
                + "Sounds good, see you then.\nsounds good, see you then!\nMessage from Ravi: hi\n"
                + "Yes yes yes yes yes yes yes yes yes yes yes yes yes yes yes yes yes yes yes yes yes yes yes yes yes yes yes yes yes yes yes";
        List<String> r = ReplyWriter.cleanAi(raw, "Are you coming tonight?", "Ravi");
        assertEquals(Arrays.asList("Sounds good, see you then."), r);
        assertTrue(ReplyWriter.cleanAi(null, "hi", "Ravi").isEmpty());
        assertTrue(ReplyWriter.cleanAi("Yes Priya, I'll be there!", "Are you coming?", "Ravi").isEmpty());
        assertEquals(3, ReplyWriter.cleanAi("One two three.\nFour five six.\nSeven eight nine.\nTen eleven twelve.", "hello", "Ravi").size());
    }

    @Test public void topUpMergesWithoutRepeats() {
        assertEquals(Arrays.asList("A b c.", "D e f.", "G h i."),
                ReplyWriter.topUp(Arrays.asList("A b c.", "D e f."), Arrays.asList("a b c", "G h i.", "J k l.")));
    }

    // ------------------------------------------------------------------ Tamil

    @Test public void tamilMessagesGetTamilReplies() {
        assertTrue(ReplyWriter.repliesInTamil("எங்கே இருக்கிறாய்?", false));
        assertFalse(ReplyWriter.repliesInTamil("Where are you?", true));
        assertTrue(ReplyWriter.repliesInTamil("👍", true));
        String[][] cases = {{"எங்கே இருக்கிறாய்?", "வந்துகொண்டிருக்கிறேன்"}, {"ரொம்ப நன்றி", "பரவாயில்லை"},
                {"நாளைக்கு வர முடியுமா?", "வருகிறேன்"}, {"வீட்டுக்கு வந்துட்டேன்", "பத்திரமாக"}, {"சாப்பிட்டியா?", "சாப்பிட்டேன்"},
                {"பிறந்தநாள் வாழ்த்துக்கள்!", "நன்றி"}, {"என் தாத்தா இறந்துவிட்டார்", "இரங்கல்"}, {"காய்ச்சல் அதிகமா இருக்கு", "ஓய்வெடுங்கள்"},
                {"கால் பண்ணு", "அழைக்கிறேன்"}, {"காலை வணக்கம்", "காலை வணக்கம்"}, {"எப்படி இருக்கீங்க?", "நன்றாக இருக்கிறேன்"}};
        for (String[] c : cases) {
            List<String> r = ReplySuggester.tamil(c[0]);
            assertTrue(c[0] + " -> " + r, r.size() >= 2 && r.size() <= 3 && r.get(0).contains(c[1]));
            for (String s : r) {
                assertTrue(s, s.matches("[\\u0B80-\\u0BFF ,.!?]+"));
                assertTrue(s, s.matches(".*[.!?]$"));
            }
        }
    }

    // ------------------------------------------------------------------ review fixes

    @Test public void borrowRequestsNeverPromiseMoney() {
        String[] asks = {"Can you lend me 5000 rupees till next week?", "Bro can I borrow some money?", "Can you give me 500 for petrol?",
                "Need 2000 urgently, can you gpay me 2000?", "Send me ₹300 da"};
        for (String a : asks) {
            List<String> r = w(a, "Karthik");
            assertFalse(a + " -> " + all(r), any(r, "\\d|rupees|₹|I'll (give|send|transfer|lend|pay)|sorry for the delay|sort it out"));
            assertTrue(a + " -> " + all(r), any(r, "check and get back|can't manage"));
        }
    }

    @Test public void noReplyEverCommitsToAnAmount() {
        String[] msgs = {"Pay 500 to the milkman", "Can you transfer 1000 to my account?", "Please send 2000 rupees to Amma",
                "Will you pay 300 for the tickets?", "Did you send the 5000?"};
        for (String m : msgs) {
            List<String> r = w(m, "Ravi");
            assertFalse(m + " -> " + all(r), any(r, "\\bI(?:'ll| will| am|'m)\\b.*\\b(give|pay|send|transfer|lend)\\b.*\\d"));
        }
    }

    @Test public void didYouSendTheMoneyAnswersWithoutInventingAnything() {
        List<String> r = w("Did you send the money?", "Amma");
        assertTrue(all(r), any(r, "Not yet"));
        assertFalse(all(r), any(r, "sorry for the delay|send me the details"));
    }

    @Test public void promotionsAndOtpsGetNeutralRepliesWithoutNames() {
        for (String[] m : new String[][]{{"Your OTP is 482913. Do not share it with anyone.", "VM-HDFCBK"},
                {"Get 50% off on all items today only! Shop now", "Myntra"}, {"Mega sale is live, use code SAVE20", "Ajio"}}) {
            List<String> r = w(m[0], m[1]);
            assertFalse(all(r), any(r, "Myntra|Ajio|HDFC|I'll get|\\d"));
            assertTrue(all(r), any(r, "not interested|thanks"));
        }
        assertEquals("", ReplyWriter.firstName("VM-HDFCBK"));
    }

    @Test public void roleNamesAreNotUsedAsNames() {
        for (String s : new String[]{"Landlord Mani", "Courier", "Driver Raju", "School"}) assertEquals(s, "", ReplyWriter.firstName(s));
        assertFalse(any(w("What's your address?", "Courier"), "Courier"));
    }

    @Test public void lovingAndFeelingQuestionsAreNeverBlunt() {
        List<String> love = w("Do you love me?", "Wife");
        assertTrue(all(love), love.get(0).startsWith("Of course I love you"));
        assertFalse(all(love), any(love, "not really|^No"));
        List<String> angry = w("Are you angry with me?", "Priya");
        assertTrue(all(angry), angry.get(0).startsWith("No, Priya, not at all"));
        assertFalse(all(angry), any(angry, "I'm angry with you"));
        List<String> miss = w("Do you miss me?", "Priya");
        assertTrue(all(miss), any(miss, "miss you"));
    }

    @Test public void didYouLikeTheGiftIsWarm() {
        List<String> r = w("Did you like the gift?", "Priya");
        assertTrue(all(r), r.get(0).contains("loved it"));
        assertFalse(all(r), any(r, "I'll like|not yet"));
        assertTrue(any(w("Did you watch the match yesterday?", "Ravi"), "missed it"));
    }

    @Test public void openQuestionsGetRealAnswers() {
        assertTrue(any(w("How was the movie?", "Ravi"), "It was"));
        assertTrue(any(w("What are you having for dinner?", "Wife"), "decided|simple"));
        assertTrue(any(w("Which one should I buy, red or blue?", "Priya"), "one you like|decide"));
        assertTrue(any(w("Who is coming tomorrow?", "Ravi"), "not sure|find out"));
        assertTrue(any(w("Is your mom feeling better?", "Ravi"), "better"));
        assertTrue(any(w("Why didn't you reply?", "Ravi"), "Sorry|explain"));
        assertTrue(w("What's your address?", "Ravi").get(0).contains("send you my address"));
        for (String q : new String[]{"How was the movie?", "Who is coming tomorrow?", "Which one should I buy?", "Why didn't you reply?"}) {
            assertFalse(q, any(w(q, "Ravi"), "Good question"));
        }
    }

    @Test public void canICallYouAnswersThePermission() {
        List<String> r = w("Can I call you?", "Ravi");
        assertTrue(all(r), r.get(0).startsWith("Sure, Ravi, call me"));
        assertTrue(any(w("Can I come over tonight?", "Ravi"), "go ahead"));
    }

    @Test public void missedCallComplaintApologises() {
        List<String> r = w("Why didn't you pick up my call?", "Ravi");
        assertTrue(all(r), r.get(0).startsWith("Sorry, Ravi"));
    }

    @Test public void remindersWaitingAndPromisedCalls() {
        assertTrue(any(w("Don't forget to pay the electricity bill", "Wife"), "won't forget"));
        assertTrue(any(w("I'm waiting outside", "Ravi"), "be right there"));
        assertTrue(any(w("I will call you later", "Ravi"), "talk to you then"));
        assertTrue(any(w("hahaha", "Ravi"), "Haha"));
        assertTrue(any(w("Hmm", "Ravi"), "on your mind"));
    }

    @Test public void daysAreCapitalised() {
        List<String> r = w("Can you come to my birthday party on saturday?", "Anu");
        assertTrue(all(r), any(r, "on Saturday"));
        assertFalse(all(r), all(r).contains("saturday"));
    }

    @Test public void cleanAiKeepsIAmAndTimesTheMessageHas() {
        List<String> r = ReplyWriter.cleanAi("1. Yes, I am coming, see you then.\n2. Sorry, I am busy today.\n3. See you at 5 then?", "Meet at 5pm?", "Ravi");
        assertEquals(Arrays.asList("Yes, I am coming, see you then.", "See you at 5 then?"), r);
    }

    @Test public void cleanAiDropsCopiedExampleLines() {
        List<String> r = ReplyWriter.cleanAi("Sorry, I can't make it tonight. Have fun!\nSounds fun! What time does it start?\nSure, I'd love to come!",
                "Party tonight at my place?", "Ravi");
        assertEquals(Arrays.asList("Sure, I'd love to come!"), r);
    }

    @Test public void oddInputsNeverCrash() {
        assertTrue(ReplyWriter.write(null, null, null).size() >= 2);
        assertTrue(ReplyWriter.write("", "", new ArrayList<>()).size() >= 2);
        assertTrue(ReplyWriter.write("???", "+91 98765 43210", new ArrayList<>()).size() >= 2);
        assertTrue(ReplyWriter.write("Are you", "Ravi", new ArrayList<>()).size() >= 2);
        assertTrue(ReplySuggester.tamil(null).size() >= 2);
    }

    @Test public void tamilBorrowRequestsNeverPromiseMoney() {
        List<String> r = ReplySuggester.tamil("ஒரு 2000 ரூபாய் கடன் தர முடியுமா?");
        assertTrue(all(r), r.get(0).contains("சொல்கிறேன்"));
        assertFalse(all(r), any(r, "சரிசெய்கிறேன்|தாமதத்திற்கு"));
        for (String s : r) assertTrue(s, s.matches("[\\u0B80-\\u0BFF ,.!?]+"));
        assertTrue(any(ReplySuggester.tamil("பணம் அனுப்பிட்டியா?"), "சரிசெய்கிறேன்|மன்னிக்கவும்"));
    }

    // ------------------------------------------------------------------ second review

    @Test public void ordinaryWordsDoNotTriggerGriefIllnessOrGreetings() {
        String[][] msgs = {{"ill be there in 5 mins", "Ravi"}, {"My passport expired, need to renew it", "Ravi"},
                {"No more tickets left for the show", "Ravi"}, {"I lost my phone yesterday", "Ravi"},
                {"I'll reach by morning", "Ravi"}, {"See you at night then", "Priya"}, {"Meeting at night is fine", "Priya"}};
        for (String[] m : msgs) {
            List<String> r = w(m[0], m[1]);
            assertFalse(m[0] + " -> " + all(r), any(r, "sorry for your loss|thoughts are with|get well|feel better|Good morning|Good night|Sweet dreams"));
        }
        assertTrue(any(w("I am ill since yesterday", "Ravi"), "feel better|rest"));
        assertTrue(any(w("Her father expired last night", "Ravi"), "sorry"));
        assertTrue(any(w("Morning! Slept well?", "Amma"), "Good morning|Morning|slept"));
    }

    @Test public void pastPartiesAreNotInvitations() {
        List<String> r = w("The party was awesome yesterday", "Ravi");
        assertFalse(all(r), any(r, "Count me in|can't make it"));
    }

    @Test public void canIComeOverAsksPermission() {
        List<String> r = w("Can I come over tonight?", "Ravi");
        assertTrue(all(r), r.get(0).contains("go ahead"));
        assertFalse(all(r), any(r, "Count me in"));
    }

    @Test public void cleanAiNeverAgreesToLendOrPay() {
        String raw = "Sure, I'll lend you some money.\nI'll send you the cash tonight.\nLet me check and get back to you.\nSorry, things are tight this month for me.";
        List<String> r = ReplyWriter.cleanAi(raw, "Bro can you lend me some money?", "Karthik");
        assertEquals(Arrays.asList("Let me check and get back to you.", "Sorry, things are tight this month for me."), r);
        assertTrue(ReplyWriter.cleanAi("I'll transfer the money now.", "Did you send the money?", "Amma").isEmpty());
        assertEquals(1, ReplyWriter.cleanAi("Sure, I'll be there soon!", "Are you coming?", "Ravi").size());
    }

    @Test public void tamilBuyRequestIsNotAnInvitation() {
        List<String> r = ReplySuggester.tamil("வரும்போது பால் வாங்கிட்டு வா");
        assertTrue(all(r), r.get(0).contains("வாங்கி"));
        assertFalse(all(r), any(r, "கண்டிப்பாக வருகிறேன்"));
        assertTrue(any(ReplySuggester.tamil("நாளைக்கு வீட்டுக்கு வாங்க"), "வருகிறேன்"));
        for (String s2 : r) assertTrue(s2, s2.matches("[\\u0B80-\\u0BFF ,.!?]+"));
    }
}
