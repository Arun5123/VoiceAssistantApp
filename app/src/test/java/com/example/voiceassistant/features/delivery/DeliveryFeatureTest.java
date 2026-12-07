package com.example.voiceassistant.features.delivery;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.Feature;

import org.junit.Test;

public class DeliveryFeatureTest {
    private final Feature feature = new DeliveryFeature();

    @Test
    public void identityAndPriority() {
        assertEquals("delivery", feature.id());
        assertTrue(feature.overridesBuiltIns());
    }

    @Test
    public void routesTheDeliveryPhrases() {
        assertTrue(feature.matches("any deliveries today"));
        assertTrue(feature.matches("what's being delivered today"));
        assertTrue(feature.matches("where is my order"));
        assertTrue(feature.matches("track my flipkart order"));
        assertTrue(feature.matches("delivery heads up at 8 am"));
        assertTrue(feature.matches("turn off delivery alerts"));
    }

    @Test
    public void leavesOtherFeaturesPhrasesAlone() {
        assertFalse(feature.matches("any bills due"));
        assertFalse(feature.matches("order biryani from swiggy"));
        assertFalse(feature.matches("where is my phone"));
        assertFalse(feature.matches("track my steps"));
        assertFalse(feature.matches("what's the delivery fee"));
        assertFalse(feature.matches("any spam messages today"));
    }

    @Test
    public void titleAndClockForSpeech() {
        assertEquals("Blue Dart", DeliveryFeature.title("blue dart"));
        assertEquals("Flipkart", DeliveryFeature.title("flipkart"));
        assertEquals("", DeliveryFeature.title(""));
        assertEquals("8 AM", DeliveryFeature.clock(8, 0));
        assertEquals("7:30 PM", DeliveryFeature.clock(19, 30));
        assertEquals("12:05 AM", DeliveryFeature.clock(0, 5));
    }
}
