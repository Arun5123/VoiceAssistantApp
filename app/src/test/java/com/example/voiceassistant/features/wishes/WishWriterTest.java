package com.example.voiceassistant.features.wishes;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.models.Contact;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class WishWriterTest {

    @Test
    public void relations() {
        assertEquals(Relation.MOTHER, Relation.of("Amma"));
        assertEquals(Relation.SPOUSE, Relation.of("my wife"));
        assertEquals(Relation.NONE, Relation.of("chinnu"));
        assertEquals(Relation.MOTHER, Relation.best(Arrays.asList("chinnu", "friend", "amma")));
        assertEquals("Amma", Relation.address(Arrays.asList("my wife", "amma"), "Lakshmi", false));
        assertEquals("அம்மா", Relation.address(Collections.singletonList("amma"), "Lakshmi", true));
        assertEquals("Priya", Relation.address(Collections.singletonList("my wife"), "Priya", false));
    }

    @Test
    public void targetUsesNickname() {
        Target t = Target.of(new Contact("1", "Lakshmi Kumar", "98765"), Collections.singletonList("amma"), 60);
        assertEquals("Amma", t.address);
        assertEquals("அம்மா", t.addressTamil);
        assertEquals(Relation.MOTHER, t.relation);
        assertEquals(Relation.Tone.ELDER, t.recipient(false).tone);
    }

    @Test
    public void draftsArePersonalAndWarm() {
        for (Relation.Tone tone : Relation.Tone.values()) {
            for (Occasion o : Occasion.values()) {
                for (boolean tamil : new boolean[]{false, true}) {
                    List<String> d = WishWriter.drafts(o, new WishWriter.Recipient("Ravi", tone, -1), tamil);
                    assertFalse(o + " " + tone, d.isEmpty());
                    for (String s : d) {
                        assertTrue(o + " " + tone + ": " + s, s.contains("Ravi"));
                        assertFalse(s, s.toLowerCase().contains("sir"));
                    }
                }
            }
        }
    }

    @Test
    public void agesAndYears() {
        String friend = WishWriter.drafts(Occasion.BIRTHDAY, new WishWriter.Recipient("Ravi", Relation.Tone.FRIEND, 25), false).get(0);
        assertTrue(friend, friend.startsWith("Happy 25th birthday, Ravi!"));
        String mother = WishWriter.drafts(Occasion.BIRTHDAY, new WishWriter.Recipient("Amma", Relation.Tone.ELDER, 60), false).get(0);
        assertTrue(mother, mother.startsWith("Happy birthday, Amma!"));
        String anniv = WishWriter.drafts(Occasion.ANNIVERSARY, new WishWriter.Recipient("Priya", Relation.Tone.SPOUSE, 3), false).get(0);
        assertTrue(anniv, anniv.startsWith("Happy 3rd anniversary, Priya!"));
        assertEquals("11th", WishWriter.ordinal(11));
        assertEquals("22nd", WishWriter.ordinal(22));
        assertEquals("101st", WishWriter.ordinal(101));
    }

    @Test
    public void occasions() {
        assertEquals(Occasion.GOOD_NIGHT, Occasion.in("send amma a good-night voice message"));
        assertEquals(Occasion.BIRTHDAY, Occasion.in("a bday wish"));
        assertEquals(Occasion.ANNIVERSARY, Occasion.in("our wedding day"));
        assertNull(Occasion.in("send a voice note"));
    }

    @Test
    public void aiTextIsCleanedOrRejected() {
        assertEquals("Happy birthday, Amma! Love you lots.",
                WishWriter.cleanAi("Sure, here's a message:\n\"Happy birthday, Amma! Love you lots.\"", "Amma"));
        assertNull(WishWriter.cleanAi("Happy birthday! Have a great day.", "Amma")); // generic, no name
        assertNull(WishWriter.cleanAi("Hi", "Amma"));
        assertNull(WishWriter.cleanAi(null, "Amma"));
        assertTrue(WishWriter.aiPrompt(Occasion.BIRTHDAY, new WishWriter.Recipient("Amma", Relation.Tone.ELDER, -1), Relation.MOTHER)
                .contains("my mother"));
    }
}
