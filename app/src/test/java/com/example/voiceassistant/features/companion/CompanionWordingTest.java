package com.example.voiceassistant.features.companion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** What the companion says after "delete everything older than X"; P24: an age past the expiry names the expiry. */
public class CompanionWordingTest {

    @Test
    public void deletingInsideTheExpirySaysHowManyWent() {
        assertEquals("Deleted 3 messages older than a week. The rest stay.", CompanionFeature.olderResult(3, 7, 30, false));
        assertEquals("Deleted 1 message older than 10 days. The rest stay.", CompanionFeature.olderResult(1, 10, 30, false));
    }

    @Test
    public void nothingOldEnoughSaysSo() {
        assertEquals("I had no messages older than 2 weeks, so nothing was deleted.",
                CompanionFeature.olderResult(0, 14, 30, false));
    }

    @Test
    public void anAgeAtOrPastTheExpiryNamesTheExpiry() { // P24: the store already pruned them
        assertEquals("Saved messages expire after a month, so nothing older than 2 months is kept. Nothing was deleted.",
                CompanionFeature.olderResult(0, 60, 30, false));
        assertEquals("Saved messages expire after a month, so nothing older than a month is kept. Nothing was deleted.",
                CompanionFeature.olderResult(0, 30, 30, false));
    }

    @Test
    public void anOwnerChosenWindowIsTheOneNamed() { // "keep my messages for two weeks", then "older than a month"
        assertEquals("Saved messages expire after 2 weeks, so nothing older than a month is kept. Nothing was deleted.",
                CompanionFeature.olderResult(0, 30, 14, false));
        assertTrue(CompanionFeature.olderResult(0, 60, 30, true).contains("ஒரு மாதம்"));
        assertTrue(CompanionFeature.olderResult(0, 60, 30, true).contains("2 மாதங்கள்"));
    }

    @Test
    public void tamilAgeWordsUseSingularAndPluralForms() { // P26
        assertEquals("ஒரு வாரம்", CompanionFeature.ageWords(7, true));
        assertEquals("ஒரு மாதம்", CompanionFeature.ageWords(30, true));
        assertEquals("ஒரு வருடம்", CompanionFeature.ageWords(365, true));
        assertEquals("2 வாரங்கள்", CompanionFeature.ageWords(14, true));
        assertEquals("2 மாதங்கள்", CompanionFeature.ageWords(60, true));
        assertEquals("2 வருடங்கள்", CompanionFeature.ageWords(730, true));
        assertEquals("10 நாள்", CompanionFeature.ageWords(10, true));
    }

    @Test
    public void statusLineStatesRetentionDaysInEnglishAndTamil() { // P26
        assertEquals("Companion mode is on. I've saved 5 messages from the last 30 days.",
                CompanionFeature.statusLine(true, true, 5, 30, false));
        assertEquals("Companion mode is off. I've saved 2 messages from the last 1 day. I'm not saving new ones right now.",
                CompanionFeature.statusLine(false, false, 2, 1, false));
        assertEquals("கம்பானியன் மோட் ஆன். கடந்த 30 நாட்களில் 5 செய்திகள் சேமிக்கப்பட்டுள்ளன.",
                CompanionFeature.statusLine(true, true, 5, 30, true));
        assertEquals("கம்பானியன் மோட் ஆஃப். கடந்த 1 நாளில் 1 செய்தி சேமிக்கப்பட்டுள்ளது. புதியவற்றைச் சேமிப்பதில்லை.",
                CompanionFeature.statusLine(false, false, 1, 1, true));
    }
}
