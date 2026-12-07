package com.example.voiceassistant.features.whatsapp;

import static com.example.voiceassistant.features.whatsapp.Samples.m;
import static com.example.voiceassistant.features.whatsapp.Samples.mine;
import static com.example.voiceassistant.features.whatsapp.Samples.person;
import static com.example.voiceassistant.features.whatsapp.Samples.plain;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.services.NotificationReaderService.Item;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Grouping, ordering and the spoken summary. */
public class DigestTest {

    private static Digest evening() {
        return Digest.of(ChatBuilder.build(Samples.evening(), WhatsAppCommand.Apps.ALL), false);
    }

    private static List<String> names(List<Chat> chats) {
        List<String> out = new ArrayList<>();
        for (Chat c : chats) out.add(c.name);
        return out;
    }

    @Test
    public void groupsPeopleGroupsAndPromotions() {
        Digest d = evening();
        assertEquals(List.of("Ravi", "Amma"), names(d.people));
        assertEquals(List.of("Family"), names(d.groups));
        assertEquals(List.of("Zomato", "Myntra", "+91 98400 12345", "Sri Murugan Stores"), names(d.promos));
        assertEquals(7, d.chatCount());
        assertEquals(3 + 1 + 5 + 4, d.messageCount());
    }

    @Test
    public void rollUpNotificationIsSkipped() {
        assertTrue(ChatBuilder.isNotice(plain("WhatsApp", "14 messages from 6 chats", 1)));
        assertTrue(ChatBuilder.isNotice(plain("WhatsApp", "Checking for new messages", 1)));
        assertFalse(ChatBuilder.isNotice(plain("Ravi", "Hi", 1)));
    }

    @Test
    public void notificationsOfOneChatAreMerged() {
        List<Item> items = new ArrayList<>();
        items.add(person("Ravi", m("Ravi", "Hey", 10)));
        items.add(person("Ravi", m("Ravi", "Hey", 10), m("Ravi", "Free now?", 2)));
        List<Chat> chats = ChatBuilder.build(items, WhatsAppCommand.Apps.ALL);
        assertEquals(1, chats.size());
        assertEquals(2, chats.get(0).lines.size());
        assertEquals("Free now?", chats.get(0).latest().text);
    }

    @Test
    public void onlyMessagesAfterMyLastReplyCount() {
        List<Chat> chats = ChatBuilder.build(List.of(person("Ravi", m("Ravi", "Coming?", 30), mine("Yes, at 8", 25),
                m("Ravi", "Okay, bring the charger", 3))), WhatsAppCommand.Apps.ALL);
        assertEquals(1, chats.get(0).lines.size());
        assertEquals(1, chats.get(0).unread);
    }

    @Test
    public void oldStyleGroupTitleIsAGroup() {
        List<Chat> chats = ChatBuilder.build(List.of(plain("Ravi @ College Gang", "Reunion on Saturday", 5)),
                WhatsAppCommand.Apps.ALL);
        assertTrue(chats.get(0).group);
        assertEquals("College Gang", chats.get(0).name);
        assertEquals("Ravi", chats.get(0).lines.get(0).sender);
    }

    @Test
    public void businessOnlyWhenAsked() {
        List<Item> items = List.of(person("Ravi", m("Ravi", "Hi", 5)),
                Samples.business("Customer 1", m("Customer 1", "Is the shop open today?", 3)));
        assertEquals(2, ChatBuilder.build(items, WhatsAppCommand.Apps.ALL).size());
        List<Chat> biz = ChatBuilder.build(items, WhatsAppCommand.Apps.BUSINESS);
        assertEquals(1, biz.size());
        assertEquals("Customer 1", biz.get(0).name);
    }

    @Test
    public void busyChatBeatsASlightlyNewerSingleMessage() {
        List<Item> items = List.of(person("Karthik", m("Karthik", "ok", 1)),
                person("Ravi", m("Ravi", "a", 12), m("Ravi", "b", 11), m("Ravi", "c", 10), m("Ravi", "where are you?", 9)));
        Digest d = Digest.of(ChatBuilder.build(items, WhatsAppCommand.Apps.ALL), false);
        assertEquals(List.of("Ravi", "Karthik"), names(d.people));
        // ...but a single message from hours ago stays behind a recent one.
        items = List.of(person("Karthik", m("Karthik", "ok", 1)),
                person("Ravi", m("Ravi", "a", 300), m("Ravi", "where are you?", 299)));
        d = Digest.of(ChatBuilder.build(items, WhatsAppCommand.Apps.ALL), false);
        assertEquals(List.of("Karthik", "Ravi"), names(d.people));
    }

