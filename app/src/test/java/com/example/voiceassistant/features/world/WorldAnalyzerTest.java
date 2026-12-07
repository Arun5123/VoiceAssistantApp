package com.example.voiceassistant.features.world;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class WorldAnalyzerTest {
    private static final long NOW = 1_800_000_000_000L;

    private static WorldItem item(String title, String source, long ageMin, String feed) {
        WorldItem it = new WorldItem(title, "http://x/" + title.hashCode(), source, NOW - ageMin * 60_000L, feed);
        it.fetchedMillis = NOW;
        return it;
    }

    @Test
    public void sameStoryFromTwoPublishersIsGrouped() {
        List<WorldItem> l = new ArrayList<>();
        l.add(item("Kim Jong Un arrives in China for first state visit", "Reuters", 30, WorldItem.WORLD));
        l.add(item("North Korea's Kim Jong Un in China for first state visit", "Al Jazeera", 20, WorldItem.WORLD));
        l.add(item("Heavy rain lashes Chennai, schools shut", "The Hindu", 25, WorldItem.TN));
        WorldAnalyzer.rescore(l, NOW);
        assertEquals(l.get(0).clusterId, l.get(1).clusterId);
        assertNotEquals(l.get(0).clusterId, l.get(2).clusterId);
        assertEquals(2, l.get(0).sources);
        assertEquals(1, l.get(2).sources);
    }

    @Test
    public void sameWordsFromSamePublisherCountOnce() {
        List<WorldItem> l = new ArrayList<>();
        l.add(item("Cabinet approves new highway scheme for southern states", "Mint", 30, WorldItem.INDIA));
        l.add(item("Cabinet approves highway scheme for southern states", "Mint", 20, WorldItem.INDIA));
        WorldAnalyzer.rescore(l, NOW);
        assertEquals(1, l.get(0).sources);
    }

    @Test
    public void placeFromWordsThenFeed() {
        assertEquals(WorldItem.TN, WorldPlaces.of("Madurai temple festival draws lakhs", WorldItem.INDIA));
        assertEquals(WorldItem.TN, WorldPlaces.of("DMK and AIADMK trade charges", WorldItem.WORLD));
        assertEquals(WorldItem.INDIA, WorldPlaces.of("Sensex jumps 400 points", WorldItem.BUSINESS));
        assertEquals(WorldItem.WORLD, WorldPlaces.of("Floods hit southern Spain", WorldItem.WORLD));
        assertEquals(WorldItem.TN, WorldPlaces.of("Weather alert issued for coastal belt", WorldItem.TN));
        assertEquals(WorldItem.INDIA, WorldPlaces.of("Parliament session begins", WorldItem.INDIA));
    }

    @Test
    public void placeDoesNotMatchInsideWords() {
        // "salem" inside "jerusalem" must not read as Tamil Nadu
        assertEquals(WorldItem.WORLD, WorldPlaces.of("Talks in Jerusalem stall", WorldItem.WORLD));
        assertEquals(WorldItem.WORLD, WorldPlaces.of("Indiana storm kills two", WorldItem.WORLD));
    }

    @Test
    public void sentiment() {
        assertEquals(-1, WorldAnalyzer.sentiment("Earthquake kills dozens as buildings collapse"));
        assertEquals(1, WorldAnalyzer.sentiment("India wins series, record chase"));
        assertEquals(0, WorldAnalyzer.sentiment("Parliament to meet on Monday"));
    }

    @Test
    public void importanceRisesWithSourcesKeywordsAndFreshness() {
        int plain = WorldAnalyzer.importance("Council meets over road repair plan", 1, 30 * 60_000L);
        int manySources = WorldAnalyzer.importance("Council meets over road repair plan", 4, 30 * 60_000L);
        int strong = WorldAnalyzer.importance("Earthquake hits coast, tsunami warning", 1, 30 * 60_000L);
        int old = WorldAnalyzer.importance("Earthquake hits coast, tsunami warning", 1, 30 * 3_600_000L);
        assertTrue(manySources > plain);
        assertTrue(strong > plain);
        assertTrue(old < strong);
        assertTrue(WorldAnalyzer.importance("x y z", 9, 0) <= 100);
        assertTrue(WorldAnalyzer.importance("x y z", 1, 99 * 3_600_000L) >= 0);
    }

    @Test
    public void breakingNeedsScoreFreshnessAndStrength() {
        List<WorldItem> l = new ArrayList<>();
        l.add(item("Powerful earthquake strikes off Japan coast, tsunami warning issued", "NHK", 20, WorldItem.WORLD));
        l.add(item("Powerful earthquake strikes off Japan, tsunami warning issued", "BBC", 15, WorldItem.WORLD));
        l.add(item("Council meets over road repair plan", "Local", 10, WorldItem.INDIA));
        l.add(item("Cyclone makes landfall near Cuddalore, thousands evacuated", "The Hindu", 200, WorldItem.TN));
        WorldAnalyzer.rescore(l, NOW);
        assertTrue(WorldAnalyzer.isBreaking(l.get(0), NOW));
        assertFalse(WorldAnalyzer.isBreaking(l.get(2), NOW));
        assertFalse("older than two hours", WorldAnalyzer.isBreaking(l.get(3), NOW));
    }

    @Test
    public void idIsStableAcrossPunctuation() {
        assertEquals(WorldAnalyzer.idOf("RBI keeps repo rate unchanged!"), WorldAnalyzer.idOf("rbi keeps  repo rate unchanged"));
    }
}
