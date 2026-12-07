package com.example.voiceassistant.features.profile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Application;

import com.example.voiceassistant.assist.FakeConversation;
import com.example.voiceassistant.assist.SmallTalk;
import com.example.voiceassistant.utils.ConfigManager;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/**
 * Profile conversations turn by turn (Robolectric: needs the app's preferences). Nothing is sent;
 * no location permission is granted, so "who am I" answers without a fix.
 */
@RunWith(RobolectricTestRunner.class)
public class ProfileFlowRobolectricTest {
    private Application app;
    private FakeConversation c;
    private final ProfileFeature feature = new ProfileFeature();

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        c = new FakeConversation(app);
        ConfigManager.setOwnerName(app, "Priya");
        for (String key : ProfileText.FIELDS) OwnerProfile.set(app, key, "");
        OwnerProfile.set(app, OwnerProfile.SIGNATURE, "");
    }

    private void say(String command) {
        assertTrue(command, feature.matches(command));
        feature.handle(c, command);
    }

    @Test
    public void mobileIsConfirmedThenSaved() {
        say("my mobile number is 9876543210");
        assertEquals("Shall I save 98765 43210 as your mobile number?", c.last());
        assertTrue(c.user("yes"));
        assertEquals("Saved. Your mobile number is 98765 43210.", c.last());
        assertEquals("98765 43210", OwnerProfile.mobile(app));
        say("what's my number");
        assertEquals("Your mobile number is 98765 43210.", c.last());
    }

    @Test
    public void aCorrectionIsConfirmedAgainAndNoSavesNothing() {
        say("my number is 98765 43210");
        assertTrue(c.user("no it's 91234 56789"));
        assertEquals("Shall I save 91234 56789 as your mobile number?", c.last());
        assertTrue(c.user("no"));
        assertEquals("Okay, I haven't saved it.", c.last());
        assertEquals("", OwnerProfile.mobile(app));
    }

    @Test
    public void anInvalidNumberIsExplainedAndAskedAgain() {
        say("my number is 9876 5432");
        assertTrue(c.last(), c.last().startsWith("Hmm, I heard 98765 432, that's only 8 digits."));
        assertTrue(c.last(), c.last().endsWith("What's your mobile number?"));
        assertTrue(c.user("98765 43210"));
        assertEquals("Shall I save 98765 43210 as your mobile number?", c.last());
    }

    @Test
    public void bloodGroupAsksForTheSign() {
        say("my blood group is o");
        assertEquals("Is that O positive or O negative?", c.last());
        assertTrue(c.user("negative"));
        assertEquals("Shall I save O negative as your blood group?", c.last());
        assertTrue(c.user("yes"));
        assertEquals("O-", OwnerProfile.get(app, OwnerProfile.BLOOD_GROUP));
    }

    @Test
    public void signatureIsUsedForEmails() {
        say("set my email signature to thanks and regards arun kumar");
        assertEquals("Shall I save Thanks and regards, Arun Kumar as your email signature?", c.last());
        assertTrue(c.user("yes"));
        assertEquals("Thanks and regards,\nArun Kumar", OwnerProfile.signature(app));
        say("forget my email signature");
        assertTrue(c.user("yes"));
        assertTrue(c.last(), c.last().startsWith("Done. I'll go back to signing your emails with: Best regards, Priya"));
    }

    @Test
    public void forgetAsksFirst() {
        OwnerProfile.set(app, OwnerProfile.ADDRESS, "12 Gandhi Street, Anna Nagar");
        say("forget my address");
        assertEquals("Shall I forget your home address, 12 Gandhi Street, Anna Nagar?", c.last());
        assertTrue(c.user("no"));
        assertEquals("12 Gandhi Street, Anna Nagar", OwnerProfile.get(app, OwnerProfile.ADDRESS));
        say("forget my blood group");
        assertEquals("I don't have your blood group saved, so there's nothing to forget.", c.last());
    }

    @Test
    public void whoAmIGivesNameNumberAndExplainsLocation() {
        OwnerProfile.set(app, OwnerProfile.MOBILE, "98765 43210");
        assertTrue(SmallTalk.handle(c, "who am i", cmd -> {}));
        assertTrue(c.last(), c.last().startsWith("You're Priya! Your mobile number is 98765 43210."));
        assertTrue(c.last(), c.last().endsWith("Shall I open Jarvis's app settings so you can allow Location?"));
        assertTrue(c.user("no"));
        assertEquals("Alright.", c.last());
        assertFalse(c.waiting());
        // "Who are you" is unchanged.
        assertTrue(SmallTalk.handle(c, "who are you", cmd -> {}));
        assertTrue(c.last(), c.last().startsWith("Hi, I am Jarvis, the AI assistant created by Arun."));
    }
}
