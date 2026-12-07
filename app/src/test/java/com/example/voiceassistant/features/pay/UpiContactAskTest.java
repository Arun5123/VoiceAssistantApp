package com.example.voiceassistant.features.pay;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.example.voiceassistant.assist.FakeConversation;
import com.example.voiceassistant.features.comms.ContactPicker;
import com.example.voiceassistant.models.Contact;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** A11 at the payment path: two Ravis are asked apart before a UPI ID is used or a payment is confirmed. */
@RunWith(RobolectricTestRunner.class)
public class UpiContactAskTest {

    private final UpiPayFeature feature = new UpiPayFeature();
    private ContactPicker.Lookup saved;

    private final Contact raviKumar = new Contact("1", "Ravi Kumar", "9876543210");
    private final Contact raviS = new Contact("2", "Ravi S", "9123456780");

    @Before
    public void setUp() {
        saved = UpiPayFeature.contactLookup;
        Context app = RuntimeEnvironment.getApplication();
        app.getSharedPreferences("feature_pay", Context.MODE_PRIVATE).edit()
                .putString("vpa_ravi kumar", "ravi@okaxis")
                .putString("vpa_ravi s", "ravis@ybl")
                .commit();
        app.getSharedPreferences("feature_contact_picker", Context.MODE_PRIVATE).edit().clear().commit();
    }

    @After
    public void tearDown() {
        UpiPayFeature.contactLookup = saved;
    }

    @Test
    public void twoRavisAskOnceThenPayTheAnsweredOne() {
        UpiPayFeature.contactLookup = (ctx, name, done) -> done.accept(Arrays.asList(raviKumar, raviS));
        FakeConversation c = new FakeConversation(RuntimeEnvironment.getApplication());

        feature.handle(c, "pay Ravi 200");
        assertTrue("a question was asked: " + c.said, c.waiting());
        assertTrue(c.last(), c.last().startsWith("Which Ravi?"));
        assertTrue("the hint names the number: " + c.last(), c.last().contains("3 2 1 0"));

        assertTrue(c.user("Ravi Kumar"));
        assertTrue(c.last(), c.last().contains("Ravi Kumar") && c.last().contains("ravi@okaxis"));

        assertTrue(c.user("yes"));
        assertTrue(c.last(), c.last().contains("Enter your PIN"));
    }

    @Test
    public void eitherSendsNothing() {
        UpiPayFeature.contactLookup = (ctx, name, done) -> done.accept(Arrays.asList(raviKumar, raviS));
        FakeConversation c = new FakeConversation(RuntimeEnvironment.getApplication());

        feature.handle(c, "pay Ravi 200");
        assertTrue(c.user("either"));
        assertTrue(c.last(), c.last().contains("haven't sent money"));
        assertFalse(c.waiting());
    }

    @Test
    public void oneMatchPaysStraightAway() {
        UpiPayFeature.contactLookup = (ctx, name, done) -> done.accept(Collections.singletonList(raviKumar));
        FakeConversation c = new FakeConversation(RuntimeEnvironment.getApplication());

        feature.handle(c, "pay Ravi 200");
        assertFalse("no which-one question for a single match", c.last().startsWith("Which Ravi?"));
        assertTrue(c.last(), c.last().contains("Ravi Kumar") && c.last().contains("ravi@okaxis"));
    }

    @Test
    public void noContactsKeepsTheOldPayPath() {
        UpiPayFeature.contactLookup = (ctx, name, done) -> done.accept(Collections.<Contact>emptyList());
        FakeConversation c = new FakeConversation(RuntimeEnvironment.getApplication());

        feature.handle(c, "pay Ravi 200");
        assertFalse(c.last().startsWith("Which Ravi?"));
        assertTrue(c.last(), c.last().contains("UPI ID"));
    }
}
