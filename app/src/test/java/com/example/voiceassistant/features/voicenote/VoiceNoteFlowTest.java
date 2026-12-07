package com.example.voiceassistant.features.voicenote;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.example.voiceassistant.assist.FakeConversation;
import com.example.voiceassistant.assist.MessagingApps;
import com.example.voiceassistant.features.wishes.People;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.Conversation;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

public class VoiceNoteFlowTest {
    private final VoiceNoteFlow.Env realEnv = VoiceNoteFlow.env;
    private final People.Finder realFinder = People.finder;
    private FakeEnv env;
    private FakeConversation c;
    private final Contact amma = new Contact("1", "Lakshmi Kumar", "+91 98765 43210");
    private final Contact arun = new Contact("2", "Arun Prakash", "98765 11111");

    static final class FakeEnv implements VoiceNoteFlow.Env {
        List<MessagingApps.App> apps = new ArrayList<>(Arrays.asList(MessagingApps.App.WHATSAPP, MessagingApps.App.TELEGRAM,
                MessagingApps.App.SMS, MessagingApps.App.SIGNAL));
        String synthText;
        Boolean synthTamil;
        boolean synthFails;
        final File clip = new File("jarvis_note_test.m4a");
        File sentFile;
        MessagingApps.App sentApp;
        Contact sentTo;
        final List<File> discarded = new ArrayList<>();
        int played;
        int cleared;

        @Override public List<MessagingApps.App> apps(Context context) { return apps; }

        @Override
        public void synth(Context context, String text, boolean tamil, JarvisVoice.Done done) {
            synthText = text;
            synthTamil = tamil;
            done.onDone(synthFails ? null : clip, synthFails ? 0 : 6);
        }

        @Override
        public void play(File file, Runnable after) {
            played++;
            after.run();
        }

        @Override
        public void send(Conversation c, MessagingApps.App app, Contact contact, File file) {
            sentApp = app;
            sentTo = contact;
            sentFile = file;
        }

        @Override public void discard(File file) { discarded.add(file); }
        @Override public void clearOld(Context context) { cleared++; }
    }

    @Before
    public void setUp() {
        env = new FakeEnv();
        VoiceNoteFlow.env = env;
        People.finder = new People.Finder() {
            @Override
            public void find(Context context, String spoken, Consumer<List<Contact>> done) {
                if (spoken.equals("amma")) done.accept(Collections.singletonList(amma));
                else if (spoken.equals("arun")) done.accept(Collections.singletonList(arun));
                else done.accept(new ArrayList<>());
            }

            @Override
            public List<String> aliases(Context context, String contactName) {
                return contactName.equals("Lakshmi Kumar") ? Collections.singletonList("amma") : new ArrayList<>();
            }
        };
        c = new FakeConversation(null);
    }

    @After
    public void tearDown() {
        VoiceNoteFlow.env = realEnv;
        People.finder = realFinder;
    }

    private void start(String command) {
        c.user(command); // sets original(), nothing is pending yet
        VoiceNoteFlow.start(c, VoiceNoteCommands.parse(command.toLowerCase()));
    }

    @Test
    public void birthdayNoteOnWhatsAppAfterTwoYeses() {
        start("send a birthday wish voice note to arun on whatsapp");
        assertEquals(1, env.cleared);
        assertTrue(c.last(), c.last().startsWith("Here's the voice note for Arun, in my voice: \"Happy birthday, Arun!"));
        assertTrue(c.last().contains("Shall I make it?"));
        assertTrue(c.user("yes"));
        assertTrue(env.synthText.startsWith("Happy birthday, Arun!"));
        assertFalse(env.synthTamil);
        assertNull("not sent before the second yes", env.sentFile);
        assertTrue(c.last(), c.last().startsWith("Ready: a 6-second voice note for Arun. Shall I send it on WhatsApp?"));
        assertTrue(c.user("play it"));
        assertEquals(1, env.played);
        assertTrue(c.last().startsWith("Ready:"));
        assertTrue(c.user("yes send it"));
        assertEquals(env.clip, env.sentFile);
        assertEquals(arun, env.sentTo);
        assertEquals(MessagingApps.App.WHATSAPP, env.sentApp);
    }

