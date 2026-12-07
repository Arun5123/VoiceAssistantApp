package com.example.voiceassistant.assist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;

import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.ConfigManager;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/** Whole conversations, turn by turn, as the user would have them. Nothing is sent or saved. */
@RunWith(RobolectricTestRunner.class)
public class ConversationFlowTest {
    private Application app;
    private FakeConversation c;

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        c = new FakeConversation(app);
        ConfigManager.setOwnerName(app, "Priya");
    }

    @Test
    public void identityIsAlwaysCreatedByArun() {
        assertTrue(SmallTalk.handle(c, "who are you", cmd -> {}));
        assertTrue(c.last(), c.last().contains("created by Arun"));
        assertTrue(c.last(), c.last().contains("How can I help you, Priya?"));
        assertTrue(SmallTalk.handle(c, "who am i", cmd -> {}));
        assertTrue(c.last(), c.last().startsWith("You're Priya!"));
    }

    @Test
    public void howAreYouAnswersTheMood() {
        StringBuilder ran = new StringBuilder();
        assertTrue(SmallTalk.handle(c, "how are you", ran::append));
        assertTrue(c.last(), c.last().endsWith("How about you, Priya?"));
        assertTrue(c.user("i am not feeling well"));
        assertTrue(c.last(), c.last().contains("Shall I set a reminder to take your medicine?"));
        assertTrue(c.user("yes"));
        assertEquals("remind me to take my medicine", ran.toString());
    }

    @Test
    public void jokeIsAskedGuessedAndExplained() {
        JokeFlow.start(c);
        assertTrue(c.last(), c.last().endsWith("Can you guess?"));
        assertTrue(c.user("no idea"));
        assertTrue(c.last(), c.last().startsWith("Here's the answer: ") && c.last().endsWith("Did you get it?"));
        assertTrue(c.user("no"));
        assertTrue(c.last(), c.last().startsWith("Here's the joke: ") && c.last().endsWith("Want another one?"));
        assertTrue(c.user("no"));
        assertFalse(c.waiting());
    }

    @Test
    public void messageIsCorrectedRephrasedAndCancelled() {
        MessageFlow.start(c, new Contact("1", "Ravi", "9876543210"), null, MessagingApps.App.SMS);
        assertEquals("What's the message for Ravi?", c.last());
        assertTrue(c.user("i will reached home by 7 today evening"));
        assertEquals("Should I send it in English or Tamil?", c.last());
        assertTrue(c.user("english"));
        assertTrue(c.last(), c.last().contains("I've tidied up the wording") && c.last().contains("I will reach home by 7 this evening."));
        assertTrue(c.user("make it polite"));
        assertTrue(c.last(), c.last().contains("Just to let you know, I will reach home by 7 this evening."));
        assertTrue(c.user("undo"));
        assertTrue(c.last(), c.last().contains("Okay, in your own words: \"I will reached home by 7 today evening.\""));
        assertTrue(c.user("add see you soon"));
        assertTrue(c.last(), c.last().contains("See you soon."));
        // A change, not a cancel, even though it starts with "no".
        assertTrue(c.user("no, make it casual"));
        assertTrue(c.last(), c.last().contains("Shall I send it?"));
        assertTrue(c.user("don't send it"));
        assertEquals("Okay, I won't send it.", c.last());
        assertFalse(c.waiting());
    }

    @Test
    public void calendarAsksTheTimeForADateOnlyRequest() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR);
        CalendarFlow.handle(c, "mark on the calendar on 18 december i have a doctor appointment");
        assertTrue(c.last(), c.last().startsWith("What time on ") && c.last().contains("18 December"));
        assertTrue(c.user("10 am"));
        assertTrue(c.last(), c.last().contains("\"Doctor appointment\"") && c.last().contains("at 10:00 AM"));
        assertTrue(c.user("no"));
        assertEquals("Okay, I didn't add it.", c.last());
    }
}
