package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.models.Contact;

import org.junit.Test;

import java.util.Locale;

public class ContactMatchingTest {
    private static float score(String spoken, String contactName) {
        String cleaned = ContactHelper.cleanContactName(spoken);
        return ContactHelper.score(cleaned.toLowerCase(Locale.ROOT),
                TamilTransliterator.phoneticKey(cleaned), contactName);
    }

    @Test
    public void transliteratesTamil() {
        assertEquals("raajaa", TamilTransliterator.toLatin("ராஜா"));
        assertEquals("kaarththik", TamilTransliterator.toLatin("கார்த்திக்"));
    }

    @Test
    public void tamilNamesMatchEnglishContacts() {
        assertTrue(score("ராஜா", "Raja") >= 0.95f);
        assertTrue(score("கார்த்திக்", "Karthik") >= 0.95f);
        assertTrue(score("சிவா", "Shiva") >= 0.95f);
        assertTrue(score("முருகன்", "Murugan") >= 0.95f);
        assertTrue(score("பிரியா", "Priya") >= 0.65f);
    }

    @Test
    public void stripsTamilCaseSuffixes() {
        assertEquals("ரவி", ContactHelper.cleanContactName("ரவியை"));
        assertEquals("ரவி", ContactHelper.cleanContactName("ரவிக்கு"));
        assertEquals("முருகன்", ContactHelper.cleanContactName("முருகனுக்கு"));
        assertEquals("முருகன்", ContactHelper.cleanContactName("முருகனை"));
    }

    @Test
    public void firstNameMatchesFullContactName() {
        assertTrue(score("ravi", "Ravi Kumar") >= 0.9f);
        assertTrue(score("ravi kumar", "Ravi Kumar") > score("ravi", "Ravi Kumar"));
    }

    @Test
    public void twoContactsWithTheSameNameAreAmbiguous() {
        java.util.List<Contact> twoRavis = java.util.Arrays.asList(
                new Contact("1", "Ravi", "9876543210"), new Contact("2", "Ravi", "9123456780"));
        assertTrue(ContactHelper.isAmbiguous(null, "Ravi", twoRavis));
        java.util.List<Contact> different = java.util.Arrays.asList(
                new Contact("1", "Ravi Kumar", "9876543210"), new Contact("2", "Lakshmi", "9123456780"));
        assertTrue(!ContactHelper.isAmbiguous(null, "Ravi", different));
    }

    @Test
    public void unrelatedNamesScoreLow() {
        assertTrue(score("ravi", "Lakshmi") < 0.5f);
    }
}