    @Test
    public void goodNightToAmmaOnTelegramInTamil() {
        start("send amma a good night voice message on telegram");
        assertTrue(c.last(), c.last().contains("Good night, Amma."));
        assertTrue(c.user("in tamil"));
        assertTrue(c.last(), c.last().contains("அம்மா"));
        assertTrue(c.user("yes"));
        assertTrue(env.synthTamil);
        assertTrue(c.user("yes"));
        assertEquals(MessagingApps.App.TELEGRAM, env.sentApp);
        assertEquals(amma, env.sentTo);
    }

    @Test
    public void whoseVoiceIsItIsAnsweredHonestly() {
        start("send amma a good night voice message on telegram");
        assertTrue(c.user("whose voice is it"));
        assertTrue(c.said.get(c.said.size() - 2), c.said.get(c.said.size() - 2).startsWith("It's my voice, Jarvis's"));
        assertTrue(c.user("yes"));
        assertTrue(c.user("is it my voice"));
        assertTrue(c.said.get(c.said.size() - 2).contains("It isn't your recorded voice"));
        assertTrue(c.last().startsWith("Ready:"));
    }

    @Test
    public void noAfterMakingDeletesTheClip() {
        start("send a birthday wish voice note to arun on whatsapp");
        assertTrue(c.user("yes"));
        assertTrue(c.user("no"));
        assertEquals(Collections.singletonList(env.clip), env.discarded);
        assertNull(env.sentFile);
        assertTrue(c.last().contains("I've deleted it"));
    }

    @Test
    public void ownWordsAndAppChoice() {
        start("send arun a voice note in your voice saying I'll be late tonight");
        assertTrue(c.last(), c.last().contains("\"I'll be late tonight.\""));
        assertTrue(c.user("yes"));
        assertTrue(c.user("yes"));
        assertTrue(c.last(), c.last().startsWith("Which app: WhatsApp or Telegram?"));
        assertNull(env.sentFile);
        assertTrue(c.user("telegram"));
        assertEquals(MessagingApps.App.TELEGRAM, env.sentApp);
    }

    @Test
    public void asksForWordsWhenThereIsNoOccasion() {
        start("send arun a voice message in your voice");
        assertEquals("What should the voice note to Arun say?", c.last());
        assertTrue(c.user("congrats on the new job, let's party"));
        assertTrue(c.last(), c.last().contains("\"Congrats on the new job, let's party.\""));
    }

    @Test
    public void aCommandSaidAsTheWordsAsksCommandOrReply() {
        // P2 (BUG-B14-1 for voice notes): "turn off call answering" is a feature's command, not the note.
        start("send arun a voice message in your voice");
        assertTrue(c.user("turn off call answering"));
        assertTrue(c.last(), c.last().startsWith("Did you mean the command \"turn off call answering\""));
        assertTrue(c.user("reply"));
        assertTrue(c.last(), c.last().contains("\"Turn off call answering.\""));
        assertNull(env.sentFile);
    }

    @Test
    public void notOnOtherApps() {
        start("send arun a birthday voice note on signal");
        assertTrue(c.last(), c.last().startsWith("I can send voice notes on WhatsApp or Telegram"));
    }

    @Test
    public void synthFailureIsExplained() {
        env.synthFails = true;
        start("send a birthday wish voice note to arun on whatsapp");
        assertTrue(c.user("yes"));
        assertTrue(c.last(), c.last().startsWith("Sorry, I couldn't make the voice note."));
    }

    @Test
    public void fromAWrittenWish() {
        com.example.voiceassistant.features.wishes.Target t =
                com.example.voiceassistant.features.wishes.Target.of(amma, Collections.singletonList("amma"), -1);
        VoiceNoteFlow.fromText(c, t, "Happy birthday, Amma!", false, MessagingApps.App.SMS);
        assertTrue(c.last(), c.last().contains("\"Happy birthday, Amma!\""));
        assertTrue(c.user("yes"));
        assertTrue(c.user("yes"));
        assertTrue("SMS can't carry it, so the app is asked", c.last().startsWith("Which app"));
    }

    @Test
    public void unrelatedReplyIsPassedOn() {
        start("send a birthday wish voice note to arun on whatsapp");
        assertFalse(c.user("what's the weather"));
        assertNull(env.synthText);
    }
}
