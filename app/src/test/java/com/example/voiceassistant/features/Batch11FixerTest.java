package com.example.voiceassistant.features;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.easy.EasyStore;
import com.example.voiceassistant.features.friend.Phone;
import com.example.voiceassistant.features.persona.Persona;

import org.junit.After;
import org.junit.Test;

/** QA round 3 fixes (BUG-11, 16, 17, 18 and the wording nits), through the real registry on an in-memory phone. */
public class Batch11FixerTest {
    @After
    public void clean() {
        EasyStore.setSimpleCacheForTest(false);
    }

    private static void has(String what, String text, String... any) {
        String t = text.toLowerCase();
        for (String a : any) if (t.contains(a.toLowerCase())) return;
        throw new AssertionError(what + ": got <" + text + ">");
    }

    // ---------------------------------------------------------------- BUG-17

    private static boolean simpleEverywhere(Phone p, boolean expected) {
        boolean persona = Persona.has(p.ctx, Persona.SIMPLE), easy = EasyStore.isSimple(p.ctx), mask = (Persona.mask(p.ctx) & Persona.SIMPLE) != 0;
        return persona == expected && easy == expected && mask == expected;
    }

    @Test
    public void simpleModeCanBeRemovedByAnyOfTheOffPhrases() {
        for (String off : new String[]{"stop speaking simply", "turn off simple mode", "I don't need simple mode anymore", "I'm not using simple mode anymore",
                "I'm not simple anymore"}) {
            Phone p = new Phone();
            p.say("keep it simple");
            assertTrue("keep it simple sets both", simpleEverywhere(p, true));
            p.say("no");
            assertTrue(simpleEverywhere(p, true));
            has("set up as", p.say("what am I set up as"), "simple mode");
            p.say(off);
            assertTrue("<" + off + "> must clear both: easy=" + EasyStore.isSimple(p.ctx) + " mask=" + Persona.mask(p.ctx), simpleEverywhere(p, false));
            has("set up as after " + off, p.say("what am I set up as"), "nothing is chosen");
            assertTrue(off + " was claimed: " + p.unclaimed, p.unclaimed.isEmpty());
        }
    }

    @Test
    public void speakSimplyAndKeepItSimpleStayInSync() {
        Phone p = new Phone();
        p.say("speak simply");
        p.say("yes");
        assertTrue(simpleEverywhere(p, true));
        p.say("stop speaking simply");
        assertTrue(simpleEverywhere(p, false));
        p.say("keep it simple");
        p.say("no");
        assertTrue(simpleEverywhere(p, true));
        p.say("turn off simple mode");
        assertTrue(simpleEverywhere(p, false));
    }

    // ---------------------------------------------------------------- BUG-18 and wording

    @Test
    public void priceNotesMileageAndFuelPriceCanBeForgotten() {
        Phone p = new Phone();
        p.say("note the price of rice 62 rupees a kilo at nilgiris");
        p.say("note the price of sugar 45 rupees a kilo");
        has("forget rice", p.say("forget the price of rice"), "forgotten");
        has("rice gone", p.say("what was the price of rice last time"), "no price saved");
        has("sugar stays", p.say("what was the price of sugar last time"), "sugar");
        p.say("note the price of rice 62 rupees a kilo");
        has("delete form", p.say("delete the rice price"), "forgotten");
        has("rice gone again", p.say("what was the price of rice last time"), "no price saved");
        has("nothing to forget", p.say("forget the price of wheat"), "no price saved");

        p.say("my bike mileage is 45");
        p.say("petrol price is 105");
        has("fuel works", p.say("how much petrol for 90 km"), "litres");
        has("mileage", p.say("forget my bike mileage"), "forgotten");
        has("mileage gone", p.say("how much petrol for 90 km"), "mileage first");
        has("again", p.say("forget my bike mileage"), "no mileage");
        has("petrol price", p.say("forget the petrol price"), "forgotten");
        has("price gone", p.say("my bike mileage is 45"), "45");
        has("price gone", p.say("how much petrol for 90 km"), "fuel price first");

        p.say("note the price of rice 62 rupees a kilo");
        p.say("note the price of oil 150 rupees a litre");
        has("asks first", p.say("forget all my price notes"), "delete all");
        assertTrue(p.conv.waiting());
        has("no keeps", p.say("no"), "keep");
        has("still there", p.say("what was the price of oil last time"), "oil");
        p.say("forget all my price notes");
        has("yes clears", p.say("yes"), "gone");
        has("empty", p.say("what was the price of oil last time"), "no price saved");
        assertTrue(p.unclaimed.isEmpty());
    }

    @Test
    public void priceAnswerDoesNotSayLastTimeToday() {
        Phone p = new Phone();
        p.say("note the price of rice 62 rupees a kilo");
        String r = p.say("what did I pay for rice last time");
        assertFalse(r, r.toLowerCase().contains("last time, today"));
        has("price", r, "62");
    }

    // ---------------------------------------------------------------- BUG-11

    @Test
    public void myTasksPhrasesAreAnsweredNotSearched() {
        for (String s : new String[]{"my tasks", "what are my tasks", "show my tasks", "task list", "what's on my task list", "list my tasks"}) {
            Phone p = new Phone();
            String r = p.say(s);
            assertTrue("<" + s + "> must be claimed: " + p.unclaimed, p.unclaimed.isEmpty());
            assertFalse(s + " -> " + r, r.toLowerCase().contains("google") || r.toLowerCase().contains("couldn't find"));
        }
        Phone p = new Phone();
        p.say("add a high priority task to review the PR");
        has("listed", p.say("what are my tasks"), "review");
        // the to-do and shopping list phrases stay with lists
        for (String lists : new String[]{"what's on my to do list", "what's on my shopping list", "add milk to my shopping list", "read my to-do list"}) {
            String owner = "-";
            for (Feature f : FeatureRegistry.all()) {
                if (f.matches(lists)) {
                    owner = f.getClass().getSimpleName();
                    break;
                }
            }
            assertEquals(lists, "ListsFeature", owner);
        }
    }

    // ---------------------------------------------------------------- BUG-16

    @Test
    public void unknownAreaNamesTheWholePhrase() {
        Phone p = new Phone();
        String r = p.say("what can you do for my boss");
        assertFalse(r, r.contains("list for my."));
        assertTrue(r, r.contains("my boss") || r.contains("for that"));
        r = p.say("what can you do with cooking");
        assertTrue(r, r.contains("cooking") || r.contains("for that"));
    }

    // ---------------------------------------------------------------- wording

    @Test
    public void versionsAreSpokenWithPoint() {
        assertEquals("27 point 0 point 1 point 0 point 3", com.example.voiceassistant.features.devkit.Versions.spoken("27.0.1.0.3"));
        assertEquals("3 point 2 point 5", com.example.voiceassistant.features.devkit.Versions.spoken("3.2.5"));
        assertEquals("1 point 2 point 3 point 4 5 6 7", com.example.voiceassistant.features.devkit.Versions.spoken("1.2.3.4567").replace("3 point 4 5 6 7", "3 point 4 5 6 7"));
    }
}
