package com.example.voiceassistant.features.world;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class WorldLogTest {
    private static final long NOW = 1_800_000_000_000L;
    private static final long H = 3_600_000L;

    private static WorldItem item(String title, String source, long ageHours, String feed) {
        WorldItem it = new WorldItem(title, "http://x/" + title.hashCode(), source, NOW - ageHours * H, feed);
        it.fetchedMillis = NOW;
        return it;
    }

    @Test
    public void mergeDropsDuplicatesAndOldItems() {
        List<WorldItem> old = new ArrayList<>();
        old.add(item("Heavy rain lashes Chennai schools shut", "The Hindu", 3, WorldItem.TN));
        old.add(item("Very old story about something that happened", "X", 31 * 24, WorldItem.WORLD));
        List<WorldItem> fresh = new ArrayList<>();
        fresh.add(item("Heavy rain lashes Chennai, schools shut!", "The Hindu", 3, WorldItem.TN));
        fresh.add(item("RBI keeps repo rate unchanged for fifth time", "Mint", 1, WorldItem.BUSINESS));
        List<WorldItem> out = WorldLog.merge(old, fresh, NOW);
        assertEquals(2, out.size());
        assertEquals("newest first", "RBI keeps repo rate unchanged for fifth time", out.get(0).title);
    }

    @Test
    public void mergeKeepsThirtyDaysExactly() {
        List<WorldItem> in = new ArrayList<>();
        in.add(item("Story from twenty nine days ago is kept", "A", 29 * 24, WorldItem.WORLD));
        in.add(item("Story from thirty one days ago is dropped", "B", 31 * 24, WorldItem.WORLD));
        assertEquals(1, WorldLog.merge(null, in, NOW).size());
    }

    @Test
    public void topStoriesOnePerGroupBestFirst() {
        List<WorldItem> l = new ArrayList<>();
        l.add(item("Kim Jong Un arrives in China for first state visit", "Reuters", 2, WorldItem.WORLD));
        l.add(item("North Korea's Kim Jong Un in China for first state visit", "Al Jazeera", 1, WorldItem.WORLD));
        l.add(item("Floods hit southern Spain, thousands evacuated", "BBC", 2, WorldItem.WORLD));
        l.add(item("Quiet day on markets as traders await data", "Mint", 2, WorldItem.BUSINESS));
        List<WorldItem> all = WorldLog.merge(null, l, NOW);
        List<WorldItem> top = WorldLog.topStories(all, WorldItem.WORLD, NOW, 24 * H, 5);
        assertEquals(2, top.size()); // the two Kim items are one story
        assertEquals("floods rank first on strong words", "Floods hit southern Spain, thousands evacuated", top.get(0).title);
        assertTrue(WorldLog.topStories(all, WorldItem.TN, NOW, 24 * H, 5).isEmpty());
    }

    @Test
    public void breakingListHasOnePerStory() {
        List<WorldItem> l = new ArrayList<>();
        l.add(item("Powerful earthquake strikes off Japan coast tsunami warning issued", "NHK", 0, WorldItem.WORLD));
        l.add(item("Powerful earthquake strikes off Japan tsunami warning issued", "BBC", 0, WorldItem.WORLD));
        List<WorldItem> all = WorldLog.merge(null, l, NOW);
        assertEquals(1, WorldLog.breaking(all, NOW, 5).size());
    }

    @Test
    public void encodeDecodeRoundTrip() {
        List<WorldItem> in = new ArrayList<>();
        in.add(item("RBI keeps repo rate unchanged for fifth time", "Mint", 1, WorldItem.BUSINESS));
        List<WorldItem> back = WorldLog.decode(WorldLog.encode(in));
        assertEquals(1, back.size());
        assertEquals(in.get(0).title, back.get(0).title);
        assertEquals(in.get(0).pubMillis, back.get(0).pubMillis);
        assertEquals(WorldItem.BUSINESS, back.get(0).feed);
        assertTrue(WorldLog.decode("{not json").isEmpty());
        assertTrue(WorldLog.decode("").isEmpty());
    }

    @Test
    public void capIsKept() {
        List<WorldItem> many = new ArrayList<>();
        for (int i = 0; i < WorldLog.MAX_ITEMS + 50; i++) many.add(item("Unique headline number " + i + " about matters " + (i * 7919), "S" + i, i % 600, WorldItem.WORLD));
        assertEquals(WorldLog.MAX_ITEMS, WorldLog.merge(null, many, NOW).size());
    }
}
