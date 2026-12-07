package com.example.voiceassistant.features.comms;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.models.Contact;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** A11: one match acts, two matching names ask once with a hint, a unique full name never asks. */
public class ContactPickerTest {

    private static Contact c(String id, String name, String number) {
        return new Contact(id, name, number);
    }

    private final Contact raviKumar = c("1", "Ravi Kumar", "9876543210");
    private final Contact raviS = c("2", "Ravi S", "9123456780");

    @Test
    public void twoRavisAskWithTheLastFourDigits() {
        ContactPicker.Decision d = ContactPicker.decide("Ravi", Arrays.asList(raviKumar, raviS));
        assertNull(d.one);
        assertTrue(d.asks());
        assertEquals(2, d.options.size());
        String q = ContactPicker.question("Ravi", d.options, false);
        assertTrue(q, q.startsWith("Which Ravi?"));
        assertTrue(q, q.contains("3 2 1 0") && q.contains("6 7 8 0"));
    }

    @Test
    public void twoContactsSavedUnderTheSameNameBothCarryAHint() {
        Contact other = c("3", "Ravi", "9000011111");
        ContactPicker.Decision d = ContactPicker.decide("Ravi", Arrays.asList(c("4", "Ravi", "9876543210"), other));
        assertNull(d.one);
        assertEquals(2, d.options.size());
        String q = ContactPicker.question("Ravi", d.options, false);
        assertTrue(q, q.contains("Ravi (") && q.contains("3 2 1 0"));
        assertFalse("a bare Ravi or Ravi question is useless: " + q, q.matches("Which Ravi\\? Ravi or Ravi\\?"));
    }

    @Test
    public void aUniqueFullNameNeverAsks() {
        ContactPicker.Decision d = ContactPicker.decide("Ravi Kumar", Arrays.asList(raviKumar, raviS));
        assertSame(raviKumar, d.one);
        assertTrue(d.options.isEmpty());
    }

    @Test
    public void oneMatchNeverAsks() {
        ContactPicker.Decision d = ContactPicker.decide("Ravi", Collections.singletonList(raviKumar));
        assertSame(raviKumar, d.one);
        assertNull(ContactPicker.decide("Nobody", Collections.emptyList()).one);
    }

    @Test
    public void aRememberedAnswerIsUsedWithoutAskingAgain() {
        ContactPicker.Decision d = ContactPicker.decide("Ravi", Arrays.asList(raviKumar, raviS), "9123456780");
        assertSame(raviS, d.one);
        // A remembered number that no longer matches falls back to asking.
        assertNull(ContactPicker.decide("Ravi", Arrays.asList(raviKumar, raviS), "9000000000").one);
    }

    @Test
    public void theAnswerPicksTheRightRavi() {
        List<Contact> options = Arrays.asList(raviKumar, raviS);
        assertSame(raviS, ContactPicker.pick("the second one", options));
        assertSame(raviKumar, ContactPicker.pick("Ravi Kumar", options));
        assertSame(raviS, ContactPicker.pick("the one ending 6780", options));
        assertSame(raviKumar, ContactPicker.pick("last one", Arrays.asList(raviS, raviKumar)));
        assertNull(ContactPicker.pick("maybe", options));
    }

    @Test
    public void eitherIsNotAChoice() {
        assertTrue(ContactPicker.either("either"));
        assertTrue(ContactPicker.either("any of them"));
        assertFalse(ContactPicker.either("the second one"));
        assertNull(ContactPicker.pick("either", Arrays.asList(raviKumar, raviS)));
    }

    @Test
    public void tamilQuestionNamesTheHint() {
        ContactPicker.Decision d = ContactPicker.decide("Ravi", Arrays.asList(raviKumar, raviS));
        String q = ContactPicker.question("Ravi", d.options, true);
        assertTrue(q, q.startsWith("எந்த Ravi?"));
        assertTrue(q, q.contains(" அல்லது "));
        assertTrue(q, q.contains("3 2 1 0"));
    }
}
