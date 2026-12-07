package com.example.voiceassistant.features.inbox;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class InboxDigestTest {
    // A WhatsApp chat list as read from the screen at 6 pm on Tuesday 10 Nov 2026 (shared with InboxFlowTest).
    static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 10, 18, 0);

    static List<RawRow> whatsappScreen() {
        return Arrays.asList(
                RawRow.of("Archived"),
                RawRow.of("Ravi", "5:40 pm", "Are you free tomorrow?", "1"),
                RawRow.of("Family", "5:00 pm", "Amma: Dinner at 8", "5"),
                RawRow.of("Anitha", "4:30 pm", "Are you doing good?", "2"),
                RawRow.of("Zomato", "4:00 pm", "Flat 50% off on your next order! Use code YUMMY", "1"),
                RawRow.of("Kumar", "2:00 pm", "Can you send the document by Friday?").withDescs("Read"),
                RawRow.of("Apartment owners", "1:00 pm", "Secretary: Water off at 10", "12").withDescs("Muted"),
                RawRow.of("Swiggy", "Yesterday", "Your cravings called. Order now and get free delivery"),
                RawRow.of("Me (You)", "Yesterday", "notes"),
                RawRow.of("Old friend", "Oct 31", "ok"));
    }

    static InboxDigest whatsappDigest() {
        return InboxDigest.of(InboxApp.WHATSAPP, ChatListAdapter.of(InboxApp.WHATSAPP).parseAll(whatsappScreen()), NOW);
    }

    private static List<String> names(List<InboxItem> items) {
        List<String> out = new ArrayList<>();
        for (InboxItem i : items) out.add(i.name());
        return out;
    }

    @Test
    public void sortsTheSampleScreen() {
        InboxDigest d = whatsappDigest();
        assertEquals(Arrays.asList("Ravi", "Anitha"), names(d.people));
        assertEquals(Arrays.asList("Family"), names(d.groups));
        assertEquals(Arrays.asList("Kumar"), names(d.followUps));
        assertEquals(2, d.promos.size());
        assertEquals("Zomato", d.promos.get(0).title);
        assertEquals(1, d.mutedGroups);
        assertEquals(Arrays.asList("Ravi", "Anitha", "Family", "Kumar"), names(d.walk()));
        assertFalse(d.isEmpty());
    }

    @Test
    public void newestFirstEvenWhenListOrderDiffers() {
        List<ListRow> rows = ChatListAdapter.of(InboxApp.WHATSAPP).parseAll(Arrays.asList(
                RawRow.of("Pinned person", "Mon", "Call me when free", "1").withDescs("Pinned"),
                RawRow.of("Ravi", "5:50 pm", "Reached?", "1")));
        InboxDigest d = InboxDigest.of(InboxApp.WHATSAPP, rows, NOW);
        assertEquals(Arrays.asList("Ravi", "Pinned person"), names(d.people));
    }

    @Test
    public void ownMessagesWithoutAQuestionAreNotFollowedUp() {
        List<ListRow> rows = ChatListAdapter.of(InboxApp.WHATSAPP).parseAll(Arrays.asList(
                RawRow.of("Kumar", "2:00 pm", "Ok thanks").withDescs("Read")));
        InboxDigest d = InboxDigest.of(InboxApp.WHATSAPP, rows, NOW);
        assertTrue(d.followUps.isEmpty());
        assertTrue(d.isEmpty());
    }

    @Test
    public void tooFreshForFollowUp() {
        List<ListRow> rows = ChatListAdapter.of(InboxApp.WHATSAPP).parseAll(Arrays.asList(
                RawRow.of("Kumar", "5:30 pm", "Can you send it?").withDescs("Read")));
        assertTrue(InboxDigest.of(InboxApp.WHATSAPP, rows, NOW).followUps.isEmpty());
    }

    @Test
    public void readGroupWithoutBadgeIsLeftAlone() {
        List<ListRow> rows = ChatListAdapter.of(InboxApp.WHATSAPP).parseAll(Arrays.asList(
                RawRow.of("Family", "5:00 pm", "Amma: Dinner at 8")));
        assertTrue(InboxDigest.of(InboxApp.WHATSAPP, rows, NOW).groups.isEmpty());
    }

    @Test
    public void emails() {
        List<ListRow> rows = new ArrayList<>();
        rows.add(EmailRows.of("Ravi Kumar", "4:00 PM", "Trip plan", "Can you check the dates and let me know?"));
        rows.add(EmailRows.of("Swiggy", "3:00 PM", "Your weekend treat", "Flat 50% off. Order now"));
        rows.add(EmailRows.of("noreply@bank.com", "2:00 PM", "Statement", "Your e-statement is ready"));
        rows.add(EmailRows.of("Meena, me 2", "Nov 9", "Budget", "Could you send the numbers?"));
        InboxDigest d = InboxDigest.of(InboxApp.GMAIL, rows, NOW);
        assertEquals(Arrays.asList("Ravi Kumar"), names(d.people));
        assertEquals(2, d.promos.size());
        assertEquals(Arrays.asList("Meena"), names(d.followUps));
    }

    @Test
    public void walkIsCapped() {
        List<RawRow> raw = new ArrayList<>();
        for (int i = 0; i < 20; i++) raw.add(RawRow.of("Friend " + (char) ('A' + i), "5:" + (10 + i) + " pm", "Hi, are you there?", "1"));
        InboxDigest d = InboxDigest.of(InboxApp.WHATSAPP, ChatListAdapter.of(InboxApp.WHATSAPP).parseAll(raw), NOW);
        assertEquals(20, d.people.size());
        assertEquals(InboxDigest.MAX_WALK, d.walk().size());
        assertEquals("Friend T", d.walk().get(0).name());
    }

    // ---------------------------------------------------------------- speech

    @Test
    public void summarySpeech() {
        InboxDigest d = whatsappDigest();
        assertEquals("On WhatsApp, 2 people and 1 group are waiting for a reply. 1 muted group has new messages too."
                + " Ravi asked: Are you free tomorrow? Anitha asked: Are you doing good? In Family, Amma said: Dinner at 8."
                + " Kumar hasn't answered your last message yet.", InboxSpeech.summary(d, false));
        assertEquals("You also have 2 promotional messages, want me to list them?", InboxSpeech.promoQuestion(d, false));
        assertEquals("They're from Zomato and Swiggy.", InboxSpeech.promoList(d, false));
    }

    @Test
    public void tamilSummary() {
        String s = InboxSpeech.summary(whatsappDigest(), true);
        assertTrue(s, s.startsWith("வாட்ஸ்அப்-இல் 2 பேர், 1 குழு"));
        assertTrue(InboxSpeech.promoQuestion(whatsappDigest(), true).contains("2 விளம்பர"));
    }

    @Test
    public void nobodyWaiting() {
        InboxDigest d = InboxDigest.of(InboxApp.TELEGRAM, new ArrayList<>(), NOW);
        assertEquals("Nobody on Telegram is waiting for a reply.", InboxSpeech.summary(d, false));
        assertNull(InboxSpeech.promoQuestion(d, false));
    }

    @Test
    public void onlyPromotions() {
        List<ListRow> rows = ChatListAdapter.of(InboxApp.WHATSAPP).parseAll(Arrays.asList(
                RawRow.of("Zomato", "4:00 pm", "Flat 50% off on your next order!", "1")));
        InboxDigest d = InboxDigest.of(InboxApp.WHATSAPP, rows, NOW);
        assertEquals("You have 1 promotional message, want me to list them?", InboxSpeech.promoQuestion(d, false));
    }

    @Test
    public void lines() {
        InboxDigest d = whatsappDigest();
        InboxItem ravi = d.people.get(0);
        assertEquals("Ravi asked: Are you free tomorrow?", InboxSpeech.line(ravi, InboxApp.WHATSAPP, false));
        ravi.latest.add(new ChatReader.Message(null, "Hi"));
        ravi.latest.add(new ChatReader.Message(null, "Are you free tomorrow?"));
        assertEquals("Ravi wrote: Hi. Are you free tomorrow?", InboxSpeech.opened(ravi, InboxApp.WHATSAPP, false));
        assertEquals("Hi Are you free tomorrow?", ravi.messageForReply());
        InboxItem kumar = d.followUps.get(0);
        assertEquals("You wrote to Kumar: Can you send the document by Friday? No answer yet.",
                InboxSpeech.opened(kumar, InboxApp.WHATSAPP, false));
    }

    @Test
    public void mediaLine() {
        List<ListRow> rows = ChatListAdapter.of(InboxApp.WHATSAPP).parseAll(Arrays.asList(
                RawRow.of("Priya", "5:00 pm", "Voice message (0:12)", "1")));
        InboxDigest d = InboxDigest.of(InboxApp.WHATSAPP, rows, NOW);
        assertEquals("Priya sent you a voice message.", InboxSpeech.line(d.people.get(0), InboxApp.WHATSAPP, false));
    }

    @Test
    public void emailLine() {
        List<ListRow> rows = new ArrayList<>();
        rows.add(EmailRows.of("Ravi Kumar", "4:00 PM", "Trip plan", "Can you check the dates?"));
        InboxDigest d = InboxDigest.of(InboxApp.GMAIL, rows, NOW);
        assertEquals("Ravi Kumar emailed about Trip plan: Can you check the dates?", InboxSpeech.line(d.people.get(0), InboxApp.GMAIL, false));
    }

    @Test
    public void optionsAndShorten() {
        assertEquals("You could say. One: Yes. Two: No. Which one? Or tell me what to say, or say next.",
                InboxSpeech.options(Arrays.asList("Yes.", "No."), false, true));
        assertEquals("You could say. One: Yes. Which one?", InboxSpeech.options(Arrays.asList("Yes."), false, false));
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 60; i++) b.append("word ");
        assertTrue(InboxSpeech.shorten(b.toString()).endsWith("…"));
        assertTrue(InboxSpeech.shorten(b.toString()).length() <= 141);
    }
}
