package com.example.voiceassistant.features.places;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class HelpersTest {
    @Test
    public void areaNameSkipsNoise() {
        assertEquals("Kodambakkam, Chennai", AreaName.describe("Ward 136", "Zone 10 Kodambakkam", "Chennai"));
        assertEquals("T. Nagar, Chennai", AreaName.describe("T. Nagar", "Chennai", "Chennai District"));
        assertEquals("Chennai", AreaName.describe(null, "Chennai", "600017"));
        assertNull(AreaName.describe(null, "", "  "));
    }

    @Test
    public void geocodeRules() {
        assertTrue(GeocodeRules.looksLikeTown("madurai"));
        assertFalse(GeocodeRules.looksLikeTown("chennai airport"));
        assertFalse(GeocodeRules.looksLikeTown("marina beach"));
        assertTrue(GeocodeRules.acceptOpenMeteo("madurai", "Madurai", "PPLA2", "IN", 1_465_625));
        assertFalse(GeocodeRules.acceptOpenMeteo("bangalore", "Bangalore Town", "PPL", "PK", 1000));
        assertTrue(GeocodeRules.acceptOpenMeteo("kodaikanal", "Kodaikānāl", "PPL", "IN", 0));
        assertEquals("Chennai Airport", GeocodeRules.titleCase("chennai airport"));
    }

    @Test
    public void rankerSortsDedupesAndLimits() {
        List<Place> raw = new ArrayList<>(Arrays.asList(
                new Place("Far", 13.03, 80.0),
                new Place("Apollo", 13.005, 80.0),
                new Place("Apollo", 13.0051, 80.0),   // same hospital mapped twice
                new Place("Kauvery", 13.01, 80.0),
                new Place("Too far", 14.0, 80.0)));
        List<Place> out = PlaceRanker.nearest(raw, 13.0, 80.0, 6000, 3);
        assertEquals(3, out.size());
        assertEquals("Apollo", out.get(0).name);
        assertEquals("Kauvery", out.get(1).name);
        assertEquals("Far", out.get(2).name);
        assertTrue(out.get(0).distance > 500 && out.get(0).distance < 600);
    }

    @Test
    public void rankerPutsUnnamedBehindUnlessMuchCloser() {
        List<Place> raw = Arrays.asList(new Place("", 13.004, 80.0), new Place("SBI ATM", 13.005, 80.0));
        assertEquals("SBI ATM", PlaceRanker.nearest(raw, 13.0, 80.0, 6000, 3).get(0).name);
        raw = Arrays.asList(new Place("", 13.001, 80.0), new Place("SBI ATM", 13.01, 80.0));
        assertEquals("", PlaceRanker.nearest(raw, 13.0, 80.0, 6000, 3).get(0).name);
    }

    @Test
    public void rateGateSpacesRequests() {
        long[] now = {10_000};
        List<Long> slept = new ArrayList<>();
        RateGate gate = new RateGate(1000, new RateGate.Clock() {
            @Override
            public long now() {
                return now[0];
            }

            @Override
            public void sleep(long millis) {
                slept.add(millis);
                now[0] += millis;
            }
        });
        assertTrue(gate.acquire());
        assertTrue(slept.isEmpty());
        now[0] += 300;
        assertTrue(gate.acquire());
        assertEquals(Arrays.asList(700L), slept);
    }

    @Test
    public void replyChoice() {
        List<String> names = Arrays.asList("Apollo Hospital", "Kauvery Hospital", "MIOT International");
        assertEquals(1, ReplyChoice.pick("the second one", names));
        assertEquals(2, ReplyChoice.pick("number 3", names));
        assertEquals(1, ReplyChoice.pick("kauvery", names));
        assertEquals(2, ReplyChoice.pick("the last one", names));
        assertEquals(0, ReplyChoice.pick("the nearest", names));
        assertEquals(-1, ReplyChoice.pick("hospital", names));
        assertEquals(-1, ReplyChoice.pick("what time is it", names));
    }

    @Test
    public void categories() {
        assertEquals(PlaceCategory.POLICE, PlaceCategory.find("nearest police station"));
        assertEquals(PlaceCategory.BUS_STOP, PlaceCategory.find("bus stop near me"));
        assertEquals(PlaceCategory.HOSPITAL, PlaceCategory.find("அருகில் மருத்துவமனை"));
        assertNull(PlaceCategory.find("nearest thing"));
        String q = PlaceCategory.HOSPITAL.overpassQuery(13.0418, 80.2341, 5000, 40);
        assertEquals("[out:json][timeout:8];(nwr[\"amenity\"=\"hospital\"](around:5000,13.04180,80.23410););out center tags 40;", q);
    }

    @Test
    public void texts() {
        String s = PlacesText.distance("Madurai", null, 455_672, 22_741, 420_000, false, false);
        assertEquals("Madurai is about 456 kilometres away by road, roughly 6 hours 20 minutes of driving without traffic.", s);
        s = PlacesText.distance("Pondicherry", "Chennai", 150_000, 3 * 3600, 140_000, true, false);
        assertTrue(s.startsWith("Driving from Chennai to Pondicherry takes about 3 hours"));
        s = PlacesText.distance("Jaffna", null, -1, 0, 300_000, true, false);
        assertTrue(s.contains("straight line") && s.contains("driving time"));

        List<Place> places = Arrays.asList(new Place("Apollo", 0, 0, 800), new Place("", 0, 0, 1500));
        s = PlacesText.nearbyList(PlaceCategory.HOSPITAL, places, false, false);
        assertEquals("The nearest hospitals are Apollo, 800 metres away; and an unnamed hospital, 1.5 kilometres."
                + " Shall I navigate to the nearest one?", s);
        assertTrue(PlacesText.nearbyList(PlaceCategory.HOSPITAL, places, true, true).endsWith("வழி காட்டட்டுமா?"));
    }
}
