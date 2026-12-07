package com.example.voiceassistant;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.TreeMap;

/** The smoke test's save / restore copy (DebugQa.Keep, debug only) keeps every value, its type and empty stores. */
public class DebugKeepTest {
    @Test
    public void everyTypeAndAwkwardTextComesBackTheSame() {
        Map<String, Map<String, Object>> all = new TreeMap<>();
        Map<String, Object> easy = new LinkedHashMap<>();
        easy.put("simple", true);
        easy.put("slowed", false);
        Map<String, Object> friend = new LinkedHashMap<>();
        friend.put("events", "INTERVIEW\t\tinterview\tநேர்காணல்\t2026-11-18\t0\n2nd line");
        friend.put("history", "OCCASION@1700000000000");
        friend.put("count", 3);
        friend.put("since", 1_763_000_000_000L);
        friend.put("rate", 0.85f);
        friend.put("tags", new LinkedHashSet<>(Arrays.asList("a", "b c", "")));
        all.put("feature_easy", easy);
        all.put("feature_friend", friend);
        all.put("feature_persona", new LinkedHashMap<>());

        Map<String, Map<String, Object>> back = DebugQa.Keep.decode(DebugQa.Keep.encode(all));
        assertEquals(all, back);
        assertTrue("an empty store is kept, so restore clears what the test added", back.containsKey("feature_persona"));
        assertEquals(Long.class, back.get("feature_friend").get("since").getClass());
        assertEquals(Integer.class, back.get("feature_friend").get("count").getClass());
    }

    @Test
    public void theStoresTheSmokeTestTouchesAreAllKept() {
        assertEquals(Arrays.asList("feature_easy", "feature_persona", "feature_friend"), Arrays.asList(DebugQa.Keep.PREFS));
    }
}
