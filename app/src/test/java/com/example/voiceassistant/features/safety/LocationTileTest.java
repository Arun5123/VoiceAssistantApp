package com.example.voiceassistant.features.safety;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.safety.LocationTile.State;

import org.junit.Test;

/** Finding the Location tile in quick settings and reading its state. */
public class LocationTileTest {
    private static final String UI = "com.android.systemui";

    private static State tile(String text, String desc, String state) {
        return LocationTile.classify(UI, text, desc, state, false, false);
    }

    @Test public void samsungDescriptions() {
        assertEquals(State.OFF, tile(null, "Location, Off", null));
        assertEquals(State.ON, tile(null, "Location,On,Button", null));
        assertEquals(State.OFF, tile("Location", "Location\nOff", null));
        assertEquals(State.OFF, tile("Location", null, "Off"));
        assertEquals(State.ON, tile("Location", null, "Turned on"));
    }

    @Test public void labelWithoutStateIsUnknown() {
        assertEquals(State.UNKNOWN, tile("Location", null, null));
        assertEquals(State.UNKNOWN, tile("GPS", "GPS", null));
    }

    @Test public void checkableSwitch() {
        assertEquals(State.ON, LocationTile.classify(UI, "Location", null, null, true, true));
        assertEquals(State.OFF, LocationTile.classify(UI, "Location", null, null, true, false));
        // The spoken state wins over the switch flag.
        assertEquals(State.OFF, LocationTile.classify(UI, "Location", null, "Off", true, true));
    }

    @Test public void tamilAndHindi() {
        assertEquals(State.OFF, tile("இருப்பிடம்", "இருப்பிடம், ஆஃப்", null));
        assertEquals(State.ON, tile(null, "இருப்பிடம், ஆன்", null));
        assertEquals(State.OFF, tile("स्थान", null, "बंद"));
    }

    @Test public void otherTilesAndAppsNeverMatch() {
        assertEquals(State.NOT_TILE, tile("Wi-Fi", "Wi-Fi, Off", null));
        assertEquals(State.NOT_TILE, tile("Location sharing", null, "Off"));
        assertEquals(State.NOT_TILE, tile("Your location was shared", null, null));
        assertEquals(State.NOT_TILE, tile(null, null, null));
        // Same words in another app (e.g. a chat open behind the panel).
        assertEquals(State.NOT_TILE, LocationTile.classify("com.whatsapp", "Location", "Location, Off", null, false, false));
        assertEquals(State.NOT_TILE, LocationTile.classify(null, "Location", null, null, false, false));
    }

    @Test public void tapOnlyWhenOff() {
        assertTrue(LocationTile.shouldTap(State.OFF, false));
        assertTrue(LocationTile.shouldTap(State.UNKNOWN, false));
        assertFalse(LocationTile.shouldTap(State.ON, false));
        assertFalse(LocationTile.shouldTap(State.OFF, true));
        assertFalse(LocationTile.shouldTap(State.NOT_TILE, false));
    }
}
