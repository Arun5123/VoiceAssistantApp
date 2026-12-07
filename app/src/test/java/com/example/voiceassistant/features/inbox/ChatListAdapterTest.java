package com.example.voiceassistant.features.inbox;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/** Sample chat-list screens per app, as the accessibility service reads them. */
public class ChatListAdapterTest {
    private final ChatListAdapter whatsapp = ChatListAdapter.of(InboxApp.WHATSAPP);
    private final ChatListAdapter telegram = ChatListAdapter.of(InboxApp.TELEGRAM);
    private final ChatListAdapter messages = ChatListAdapter.of(InboxApp.MESSAGES);
    private final ChatListAdapter instagram = ChatListAdapter.of(InboxApp.INSTAGRAM);
    private final ChatListAdapter teams = ChatListAdapter.of(InboxApp.TEAMS);

    // ---------------------------------------------------------------- WhatsApp

    @Test
    public void whatsappPersonWithBadge() {
        ListRow r = whatsapp.parse(RawRow.of("Ravi", "10:45 am", "Are you free tomorrow?", "2"));
        assertEquals("Ravi", r.title);
        assertEquals("Are you free tomorrow?", r.preview);
        assertEquals("10:45 am", r.time);
        assertEquals(2, r.unread);
        assertFalse(r.group);
        assertFalse(r.fromMe);
    }

    @Test
    public void whatsappGroupSenderPrefix() {
        ListRow r = whatsapp.parse(RawRow.of("Family", "9:02 pm", "Amma: Dinner at 8", "5"));
        assertTrue(r.group);
        assertEquals("Amma", r.lastSender);
        assertEquals("Dinner at 8", r.preview);
        assertEquals(5, r.unread);
    }

    @Test
    public void whatsappGroupSenderOnItsOwnLine() {
        ListRow r = whatsapp.parse(RawRow.of("College gang", "Yesterday", "~ Priya:", "Reunion on Sunday?"));
        assertTrue(r.group);
        assertEquals("Priya", r.lastSender);
        assertEquals("Reunion on Sunday?", r.preview);
    }

    @Test
    public void whatsappOwnMessageByTick() {
        ListRow r = whatsapp.parse(RawRow.of("Kumar", "8:15 am", "Can you send the document?").withDescs("Read"));
        assertTrue(r.fromMe);
        assertEquals(0, r.unread);
    }

    @Test
    public void whatsappYouPrefixMakesGroupAndMine() {
        ListRow r = whatsapp.parse(RawRow.of("Office team", "11:00 am", "You: Done, sent it"));
        assertTrue(r.fromMe);
        assertTrue(r.group);
        assertEquals("Done, sent it", r.preview);
    }

    @Test
    public void whatsappMutedFromIcon() {
        ListRow r = whatsapp.parse(RawRow.of("Apartment owners", "7:30 am", "Secretary: Water off at 10", "12").withDescs("Muted"));
        assertTrue(r.muted);
        assertTrue(r.group);
        assertEquals(12, r.unread);
    }

    @Test
    public void whatsappUnreadInDescription() {
        ListRow r = whatsapp.parse(RawRow.of("Anitha", "Mon", "Call me when free").withDescs("3 unread messages"));
        assertEquals(3, r.unread);
    }

    @Test
    public void whatsappTypingPreviewIsBlank() {
        ListRow r = whatsapp.parse(RawRow.of("Ravi", "10:45 am", "typing…"));
        assertEquals("", r.preview);
    }

    @Test
    public void whatsappTabsAndHeadersAreNotChats() {
        assertNull(whatsapp.parse(RawRow.of("Archived")));
        assertNull(whatsapp.parse(RawRow.of("Chats")));
        assertNull(whatsapp.parse(RawRow.of("Unread", "3")));
        assertNull(whatsapp.parse(RawRow.of("10:45 am")));
    }

    @Test
    public void parseAllDropsRepeatsAndHeaders() {
        List<RawRow> screen = Arrays.asList(
                RawRow.of("Archived"),
                RawRow.of("Ravi", "10:45 am", "Are you free tomorrow?", "1"),
                RawRow.of("Family", "9:02 pm", "Amma: Dinner at 8", "5"),
                RawRow.of("Ravi", "10:45 am", "Are you free tomorrow?", "1"),
                RawRow.of("Zomato", "Yesterday", "Flat 50% off on your next order!"));
        List<ListRow> rows = whatsapp.parseAll(screen);
        assertEquals(3, rows.size());
        assertEquals("Ravi", rows.get(0).title);
        assertEquals("Zomato", rows.get(2).title);
    }

    @Test
    public void parseAllToleratesNull() {
        assertTrue(whatsapp.parseAll(null).isEmpty());
    }

    // ---------------------------------------------------------------- Telegram

    @Test
    public void telegramGroupDescription() {
        ListRow r = telegram.parse(new RawRow(List.of(),
                List.of("Group. Family. 5 new messages. Received yesterday at 9:02 PM. Amma. Dinner at 8"), RawRow.Side.LEFT));
        assertEquals("Family", r.title);
        assertTrue(r.group);
        assertEquals(5, r.unread);
        assertEquals("Amma", r.lastSender);
        assertEquals("Dinner at 8", r.preview);
        assertEquals("yesterday at 9:02 PM", r.time);
    }

