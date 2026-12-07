package com.example.voiceassistant.features.triggers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class BtRulesTest {

    private static final long NOW = 1_800_000_000_000L;

    private static BtReminder r(String id, String task, String target, boolean connect) {
        return new BtReminder(id, task, target, connect, NOW - 100_000, 0);
    }

    @Test
    public void classifiesDevicesByNameAndClass() {
        assertEquals(DeviceKind.CAR, DeviceKind.classify("MH Car Kit", -1));
        assertEquals(DeviceKind.CAR, DeviceKind.classify("Hyundai BT", -1));
        assertEquals(DeviceKind.CAR, DeviceKind.classify("SMARTPLAY", -1));
        assertEquals(DeviceKind.CAR, DeviceKind.classify("XYZ-1234", DeviceKind.CLASS_CAR_AUDIO));
        assertEquals(DeviceKind.EARBUDS, DeviceKind.classify("Galaxy Buds2 Pro", -1));
        assertEquals(DeviceKind.EARBUDS, DeviceKind.classify("boAt Airdopes 141", -1));
        assertEquals(DeviceKind.EARBUDS, DeviceKind.classify("WF-1000XM4", -1));
        assertEquals(DeviceKind.EARBUDS, DeviceKind.classify("OnePlus Bullets", DeviceKind.CLASS_HEADPHONES));
        assertEquals(DeviceKind.WATCH, DeviceKind.classify("Galaxy Watch5 (A1B2)", -1));
        assertEquals(DeviceKind.SPEAKER, DeviceKind.classify("JBL Flip 5", -1));
        assertEquals(DeviceKind.OTHER, DeviceKind.classify("Arun's laptop", -1));
    }

    @Test
    public void spokenNames() {
        assertEquals(DeviceKind.CAR, DeviceKind.spoken("the car bluetooth"));
        assertEquals(DeviceKind.CAR, DeviceKind.spoken("my car's bluetooth"));
        assertEquals(DeviceKind.EARBUDS, DeviceKind.spoken("my earbuds"));
        assertEquals(DeviceKind.EARBUDS, DeviceKind.spoken("headphones"));
        assertEquals(DeviceKind.WATCH, DeviceKind.spoken("my watch"));
        assertNull(DeviceKind.spoken("jbl flip"));
        assertEquals("car", DeviceKind.cleanSpoken("the bluetooth of my car"));
    }

    @Test
    public void resolvesPairedDevices() {
        List<String> paired = Arrays.asList("Galaxy Buds2 Pro", "MH Car Kit", "JBL Flip 5", "Galaxy Watch5");
        assertEquals(Arrays.asList("Galaxy Buds2 Pro"), DeviceKind.resolve("my earbuds", paired, null));
        assertEquals(Arrays.asList("MH Car Kit"), DeviceKind.resolve("the car", paired, null));
        assertEquals(Arrays.asList("JBL Flip 5"), DeviceKind.resolve("jbl flip", paired, null));
        assertEquals(Arrays.asList("Galaxy Buds2 Pro", "Galaxy Watch5"), DeviceKind.resolve("galaxy", paired, null));
        assertTrue(DeviceKind.nameMatches("jbl flip", "JBL Flip 5"));
        assertTrue(DeviceKind.nameMatches("flip 5", "JBL Flip 5"));
        assertFalse(DeviceKind.nameMatches("sony", "JBL Flip 5"));
    }

    @Test
    public void dueByKindNameAndCar() {
        List<BtReminder> all = Arrays.asList(
                r("1", "buy milk", "CAR", true),
                r("2", "call amma", "EARBUDS", true),
                r("3", "lock the car", "CAR", false),
                r("4", "check battery", BtReminder.NAME_PREFIX + "jbl flip", true));
        // No car saved: any car-like device counts.
        assertEquals(Arrays.asList(all.get(0)), BtRules.due(all, "MH Car Kit", DeviceKind.CAR, true, "", NOW));
        assertEquals(Arrays.asList(all.get(2)), BtRules.due(all, "MH Car Kit", DeviceKind.CAR, false, "", NOW));
        // Saved car: only that device, whatever it looks like.
        assertTrue(BtRules.due(all, "Hyundai BT", DeviceKind.CAR, true, "MH Car Kit", NOW).isEmpty());
        assertEquals(1, BtRules.due(all, "Swift Audio", DeviceKind.OTHER, true, "Swift Audio", NOW).size());
        assertEquals(Arrays.asList(all.get(1)), BtRules.due(all, "Galaxy Buds2 Pro", DeviceKind.EARBUDS, true, "", NOW));
        assertEquals(Arrays.asList(all.get(3)), BtRules.due(all, "JBL Flip 5", DeviceKind.SPEAKER, true, "", NOW));
    }

    @Test
    public void flappingLinkDoesNotRepeat() {
        BtReminder fired = r("1", "buy milk", "CAR", true).fired(NOW - 60_000);
        assertTrue(BtRules.due(Arrays.asList(fired), "MH Car Kit", DeviceKind.CAR, true, "", NOW).isEmpty());
        assertEquals(1, BtRules.due(Arrays.asList(fired), "MH Car Kit", DeviceKind.CAR, true, "", NOW + BtRules.REPEAT_GAP_MS).size());
    }

    @Test
    public void textAndFind() {
        List<BtReminder> all = Arrays.asList(r("1", "buy milk", "CAR", true), r("2", "call amma", "EARBUDS", true));
        assertEquals("Buy milk, and call amma.", BtRules.tasks(all));
        assertEquals("when you connect to the car", BtRules.when(all.get(0)));
        assertEquals("when you disconnect from JBL Flip 5", BtRules.when(r("3", "x", BtReminder.NAME_PREFIX + "JBL Flip 5", false)));
        assertEquals(Arrays.asList(all.get(0)), BtRules.find(all, "milk"));
        assertEquals(Arrays.asList(all.get(1)), BtRules.find(all, "earbuds"));
        assertTrue(BtRules.find(all, "dentist").isEmpty());
    }

    @Test
    public void placeNamesFromReplies() {
        assertEquals("the gym", TriggerFlows.placeName("call it the gym"));
        assertEquals("ravi's house", TriggerFlows.placeName("Ravi's house"));
        assertEquals("the saved spot", TriggerFlows.placeName("anything"));
        assertNull(TriggerFlows.placeName("yes"));
        assertNull(TriggerFlows.placeName("what is the weather like today in chennai"));
    }
}
