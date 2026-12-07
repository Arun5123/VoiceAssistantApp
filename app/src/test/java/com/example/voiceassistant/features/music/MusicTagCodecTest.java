package com.example.voiceassistant.features.music;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.Map;

public class MusicTagCodecTest {

    @Test
    public void roundTrip() {
        Map<String, String> tags = new LinkedHashMap<>();
        tags.put("content://media/external/audio/media/1", "happy");
        tags.put("content://media/external/audio/media/2", "devotional");
        Map<String, String> back = MusicTagCodec.decode(MusicTagCodec.encode(tags));
        assertEquals(tags, back);
    }

    @Test
    public void unknownMoodsAndBadLinesAreDropped() {
        Map<String, String> back = MusicTagCodec.decode("a\thappy\nb\tnotamood\n\njustakey\n\tsad\nc\tsad");
        assertEquals(2, back.size());
        assertEquals("happy", back.get("a"));
        assertEquals("sad", back.get("c"));
    }

    @Test
    public void encodeSkipsKeysWithTabsAndUnknownMoods() {
        Map<String, String> tags = new LinkedHashMap<>();
        tags.put("bad\tkey", "happy");
        tags.put("ok", "party");
        tags.put("bad2", "nope");
        String text = MusicTagCodec.encode(tags);
        assertEquals("ok\tparty", text);
    }

    @Test
    public void emptyInputsGiveEmptyMaps() {
        assertTrue(MusicTagCodec.decode(null).isEmpty());
        assertTrue(MusicTagCodec.decode("").isEmpty());
        assertEquals("", MusicTagCodec.encode(null));
    }
}