    @Test
    public void telegramPersonSentByMe() {
        ListRow r = telegram.parse(new RawRow(List.of(),
                List.of("Karthik. Sent today at 10:05 AM. Please share the photos"), RawRow.Side.LEFT));
        assertEquals("Karthik", r.title);
        assertTrue(r.fromMe);
        assertFalse(r.group);
        assertEquals("Please share the photos", r.preview);
    }

    @Test
    public void telegramChannelIsMarked() {
        ListRow r = telegram.parse(new RawRow(List.of(),
                List.of("Channel. Tech Deals. 40 new messages. Received today at 8:00 AM. Big sale on phones"), RawRow.Side.LEFT));
        assertEquals("Tech Deals (channel)", r.title);
        assertTrue(r.group);
    }

    @Test
    public void telegramMutedPerson() {
        ListRow r = telegram.parse(new RawRow(List.of(),
                List.of("Suresh. Muted. 2 new messages. Received today at 7:40 AM. Good morning"), RawRow.Side.LEFT));
        assertTrue(r.muted);
        assertEquals(2, r.unread);
    }

    @Test
    public void telegramPlainTextsFallBack() {
        ListRow r = telegram.parse(RawRow.of("Meena", "9:15 PM", "See you tomorrow", "1"));
        assertEquals("Meena", r.title);
        assertEquals(1, r.unread);
    }

    @Test
    public void telegramArchiveIsNotAChat() {
        assertNull(telegram.parse(new RawRow(List.of(), List.of("Archived Chats. Received today at 9:00 AM. Bot"), RawRow.Side.LEFT)));
    }

    // ---------------------------------------------------------------- Messages

    @Test
    public void messagesYouPrefix() {
        ListRow r = messages.parse(RawRow.of("Amma", "You: Reached home", "9:30 PM"));
        assertTrue(r.fromMe);
        assertEquals("Reached home", r.preview);
        assertFalse(r.group);
    }

    @Test
    public void messagesSenderLikeTextStaysInOneToOne() {
        ListRow r = messages.parse(RawRow.of("Ravi", "Venue: Taj hotel at 7", "8:00 PM"));
        assertFalse(r.group);
        assertTrue(r.preview, r.preview.contains("Taj hotel"));
    }

    @Test
    public void messagesGroupThread() {
        ListRow r = messages.parse(RawRow.of("Ravi, Kumar", "Kumar: ok da", "Yesterday").withDescs("Unread"));
        assertTrue(r.group);
        assertEquals(-1, r.unread);
    }

    @Test
    public void messagesBankSenderId() {
        ListRow r = messages.parse(RawRow.of("VM-HDFCBK", "Rs 500 debited from a/c XX1234", "2:10 PM"));
        assertEquals("VM-HDFCBK", r.title);
    }

    // ---------------------------------------------------------------- Instagram

    @Test
    public void instagramDotTime() {
        ListRow r = instagram.parse(RawRow.of("priya_k", "Are you free? · 2h"));
        assertEquals("priya_k", r.title);
        assertEquals("Are you free?", r.preview);
        assertEquals("2h", r.time);
    }

    @Test
    public void instagramNewMessagesCount() {
        ListRow r = instagram.parse(RawRow.of("arjun", "2 new messages · 1h"));
        assertEquals(2, r.unread);
    }

    @Test
    public void instagramSentIsMine() {
        ListRow r = instagram.parse(RawRow.of("deepa", "Sent 3h ago"));
        assertTrue(r.fromMe);
    }

    @Test
    public void instagramActiveNowIsPresence() {
        ListRow r = instagram.parse(RawRow.of("vikram", "Active now", "See you there · 5m"));
        assertEquals("See you there", r.preview);
    }

    // ---------------------------------------------------------------- Teams

    @Test
    public void teamsDescriptionFlags() {
        ListRow r = teams.parse(new RawRow(List.of("Ravi Kumar", "10:45 AM", "Can you join the call?"),
                List.of("Ravi Kumar, Unread, Can you join the call?, 10:45 AM"), RawRow.Side.LEFT));
        assertEquals("Ravi Kumar", r.title);
        assertEquals(-1, r.unread);
        assertEquals("Can you join the call?", r.preview);
    }

    @Test
    public void teamsGroupChat() {
        ListRow r = teams.parse(RawRow.of("Project Alpha", "Yesterday", "Suresh: Deck is ready"));
        assertTrue(r.group);
        assertEquals("Suresh", r.lastSender);
    }

    @Test
    public void teamsOnlyDescription() {
        ListRow r = teams.parse(new RawRow(List.of(), List.of("Meena, Unread, Lunch?, 12:30 PM"), RawRow.Side.LEFT));
        assertEquals("Meena", r.title);
        assertEquals(-1, r.unread);
    }

    @Test
    public void ofPicksWhatsAppForBusiness() {
        assertTrue(ChatListAdapter.of(InboxApp.WHATSAPP_BUSINESS) instanceof ChatListAdapter.WhatsApp);
        assertTrue(ChatListAdapter.of(InboxApp.TELEGRAM) instanceof ChatListAdapter.Telegram);
    }

    @Test
    public void callsTabButtonsAreNotChats() {
        assertNull(whatsapp.parse(RawRow.of("Call", "Schedule")));
        assertNull(whatsapp.parse(RawRow.of("Schedule")));
        assertNull(whatsapp.parse(RawRow.of("Keypad")));
    }
}