    @Test
    public void summaryReadsLikeAPerson() {
        Digest d = evening();
        Map<Chat, String> gist = new IdentityHashMap<>();
        gist.put(d.groups.get(0), "Sunday's lunch");
        String s = DigestSpeech.summary(d.withGists(gist), false);
        assertTrue(s, s.startsWith("You have 13 unread WhatsApp messages in 7 chats."));
        assertTrue(s, s.contains("Ravi sent 3, the latest: Are you coming tonight?"));
        assertTrue(s, s.contains("Amma: Call me when you're free."));
        assertTrue(s, s.contains("In the Family group, Priya and Appa sent 5 messages, mostly about Sunday's lunch."));
        assertTrue(s, s.contains("And 4 look promotional, from Zomato, Myntra and two others; I'll skip those."));
        assertTrue(s, s.indexOf("Ravi") < s.indexOf("Amma") && s.indexOf("Amma") < s.indexOf("Family"));
    }

    @Test
    public void groupWithoutTopicReadsTheLatestLine() {
        Digest d = evening();
        String line = DigestSpeech.groupLine(d.groups.get(0), null, false);
        assertEquals("In the Family group, Priya and Appa sent 5 messages; the latest, from Priya: See you all at 1.", line);
    }

    @Test
    public void promotionsListedOneLineEach() {
        String s = DigestSpeech.promoList(evening().promos, false);
        assertTrue(s, s.startsWith("Zomato: Flat 50% OFF on your next order!"));
        assertTrue(s, s.contains("Myntra: End of Season Sale is LIVE"));
        assertTrue(s, s.contains("An unknown number: Congratulations!"));
        assertFalse(s, s.contains("http"));
    }

    @Test
    public void mediaAndLinksAreSpokenInWords() {
        assertEquals("a photo.", DigestSpeech.say("📷 Photo", false));
        assertEquals("a voice message.", DigestSpeech.say("🎤 Voice message (0:12)", false));
        assertEquals("Watch this, with a YouTube link.", DigestSpeech.say("Watch this https://youtu.be/abc", false));
        assertEquals("a thumbs up.", DigestSpeech.say("👍", false));
    }

    @Test
    public void numbersAreReadByTheirLastDigits() {
        Chat c = ChatBuilder.build(List.of(person("+91 98765 43210", m("+91 98765 43210", "Hi, is this Arun?", 3))),
                WhatsAppCommand.Apps.ALL).get(0);
        assertEquals("a number ending in 3 2 1 0", DigestSpeech.who(c, false));
    }

    @Test
    public void groupGistIsGroundedAndShort() {
        Chat family = evening().groups.get(0);
        assertEquals("Sunday's lunch", GroupGist.clean("Mostly about Sunday's lunch.", family));
        assertNull(GroupGist.clean("Planning a trip to Goa", family));
        assertNull(GroupGist.clean("Sorry, I cannot help with that", family));
        assertNull(GroupGist.clean(null, family));
        assertTrue(GroupGist.compute(Collections.singletonList(family), null, 100).isEmpty());
        Map<Chat, String> got = GroupGist.compute(Collections.singletonList(family), (s, p) -> "Sunday lunch", 2000);
        assertEquals("Sunday lunch", got.get(family));
    }

    @Test
    public void onlyPromotions() {
        Digest d = Digest.of(ChatBuilder.build(List.of(person("Zomato", m("Zomato", "Flat 50% off today. Order now!", 3))),
                WhatsAppCommand.Apps.ALL), false);
        assertEquals("You have one unread WhatsApp message, and it looks promotional: from Zomato.", DigestSpeech.summary(d, false));
    }

    /** Reviewer (resumed): the Tamil summary, offer, options and read-back are Tamil, with no English phrasing left in. */
    @Test
    public void tamilWording() {
        Digest d = evening();
        String summary = DigestSpeech.summary(d, true);
        assertTrue(summary, summary.startsWith("உங்களுக்கு "));
        assertTrue(summary, summary.contains("விளம்பர"));
        for (String english : new String[]{"You have", "sent", "the latest", "promotional", "I'll skip", "In the"}) {
            assertFalse(english + " in: " + summary, summary.contains(english));
        }
        Chat ravi = d.people.get(0);
        String offer = DigestSpeech.offer(ravi, true, true);
        assertTrue(offer, offer.endsWith("பதில் பரிந்துரைக்கட்டுமா?") && !offer.contains("Shall"));
        String options = DigestSpeech.options(List.of("சரி, வருகிறேன்.", "இன்று முடியாது."), true);
        assertTrue(options, options.startsWith("ஒன்று: ") && options.contains("இரண்டு: ") && !options.contains("Say"));
        String back = DigestSpeech.readBack(ravi, "சரி, வருகிறேன்", true);
        assertTrue(back, back.contains("சரி, வருகிறேன்.") && back.endsWith("அனுப்பட்டுமா?"));
    }
}
