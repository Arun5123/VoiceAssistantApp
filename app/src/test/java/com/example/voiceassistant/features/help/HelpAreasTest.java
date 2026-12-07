package com.example.voiceassistant.features.help;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.FeatureExamples;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class HelpAreasTest {
    @Test
    public void everyOwnerMapsToAnArea() {
        List<String> missing = new ArrayList<>();
        for (String o : FeatureExamples.owners()) {
            if (HelpAreas.of(o) == null && !FeatureExamples.examples(o).isEmpty()) missing.add(o);
        }
        assertTrue("owners without a help area: " + missing, missing.isEmpty());
    }

    @Test
    public void noAreaIsEmptyAndCapIsKept() {
        List<HelpAreas.Group> groups = HelpAreas.build(FeatureExamples.owners(), FeatureExamples::examples, 6);
        assertEquals(HelpAreas.Area.values().length, groups.size());
        for (HelpAreas.Group g : groups) {
            assertTrue(g.area + " has too few phrases", g.phrases.size() >= 3);
            assertTrue(g.phrases.size() <= 6);
            assertNotNull(g.area.title(true));
        }
    }

    @Test
    public void phrasesAreTakenFromEachOwnerInTurn() {
        List<HelpAreas.Group> g = HelpAreas.build(Arrays.asList("billcards", "billdue"),
                o -> o.equals("billcards") ? Arrays.asList("a1", "a2", "a3") : Arrays.asList("b1", "b2"), 4);
        assertEquals(Arrays.asList("a1", "b1", "a2", "b2"), g.get(0).phrases);
    }

    @Test
    public void needsYouCountsOnlyRequiredSwitches() {
        List<StatusModel.Item> items = new ArrayList<>();
        items.add(new StatusModel.Item(StatusModel.Key.CALL_ANSWER, false, "a", "a", "", ""));
        items.add(new StatusModel.Item(StatusModel.Key.PHONE_APP, false, "a", "a", "", ""));
        items.add(new StatusModel.Item(StatusModel.Key.COMPANION, false, "a", "a", "", ""));
        assertEquals(0, StatusModel.needsCount(items));
        items.add(new StatusModel.Item(StatusModel.Key.SCREEN, false, "a", "a", "", ""));
        items.add(new StatusModel.Item(StatusModel.Key.NOTIFS, true, "a", "a", "", ""));
        items.add(new StatusModel.Item(StatusModel.Key.PAY, false, "a", "a", "", ""));
        assertEquals(2, StatusModel.needsCount(items));
        assertEquals("2 things need you", StatusModel.badge(2, false));
        assertEquals("1 thing needs you", StatusModel.badge(1, false));
        assertEquals("All good ✓", StatusModel.badge(0, false));
    }
}
