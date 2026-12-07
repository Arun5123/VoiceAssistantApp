package com.example.voiceassistant.features.wishes;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.example.voiceassistant.assist.FakeConversation;
import com.example.voiceassistant.assist.MessagingApps;
import com.example.voiceassistant.features.briefing.ContactDates;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.Conversation;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class WishFlowTest {
    private final WishFlow.Env realEnv = WishFlow.env;
    private final People.Finder realFinder = People.finder;
    private FakeEnv env;
    private FakeConversation c;
    private final Contact amma = new Contact("1", "Lakshmi Kumar", "+91 98765 43210");
    private final Contact ravi = new Contact("2", "Ravi Kumar", "98765 11111");
    private final Contact raviS = new Contact("3", "Ravi Shankar", "98765 22222");

    static final class FakeEnv implements WishFlow.Env {
        List<MessagingApps.App> apps = new ArrayList<>(Arrays.asList(MessagingApps.App.WHATSAPP, MessagingApps.App.TELEGRAM,
                MessagingApps.App.SMS));
        boolean ai;
        String aiText;
        MessagingApps.App sentApp;
        Contact sentTo;
        String sentText;
        String voiceText;

        @Override public List<MessagingApps.App> apps(Context context) { return apps; }
        @Override public boolean aiReady(Context context) { return ai; }

        @Override
        public void aiDraft(Context context, Occasion occasion, Target target, boolean tamil, Consumer<String> done) {
            done.accept(aiText);
        }

        @Override
        public void send(Conversation c, MessagingApps.App app, Contact contact, String text) {
            sentApp = app;
            sentTo = contact;
            sentText = text;
        }

        @Override
        public void voiceNote(Conversation c, Target target, String text, boolean tamil, MessagingApps.App app) {
            voiceText = text;
        }
    }

    @Before
    public void setUp() {
        env = new FakeEnv();
        WishFlow.env = env;
        Map<String, List<Contact>> book = new HashMap<>();
        book.put("amma", Collections.singletonList(amma));
        book.put("ravi", Arrays.asList(ravi, raviS));
        Map<String, List<String>> aliases = new HashMap<>();
        aliases.put("Lakshmi Kumar", Collections.singletonList("amma"));
        People.finder = new People.Finder() {
            @Override
            public void find(Context context, String spoken, Consumer<List<Contact>> done) {
                List<Contact> found = book.get(spoken);
                done.accept(found == null ? new ArrayList<>() : found);
            }

            @Override
            public List<String> aliases(Context context, String contactName) {
                List<String> a = aliases.get(contactName);
                return a == null ? new ArrayList<>() : a;
            }
        };
        c = new FakeConversation(null);
    }

    @After
    public void tearDown() {
        WishFlow.env = realEnv;
        People.finder = realFinder;
    }

    @Test
    public void draftReadBackThenSendAfterYesAndApp() {
        WishFlow.forName(c, "amma", Occasion.BIRTHDAY, -1, null, null);
        assertTrue(c.last(), c.last().startsWith("Here's a wish for Amma: \"Happy birthday, Amma!"));
        assertTrue(c.last().contains("Shall I send it?"));
        assertTrue(c.user("yes"));
        assertNull("nothing sent before the app is chosen", env.sentText);
        assertTrue(c.last(), c.last().startsWith("Which app"));
        assertTrue(c.user("whatsapp"));
        assertEquals(MessagingApps.App.WHATSAPP, env.sentApp);
        assertEquals(amma, env.sentTo);
        assertTrue(env.sentText.startsWith("Happy birthday, Amma!"));
    }

    @Test
    public void anotherTamilAndOwnWords() {
        WishFlow.forName(c, "amma", Occasion.BIRTHDAY, -1, MessagingApps.App.WHATSAPP, null);
        String first = c.last();
        assertTrue(first.contains("on WhatsApp"));
        assertTrue(c.user("another one"));
        assertFalse(c.last().equals(first));
        assertTrue(c.user("in tamil"));
        assertTrue(c.last(), c.last().contains("பிறந்தநாள் வாழ்த்துகள் அம்மா"));
        assertTrue(c.user("say happy birthday amma, see you tonight"));
        assertTrue(c.last(), c.last().contains("\"happy birthday amma, see you tonight\""));
        assertTrue(c.user("send it"));
        assertEquals("happy birthday amma, see you tonight", env.sentText);
        assertEquals(MessagingApps.App.WHATSAPP, env.sentApp);
    }

    @Test
    public void noMeansNothingIsSent() {
        WishFlow.forName(c, "amma", Occasion.ANNIVERSARY, 35, null, false);
        assertTrue(c.last(), c.last().contains("Happy 35th anniversary, Amma!"));
        assertTrue(c.user("no"));
        assertEquals("Okay, I won't send it.", c.last());
        assertNull(env.sentText);
    }

    @Test
    public void unrelatedReplyIsPassedOn() {
        WishFlow.forName(c, "amma", Occasion.BIRTHDAY, -1, null, null);
        assertFalse(c.user("what's the weather like"));
        assertNull(env.sentText);
    }

    @Test
    public void asksWhichRaviThenDrafts() {
        WishFlow.forName(c, "ravi", Occasion.BIRTHDAY, -1, null, null);
        assertEquals("Which ravi: Ravi Kumar or Ravi Shankar?", c.last());
        assertTrue(c.user("ravi shankar"));
        assertTrue(c.last(), c.last().startsWith("Here's a wish for Ravi:"));
        assertTrue(c.user("yes send it on telegram"));
        assertEquals(raviS, env.sentTo);
        assertEquals(MessagingApps.App.TELEGRAM, env.sentApp);
    }

    @Test
    public void unknownName() {
        WishFlow.forName(c, "zed", Occasion.BIRTHDAY, -1, null, null);
        assertTrue(c.last().startsWith("I couldn't find zed"));
    }

    @Test
    public void voiceNoteHandOff() {
        WishFlow.forName(c, "amma", Occasion.BIRTHDAY, -1, null, null);
        assertTrue(c.user("send it as a voice note"));
        assertTrue(env.voiceText.startsWith("Happy birthday, Amma!"));
        assertNull(env.sentText);
    }

    @Test
    public void aiDraftComesFirstWhenUsable() {
        env.ai = true;
        env.aiText = "Happy birthday, Amma! Thank you for the idlis and the endless patience.";
        WishFlow.forName(c, "amma", Occasion.BIRTHDAY, -1, null, null);
        assertTrue(c.last(), c.last().contains("idlis"));
    }

    @Test
    public void morningOfferOnePersonAndSeveral() {
        WishFlow.offer(c, "It's Amma's birthday today.",
                Collections.singletonList(new WishFlow.Person(amma, amma.getName(), ContactDates.BIRTHDAY, 60)));
        assertEquals("It's Amma's birthday today. Shall I write Lakshmi a little birthday wish?", c.last());
        assertTrue(c.user("yes"));
        assertTrue(c.last(), c.last().startsWith("Here's a wish for Amma:"));

        FakeConversation c2 = new FakeConversation(null);
        WishFlow.offer(c2, "", Arrays.asList(
                new WishFlow.Person(amma, amma.getName(), ContactDates.BIRTHDAY, -1),
                new WishFlow.Person(null, "ravi", ContactDates.ANNIVERSARY, -1)));
        assertTrue(c2.last(), c2.last().contains("Lakshmi Kumar or ravi"));
        assertTrue(c2.user("ravi"));
        assertEquals("Which ravi: Ravi Kumar or Ravi Shankar?", c2.last());
        assertTrue(c2.user("the first one"));
        assertTrue(c2.last(), c2.last().contains("anniversary, Ravi"));
    }
}
