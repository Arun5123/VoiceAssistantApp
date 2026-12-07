package com.example.voiceassistant.features.places;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** "Shall I navigate to the nearest one?" answers vs a different trip said instead. */
public class PlacesReplyTest {
    @Test
    public void navigationAnswers() {
        assertTrue(PlacesFeature.wantsNavigation("navigate"));
        assertTrue(PlacesFeature.wantsNavigation("take me there"));
        assertTrue(PlacesFeature.wantsNavigation("yes, directions please"));
        assertTrue(PlacesFeature.wantsNavigation("go there"));
    }

    @Test
    public void otherTripsAreNewCommands() {
        assertFalse(PlacesFeature.wantsNavigation("take me home"));
        assertFalse(PlacesFeature.wantsNavigation("directions to the office"));
        assertFalse(PlacesFeature.wantsNavigation("navigate to chennai airport"));
        assertFalse(PlacesFeature.wantsNavigation(null));
    }
}
