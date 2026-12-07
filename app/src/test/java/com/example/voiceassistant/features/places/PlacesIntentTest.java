package com.example.voiceassistant.features.places;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PlacesIntentTest {
    private static PlacesIntent p(String s) {
        return PlacesIntent.parse(s);
    }

    @Test
    public void whereAmI() {
        assertEquals(PlacesIntent.Kind.WHERE_AM_I, p("where am i").kind);
        assertEquals(PlacesIntent.Kind.WHERE_AM_I, p("what's my location").kind);
        assertEquals(PlacesIntent.Kind.WHERE_AM_I, p("which area is this").kind);
        assertEquals(PlacesIntent.Kind.WHERE_AM_I, p("hey jarvis where am i right now").kind);
        assertEquals(PlacesIntent.Kind.WHERE_AM_I, p("what is my current location").kind);
    }

    @Test
    public void navigate() {
        PlacesIntent i = p("navigate to chennai airport");
        assertEquals(PlacesIntent.Kind.NAVIGATE, i.kind);
        assertEquals("chennai airport", i.destination);
        assertEquals("marina beach", p("directions to marina beach").destination);
        assertEquals("madurai", p("take me to madurai using google maps").destination);
        assertEquals(PlacesIntent.Kind.NAVIGATE_HOME, p("take me home").kind);
        assertEquals(PlacesIntent.Kind.NAVIGATE_HOME, p("navigate to my home").kind);
        assertEquals(PlacesIntent.Kind.NAVIGATE_THERE, p("navigate there").kind);
    }

    @Test
    public void navigationLookalikesAreLeftAlone() {
        assertNull(p("take me to the home screen"));
        assertNull(p("go to settings"));
        assertNull(p("take me back"));
        assertNull(p("take me to youtube"));
    }

    @Test
    public void distance() {
        PlacesIntent i = p("how far is madurai");
        assertEquals(PlacesIntent.Kind.DISTANCE, i.kind);
        assertEquals("madurai", i.destination);
        assertNull(i.origin);
        assertFalse(i.travelTime);

        i = p("distance from chennai to bangalore");
        assertEquals("chennai", i.origin);
        assertEquals("bangalore", i.destination);

        i = p("how long to drive to pondicherry");
        assertEquals("pondicherry", i.destination);
        assertTrue(i.travelTime);

        i = p("how far is trichy from madurai");
        assertEquals("madurai", i.origin);
        assertEquals("trichy", i.destination);

        i = p("how far is home");
        assertEquals(PlacesIntent.HOME, i.destination);
    }

    @Test
    public void distanceLookalikesAreLeftAlone() {
        assertNull(p("how far is the moon"));
        assertNull(p("how far is the sun from the earth"));
        assertNull(p("how many hours to sleep"));
        assertNull(p("how long is the movie"));
        assertNull(p("what is the weather in madurai"));
        assertNull(p("remind me to go to madurai"));
    }

    @Test
    public void nearby() {
        PlacesIntent i = p("nearest hospital");
        assertEquals(PlacesIntent.Kind.NEARBY, i.kind);
        assertEquals(PlaceCategory.HOSPITAL, i.category);
        assertFalse(i.navigateNow);
        assertEquals(PlaceCategory.ATM, p("atm near me").category);
        assertEquals(PlaceCategory.FUEL, p("nearest petrol bunk").category);
        assertEquals(PlaceCategory.POLICE, p("nearest police station").category);
        assertEquals(PlaceCategory.BUS_STATION, p("nearest bus stand").category);
        assertEquals(PlaceCategory.RAILWAY_STATION, p("closest railway station").category);
        assertEquals(PlaceCategory.PHARMACY, p("medical shop nearby").category);
        assertTrue(p("navigate to the nearest petrol bunk").navigateNow);
    }

    @Test
    public void nearbyNeedsANearWordAndNoPrice() {
        assertNull(p("hospital"));
        assertNull(p("petrol price near me"));
    }

    @Test
    public void share() {
        PlacesIntent i = p("share my location with ravi");
        assertEquals(PlacesIntent.Kind.SHARE, i.kind);
        assertEquals("ravi", i.contact);
        assertEquals("ravi", p("send my location to ravi on whatsapp").contact);
        assertEquals("amma", p("send amma my location").contact);
        assertEquals("", p("share my location").contact);
        assertEquals("ravi", p("message ravi my location").contact);
        assertEquals(PlacesIntent.Kind.SHARE, p("message my location to amma").kind);
    }

    @Test
    public void setHome() {
        PlacesIntent i = p("set my home to t nagar chennai");
        assertEquals(PlacesIntent.Kind.SET_HOME, i.kind);
        assertEquals("t nagar chennai", i.destination);
        assertEquals("anna nagar", p("my home address is anna nagar").destination);
    }

    @Test
    public void unrelatedCommandsDontMatch() {
        assertNull(p("call ravi"));
        assertNull(p("open whatsapp"));
        assertNull(p("what is the capital of france"));
        assertNull(p("set an alarm for 6 am"));
        assertNull(p(""));
        assertNull(p(null));
    }
}
