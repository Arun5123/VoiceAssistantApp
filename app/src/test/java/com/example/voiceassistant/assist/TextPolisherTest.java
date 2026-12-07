package com.example.voiceassistant.assist;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** The message polisher: dictated text in, a clean human message out, meaning never changed. */
public class TextPolisherTest {

    private static void fixes(String spoken, String expected) {
        assertEquals(spoken, expected, TextPolisher.correct(spoken));
    }

    /** Good text comes back exactly as it was. */
    private static void keeps(String good) {
        assertEquals(good, TextPolisher.correct(good));
    }

    @Test
    public void capitalsIAndFinalPunctuation() {
        fixes("i reached home", "I reached home.");
        fixes("i'll call you later", "I'll call you later.");
        fixes("this is urgent", "This is urgent.");
        fixes("see you on monday", "See you on Monday.");
        fixes("ok", "Okay.");
    }

    @Test
    public void questionsGetQuestionMarks() {
        fixes("are you coming", "Are you coming?");
        fixes("is it ok", "Is it okay?");
        fixes("what is the time", "What is the time?");
        fixes("how many people are coming", "How many people are coming?");
        fixes("what about tomorrow", "What about tomorrow?");
        fixes("hi ravi how are you", "Hi Ravi, how are you?");
        fixes("can u pls call me asap", "Can you please call me as soon as possible?");
    }

    @Test
    public void indianEnglishWordOrder() {
        fixes("what you are doing", "What are you doing?");
        fixes("where you are", "Where are you?");
        fixes("why he is not coming", "Why is he not coming?");
        fixes("what time you will come", "What time will you come?");
        fixes("how much it costs", "How much does it cost?");
    }

    @Test
    public void indianEnglishGrammar() {
        fixes("he don't know", "He doesn't know.");
        fixes("she don't like it", "She doesn't like it.");
        fixes("did you had lunch", "Did you have lunch?");
        fixes("whats the plan for today evening", "What's the plan for this evening?");
        fixes("please revert back", "Please get back to me.");
        fixes("i am going to office", "I am going to the office.");
        fixes("i am in office now", "I am in the office now.");
        fixes("i am having fever since 2 days", "I have a fever for 2 days.");
    }

    @Test
    public void questionsWithoutHelperVerb() {
        fixes("what you want", "What do you want?");
        fixes("what he wants", "What he wants.");
        fixes("what she want", "What does she want?");
        fixes("how you know", "How do you know?");
        fixes("what you think about this", "What do you think about this?");
        fixes("u there", "You there?");
        fixes("you free now", "You free now?");
        // Statements stay statements.
        keeps("What you want is fine.");
        keeps("How you do it, I don't mind.");
    }

    @Test
    public void continuousSinceAndPlaces() {
        fixes("i am waiting for you since 1 hour", "I have been waiting for you for 1 hour.");
        fixes("i am waiting since morning", "I have been waiting since morning.");
        fixes("we are going to temple today evening", "We are going to the temple this evening.");
        fixes("i reached railway station", "I reached the railway station.");
        keeps("You can't bank on him.");
        keeps("I have been to the bank.");
    }

    @Test
    public void dottedTimesAfterAt() {
        fixes("i'll be there at 7.30", "I'll be there at 7:30.");
        fixes("come by 10.15 please", "Come by 10:15, please.");
        fixes("the price went up by 2.50 rupees", "The price went up by 2.50 rupees.");
        fixes("it grew by 3.25%", "It grew by 3.25%.");
    }

    @Test
    public void naTagBecomesNatural() {
        fixes("he is coming na", "He is coming, right?");
        fixes("Ravi said he will call na", "Ravi said he will call, right?");
        fixes("send it tomorrow na", "Send it tomorrow.");
        fixes("i am coming tomorrow morning na", "I'll come tomorrow morning.");
        fixes("you will come na", "You will come, right?");
    }

    @Test
    public void fillersAndStuttersGo() {
        fixes("um i will uh call you at 5 pm", "I will call you at 5 PM.");
        fixes("i i i want to to go", "I want to go.");
        fixes("like, i don't know, like", "I don't know.");
        fixes("uh huh", "Uh huh.");
    }

    @Test
    public void spokenPunctuation() {
        fixes("where are you full stop call me when free", "Where are you? Call me when free.");
        fixes("reached home exclamation mark", "Reached home!");
        fixes("can you send me the the file comma i need it today evening question mark",
                "Can you send me the file, I need it this evening?");
    }

    @Test
    public void times() {
        fixes("meeting at 5.30 p.m. tomorrow", "Meeting at 5:30 PM tomorrow.");
        fixes("the meeting is at 10 am on monday", "The meeting is at 10 AM on Monday.");
    }

    @Test
    public void greetingsAndCourtesy() {
        fixes("hello amma i reached safely", "Hello Amma, I reached safely.");
        fixes("hi priya can you call me", "Hi Priya, can you call me?");
        fixes("hey bro what's up", "Hey bro, what's up?");
        fixes("hello there how are you", "Hello there, how are you?");
        fixes("hi kumar thanks for the help", "Hi Kumar, thanks for the help.");
        fixes("ok bye bye", "Okay, bye bye.");
        fixes("okay i will come", "Okay, I will come.");
        fixes("sorry i missed your call", "Sorry I missed your call.");
        fixes("i'll be late by 10 minutes sorry", "I'll be late by 10 minutes, sorry.");
        fixes("please send me the file", "Please send me the file.");
        fixes("kindly send the documents", "Kindly send the documents.");
    }

    @Test
    public void goodTextIsLeftAlone() {
        keeps("Hi Ravi, how are you?");
        keeps("I'll be there by 6 PM.");
        keeps("Thanks for the update. See you soon!");
        keeps("Please call me when you are free.");
        keeps("I like you.");
        keeps("I am a doctor.");
        keeps("I have to go to the bank tomorrow morning.");
        keeps("His phone is switched off.");
        keeps("Thank you so much!");
        keeps("No problem.");
    }

    @Test
    public void numbersLinksAndEmailsAreNeverTouched() {
        fixes("call me at 9876543210", "Call me at 9876543210.");
        fixes("check https://example.com/a?b=c", "Check https://example.com/a?b=c.");
        fixes("my email is ravi.k@gmail.com", "My email is ravi.k@gmail.com.");
        fixes("i will pay 500 rupees", "I will pay 500 rupees.");
    }

    @Test
    public void contactNameGetsItsCapital() {
        assertEquals("Tell Ravi I will be late.", TextPolisher.correct("tell ravi i will be late", "Ravi Kumar"));
        // An everyday word in a name is not capitalised.
        assertEquals("I will come.", TextPolisher.correct("i will come", "Will Smith"));
    }

    @Test
    public void emptyAndTamil() {
        assertEquals("", TextPolisher.correct(null));
        assertEquals("", TextPolisher.correct("   "));
        assertEquals("நான் நாளை வருவேன்.", TextPolisher.correct("நான் நாளை வருவேன்"));
    }

    @Test
    public void tidyKeepsTheWords() {
        assertEquals("I will reached home by 7 today evening.", TextPolisher.tidy("i will reached home by 7 today evening"));
        assertEquals("What you are doing?", TextPolisher.tidy("what you are doing"));
    }

    @Test
    public void casualUsesContractions() {
        assertEquals("I'm coming home. I'll call you.", TextPolisher.casual("I am coming home. I will call you."));
        assertEquals("Yes, I am.", TextPolisher.casual("Yes, I am."));
    }
}
