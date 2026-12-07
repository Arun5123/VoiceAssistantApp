package com.example.voiceassistant.features.briefing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.briefing.BriefingCommands.BirthdayQuery;
import com.example.voiceassistant.features.briefing.BriefingCommands.BirthdayType;
import com.example.voiceassistant.features.briefing.BriefingCommands.RainToggle;

import org.junit.Test;

import java.util.Arrays;

public class BriefingCommandsTest {
    @Test
    public void briefingPhrases() {
        for (String s : new String[]{"brief me", "good morning briefing", "daily briefing", "what's my day like",
                "my day", "whats my day like today", "what does my day look like", "how does my day look",
                "give me my morning briefing", "what do i have today", "brief me about my day"}) {
            assertTrue(s, BriefingCommands.isBriefing(s));
        }
    }

    @Test
    public void notBriefing() {
        for (String s : new String[]{"what day is it", "good morning", "brief me on cricket", "you made my day",
                "what's on my calendar today", "my day off is friday", "what is the weather", "give me a news briefing"}) {
            assertFalse(s, BriefingCommands.isBriefing(s));
        }
    }

    @Test
    public void rainToggles() {
        assertEquals(RainToggle.ON, BriefingCommands.rainToggle("turn on rain alerts"));
        assertEquals(RainToggle.ON, BriefingCommands.rainToggle("enable rain alert"));
        assertEquals(RainToggle.ON, BriefingCommands.rainToggle("alert me if it is going to rain"));
        assertEquals(RainToggle.OFF, BriefingCommands.rainToggle("turn off rain alerts"));
        assertEquals(RainToggle.OFF, BriefingCommands.rainToggle("stop rain notifications"));
        assertEquals(RainToggle.STATUS, BriefingCommands.rainToggle("are rain alerts on"));
        assertEquals(RainToggle.STATUS, BriefingCommands.rainToggle("rain alerts"));
        assertNull(BriefingCommands.rainToggle("will it rain today"));
        assertNull(BriefingCommands.rainToggle("turn on the light"));
        // Forecast questions are not the setting.
        assertNull(BriefingCommands.rainToggle("tell me if it will rain today"));
        assertNull(BriefingCommands.rainToggle("is there any rain warning today"));
        assertNull(BriefingCommands.rainToggle("any rain warning on tuesday in chennai"));
        assertEquals(RainToggle.ON, BriefingCommands.rainToggle("tell me every morning if it will rain"));
        assertEquals(RainToggle.ON, BriefingCommands.rainToggle("rain alerts on"));
        assertEquals(RainToggle.STATUS, BriefingCommands.rainToggle("do i have rain alerts"));
    }

    @Test
    public void birthdayLists() {
        BirthdayQuery q = BriefingCommands.birthdayQuery("whose birthday is today");
        assertEquals(BirthdayType.LIST, q.type);
        assertEquals(0, q.fromDay);
        assertEquals(0, q.toDay);
        assertEquals(ContactDates.BIRTHDAY, q.kind);

        q = BriefingCommands.birthdayQuery("any birthdays this week");
        assertEquals(BirthdayType.LIST, q.type);
        assertEquals(6, q.toDay);
        assertEquals("this week", q.range);

        q = BriefingCommands.birthdayQuery("any anniversaries tomorrow");
        assertEquals(ContactDates.ANNIVERSARY, q.kind);
        assertEquals(1, q.fromDay);

        q = BriefingCommands.birthdayQuery("what's the next birthday");
        assertEquals(BirthdayType.LIST, q.type);
        assertEquals("coming up", q.range);

        assertEquals(30, BriefingCommands.birthdayQuery("upcoming birthdays").toDay);
    }

    @Test
    public void birthdayPerson() {
        BirthdayQuery q = BriefingCommands.birthdayQuery("when is ravi's birthday");
        assertEquals(BirthdayType.PERSON, q.type);
        assertEquals("ravi", q.name);
        assertEquals("ravi kumar", BriefingCommands.birthdayQuery("when is the birthday of ravi kumar").name);
        assertEquals("priya", BriefingCommands.birthdayQuery("priya's birthday").name);
        assertEquals("ravi", BriefingCommands.birthdayQuery("what day is ravi's birthday").name);
        q = BriefingCommands.birthdayQuery("when is kumar's wedding anniversary");
        assertEquals(ContactDates.ANNIVERSARY, q.kind);
        assertEquals("kumar", q.name);
    }

    @Test
    public void birthdayWish() {
        BirthdayQuery q = BriefingCommands.birthdayQuery("send ravi a birthday wish");
        assertEquals(BirthdayType.WISH, q.type);
        assertEquals("ravi", q.name);
        assertEquals("ravi", BriefingCommands.birthdayQuery("wish ravi a happy birthday").name);
        assertEquals("anand", BriefingCommands.birthdayQuery("send a birthday wish to anand").name);
        q = BriefingCommands.birthdayQuery("send birthday wishes");
        assertEquals(BirthdayType.WISH, q.type);
        assertNull(q.name);
    }

    @Test
    public void leavesOtherCommandsAlone() {
        for (String s : new String[]{"remind me about ravi's birthday", "play happy birthday song",
                "add ravi's birthday to my calendar", "happy birthday", "when is my birthday",
                "birthday gift ideas for my wife", "note down ravi's birthday is tomorrow",
                "any birthday notifications today", "send a birthday message to ravi on whatsapp", "what is the weather"}) {
            assertNull(s, BriefingCommands.birthdayQuery(s));
        }
    }

    @Test
    public void pickName() {
        assertEquals(1, BriefingCommands.pickName("priya", Arrays.asList("Ravi Kumar", "Priya S")));
        assertEquals(0, BriefingCommands.pickName("send it to ravi", Arrays.asList("Ravi Kumar", "Priya S")));
        assertEquals(1, BriefingCommands.pickName("the second one", Arrays.asList("Ravi Kumar", "Priya S")));
        assertEquals(-1, BriefingCommands.pickName("nobody", Arrays.asList("Ravi Kumar", "Priya S")));
    }

    @Test
    public void tamilRangeLabels() {
        assertEquals("இன்று", BriefingCommands.rangeLabel("today", true));
        assertEquals("this week", BriefingCommands.rangeLabel("this week", false));
    }
}
