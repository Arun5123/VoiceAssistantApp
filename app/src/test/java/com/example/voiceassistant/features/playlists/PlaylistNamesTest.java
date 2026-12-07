package com.example.voiceassistant.features.playlists;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class PlaylistNamesTest {

    private static final List<String> NAMES = Arrays.asList("Workout", "Car", "Love Songs", "Morning Mix");

    @Test
    public void spacingAndCaseDoNotMatter() {
        assertEquals("Workout", PlaylistNames.find("work out", NAMES));
        assertEquals("Workout", PlaylistNames.find("WORKOUT", NAMES));
        assertEquals("Morning Mix", PlaylistNames.find("morningmix", NAMES));
    }

    @Test
    public void fillerWordsAndPluralsAreTakenOff() {
        assertEquals("Car", PlaylistNames.find("my car songs", NAMES));
        assertEquals("Car", PlaylistNames.find("the car group", NAMES));
        assertEquals("Workout", PlaylistNames.find("my workout playlist", NAMES));
        assertEquals("Workout", PlaylistNames.find("workouts", NAMES));
        assertEquals("Love Songs", PlaylistNames.find("love songs", NAMES));
    }

    @Test
    public void smallSlipsAreForgiven() {
        assertEquals("Workout", PlaylistNames.find("workot", NAMES));
        assertEquals("Morning Mix", PlaylistNames.find("mornnig mix", NAMES));
    }

    @Test
    public void tooShortSlipsAreNotGuessed() {
        assertNull(PlaylistNames.find("cat", NAMES));
    }

    @Test
    public void articlesAndSongWordsAreNotTakenOff() {
        List<String> happy = Collections.singletonList("Happy");
        assertNull(PlaylistNames.find("a happy song", happy));
        assertNull(PlaylistNames.find("happy song", happy));
        assertEquals("Happy", PlaylistNames.find("happy", happy));
    }

    @Test
    public void emptyOrMissingIsNull() {
        assertNull(PlaylistNames.find("", NAMES));
        assertNull(PlaylistNames.find("my songs", NAMES));
        assertNull(PlaylistNames.find("workout", Collections.<String>emptyList()));
        assertNull(PlaylistNames.find(null, NAMES));
    }

    @Test
    public void twoCloseNamesGiveNoGuess() {
        List<String> close = Arrays.asList("Kadal", "Kadel");
        assertNull(PlaylistNames.find("kadil", close));
    }

    @Test
    public void sameNameRuleIgnoresCaseSpacingAndPlural() {
        assertTrue(PlaylistNames.same("Work out", "workouts"));
        assertFalse(PlaylistNames.same("Workout", "Car"));
        assertFalse(PlaylistNames.same("", ""));
    }

    @Test
    public void tamilNameKeepsItsVowelSigns() {
        String name = "குழு";
        assertEquals(name, PlaylistNames.find(name, Collections.singletonList(name)));
        assertTrue(PlaylistNames.compact(name).length() >= 4);
    }

    @Test
    public void editDistance() {
        assertEquals(0, PlaylistNames.distance("car", "car"));
        assertEquals(1, PlaylistNames.distance("car", "cat"));
        assertEquals(3, PlaylistNames.distance("kitten", "sitting"));
    }

    @org.junit.Test
    public void displayCapitalisesSpokenNamesOnly() {
        org.junit.Assert.assertEquals("Jarvis Test", PlaylistNames.display("jarvis  test"));
        org.junit.Assert.assertEquals("DJ Mix", PlaylistNames.display("DJ Mix"));
        org.junit.Assert.assertEquals("", PlaylistNames.display(null));
    }
}
