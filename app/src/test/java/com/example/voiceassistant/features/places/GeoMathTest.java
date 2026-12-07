package com.example.voiceassistant.features.places;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GeoMathTest {
    @Test
    public void chennaiToMaduraiIsAbout420KmStraight() {
        double d = GeoMath.distanceMeters(13.0827, 80.2707, 9.9252, 78.1198);
        assertTrue(d > 410_000 && d < 430_000);
    }

    @Test
    public void spokenDistance() {
        assertEquals("350 metres", GeoMath.spokenDistance(347, false));
        assertEquals("1 kilometre", GeoMath.spokenDistance(1000, false));
        assertEquals("1.2 kilometres", GeoMath.spokenDistance(1234, false));
        assertEquals("456 kilometres", GeoMath.spokenDistance(455_672, false));
        assertEquals("2.5 கிலோமீட்டர்", GeoMath.spokenDistance(2500, true));
    }

    @Test
    public void spokenDuration() {
        assertEquals("45 minutes", GeoMath.spokenDuration(45 * 60, false));
        assertEquals("1 hour", GeoMath.spokenDuration(3610, false));
        assertEquals("6 hours 20 minutes", GeoMath.spokenDuration(22741, false));
        assertEquals("1 minute", GeoMath.spokenDuration(10, false));
    }

    @Test
    public void links() {
        assertEquals("https://maps.google.com/?q=13.041800,80.234100", GeoMath.mapsLink(13.0418, 80.2341));
        assertEquals("google.navigation:q=Chennai%20Airport", GeoMath.navigationUri("Chennai Airport"));
        assertEquals("google.navigation:q=13.000000,80.000000", GeoMath.navigationUri(GeoMath.latLon(13, 80)));
        assertEquals("https://www.google.com/maps/dir/?api=1&destination=Marina%20Beach",
                GeoMath.directionsUrl("Marina Beach"));
    }

    @Test
    public void viewboxSurroundsThePoint() {
        double[] b = GeoMath.viewbox(13, 80, 5000);
        assertTrue(b[0] < 80 && b[2] > 80 && b[1] > 13 && b[3] < 13);
    }
}
