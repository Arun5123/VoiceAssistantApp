package com.example.voiceassistant.features.digest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.briefing.BriefingText;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class DigestTextTest {
    private static DigestData sample() {
        DigestData d = new DigestData();
        d.hour = 8;
        d.ownerName = "Arun";
        d.notes.add(new DigestData.Note("WhatsApp", "Ravi", "", 2));
        d.notes.add(new DigestData.Note("WhatsApp", "Amma", "", 1));
        d.notes.add(new DigestData.Note("Telegram", "Ravi", "", 1));
        d.notes.add(new DigestData.Note("WhatsApp", "Kumar", "Family", 3));
        d.missedCalls.add(new DigestData.Call("Amma", "+919876543210", 1));
        d.missedCalls.add(new DigestData.Call("Amma", "9876543210", 2));
        d.missedCalls.add(new DigestData.Call("", "04423456789", 3));
        d.meetings.add(new DigestData.Meeting("Standup", 10, 0));
        d.meetings.add(new DigestData.Meeting("Budget review", 15, 30));
        d.bills.add(new DigestData.Bill("electricity", 1200, 0));
        d.weather = "It's 29 degrees and sunny in Chennai.";
        d.kuralNumber = 1;
        d.kuralLines = "அகர முதல எழுத்தெல்லாம் ஆதி பகவன் முதற்றே உலகு.";
        d.kuralMeaning = "As the letter A is the first of all letters, so the eternal God is first in the world. More text here.";
        return d;
    }

    @Test
    public void groupsMessagesByPerson() {
        List<DigestText.Sender> s = DigestText.group(sample().notes);
        assertEquals(3, s.size());
        assertEquals("Ravi", s.get(0).name);
        assertEquals(3, s.get(0).count);
        assertTrue(s.get(2).group);
        assertEquals("You have 7 unread messages: 3 from Ravi, one from Amma and 3 in the Family group.",
                DigestText.messages(sample(), false));
    }

    @Test
    public void stripsCountSuffix() {
        assertEquals("Ravi", DigestText.cleanName("Ravi (3 messages)"));
        assertEquals("Priya", DigestText.cleanName("Priya: 2 new messages"));
    }

    @Test
    public void callsGroupedWithUnknowns() {
        assertEquals("Missed calls from Amma twice and an unknown number.", DigestText.calls(sample(), false));
        DigestData none = new DigestData();
        assertEquals("No missed calls.", DigestText.calls(none, false));
        none.canSeeCalls = false;
        assertNull(DigestText.calls(none, false));
    }

    @Test
    public void meetingsBillsKural() {
        assertEquals("Meetings today: Standup at 10 AM and Budget review at 3:30 PM.", DigestText.meetings(sample(), false));
        assertEquals("Bill due: electricity of 1,200 rupees today.", DigestText.bills(sample().bills, false));
        assertEquals("Today's Thirukkural, number 1, says: As the letter A is the first of all letters, so the eternal God is first in the world.",
                DigestText.kural(sample(), false));
        assertTrue(DigestText.kural(sample(), true).startsWith("இன்றைய திருக்குறள்: அகர"));
    }

    @Test
    public void wholeDigestFitsThirtySeconds() {
        String en = DigestText.compose(sample(), false);
        assertTrue(en, en.startsWith("Good morning, Arun! Here's your digest. You have 7 unread"));
        assertTrue(BriefingText.words(en) <= DigestText.MAX_WORDS_EN);
        assertFalse(en.contains("sir"));
        String ta = DigestText.compose(sample(), true);
        assertTrue(ta.startsWith("காலை வணக்கம் Arun!"));
        assertTrue(BriefingText.words(ta) <= DigestText.MAX_WORDS_TA);
    }

    @Test
    public void emptyDayIsShortAndKind() {
        DigestData d = new DigestData();
        d.hour = 19;
        assertEquals("Good evening! Here's your digest. No unread messages. No missed calls. No meetings today.",
                DigestText.compose(d, false));
    }

    @Test
    public void notificationFallback() {
        String n = DigestText.notification(sample(), false);
        assertTrue(n.contains("Ravi") && n.contains("Standup") && n.contains("electricity"));
        assertEquals(Arrays.asList(), new DigestData().bills);
    }
}
