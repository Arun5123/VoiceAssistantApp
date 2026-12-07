package com.example.voiceassistant.features.profile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.LocalDate;

import org.junit.Test;

/** Spoken profile values -> stored values, validation and read-back. Pure JVM. */
public class ProfileValuesTest {

    @Test
    public void mobileNumbersAreValidatedAndGrouped() {
        assertEquals("98765 43210", ProfileValues.mobile("98765 43210"));
        assertEquals("98765 43210", ProfileValues.mobile("9876543210"));
        assertEquals("98765 43210", ProfileValues.mobile("+91 98765-43210"));
        assertEquals("98765 43210", ProfileValues.mobile("91 98765 43210"));
        assertEquals("98765 43210", ProfileValues.mobile("0 98765 43210"));
        assertEquals("98765 43210", ProfileValues.mobile("nine eight seven six five four three two one zero"));
        assertEquals("99887 76655", ProfileValues.mobile("double nine double eight double seven double six double five"));
        assertNull(ProfileValues.mobile("9876 5432"));
        assertNull(ProfileValues.mobile("12345 67890")); // Indian mobiles start with 6-9
        assertNull(ProfileValues.mobile("98765 432109"));
        assertNull(ProfileValues.mobile("ringing"));
        assertEquals("only 8 digits", ProfileValues.mobileProblem("9876 5432"));
        assertEquals("a number starting with 1", ProfileValues.mobileProblem("12345 67890"));
    }

    @Test
    public void simNumbersAreNormalised() {
        assertEquals("98765 43210", ProfileValues.simNumber("+919876543210"));
        assertNull(ProfileValues.simNumber(""));
        assertNull(ProfileValues.simNumber(null));
    }

    @Test
    public void emailsAreAssembledFromSpeech() {
        assertEquals("arun@gmail.com", ProfileValues.email("arun@gmail.com"));
        assertEquals("arun@gmail.com", ProfileValues.email("arun at gmail.com"));
        assertEquals("arun@gmail.com", ProfileValues.email("arun at gmail dot com"));
        assertEquals("arun@gmail.com", ProfileValues.email("Arun at the rate gmail dot com"));
        assertEquals("arun.kumar_12@yahoo.co.in", ProfileValues.email("arun dot kumar underscore 12 at yahoo dot co dot in"));
        assertEquals("arunkumar@gmail.com", ProfileValues.email("arun kumar at gmail.com"));
        assertEquals("arun@gmail.com", ProfileValues.email("arun@gmail com"));
        assertNull(ProfileValues.email("arun gmail"));
        assertNull(ProfileValues.email("at gmail.com"));
        assertEquals("arun dot k at gmail dot com", ProfileValues.spokenEmail("arun.k@gmail.com"));
    }

    @Test
    public void bloodGroupsAreRecognised() {
        assertEquals("O+", ProfileValues.bloodGroup("o positive"));
        assertEquals("O+", ProfileValues.bloodGroup("O +ve"));
        assertEquals("O+", ProfileValues.bloodGroup("zero positive"));
        assertEquals("AB-", ProfileValues.bloodGroup("ab negative"));
        assertEquals("AB-", ProfileValues.bloodGroup("a b minus"));
        assertEquals("B+", ProfileValues.bloodGroup("b plus"));
        assertEquals("A1B+", ProfileValues.bloodGroup("a1b positive"));
        assertEquals("O" + ProfileValues.SIGN_MISSING, ProfileValues.bloodGroup("o"));
        assertEquals("Bombay (hh)", ProfileValues.bloodGroup("bombay blood group"));
        assertNull(ProfileValues.bloodGroup("c positive"));
        assertNull(ProfileValues.bloodGroup("very good"));
        assertEquals("O positive", ProfileValues.spokenBloodGroup("O+"));
        assertEquals("AB negative", ProfileValues.spokenBloodGroup("AB-"));
    }

    @Test
    public void birthdaysAreParsedDayFirst() {
        assertEquals("5 March", ProfileValues.birthday("5 march", 2026));
        assertEquals("5 March", ProfileValues.birthday("5th of march", 2026));
        assertEquals("5 March", ProfileValues.birthday("march 5th", 2026));
        assertEquals("5 March", ProfileValues.birthday("fifth of march", 2026));
        assertEquals("21 June", ProfileValues.birthday("twenty first june", 2026));
        assertEquals("5 March 1990", ProfileValues.birthday("march 5 1990", 2026));
        assertEquals("5 March 1990", ProfileValues.birthday("05/03/1990", 2026));
        assertEquals("5 March 1990", ProfileValues.birthday("5-3-90", 2026));
        assertEquals("29 February", ProfileValues.birthday("29 feb", 2026));
        assertNull(ProfileValues.birthday("31 april", 2026));
        assertNull(ProfileValues.birthday("29 february 1991", 2026));
        assertNull(ProfileValues.birthday("5 march 2030", 2026));
        assertNull(ProfileValues.birthday("next week", 2026));
    }

    @Test
    public void birthdayCountdownAndAge() {
        LocalDate today = LocalDate.of(2026, 11, 6);
        assertEquals(0, ProfileValues.daysToBirthday("6 November", today));
        assertEquals(1, ProfileValues.daysToBirthday("7 November 1990", today));
        assertEquals(364, ProfileValues.daysToBirthday("5 November", today));
        assertEquals(36, ProfileValues.turning("7 November 1990", today));
        assertEquals(-1, ProfileValues.turning("7 November", today));
        // 29 February is celebrated on 28 February in other years.
        assertEquals(114, ProfileValues.daysToBirthday("29 February", today));
    }

    @Test
    public void addressesAreTidied() {
        assertEquals("12 Gandhi Street Anna Nagar Chennai 600040",
                ProfileValues.address("12 gandhi street anna nagar chennai 600040"));
        assertEquals("12, Gandhi Street, Anna Nagar", ProfileValues.address("12, Gandhi Street, Anna Nagar"));
        assertNull(ProfileValues.address("home"));
    }

    @Test
    public void signaturesGetAClosingAndLines() {
        assertEquals("Best regards,\nArun Kumar", ProfileValues.signature("best regards arun kumar"));
        assertEquals("Thanks and regards,\nArun Kumar\nSoftware Engineer",
                ProfileValues.signature("thanks and regards arun kumar new line software engineer"));
        assertEquals("Best regards,\nArun", ProfileValues.signature("arun"));
        assertEquals("Cheers,\nArun", ProfileValues.signature("Cheers, Arun"));
        assertNull(ProfileValues.signature("  "));
        assertEquals("Best regards, Arun Kumar", ProfileValues.spokenSignature("Best regards,\nArun Kumar"));
    }

    @Test
    public void originalCasingIsRecovered() {
        assertEquals("12, Gandhi St., Anna Nagar",
                ProfileValues.fromOriginal("My address is 12, Gandhi St., Anna Nagar", "12 gandhi st anna nagar"));
        assertEquals("unknown words", ProfileValues.fromOriginal("something else", "unknown words"));
        assertTrue(ProfileValues.isAllLower("abc 12"));
    }
}
