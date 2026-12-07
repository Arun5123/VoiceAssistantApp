package com.example.voiceassistant.features.world;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

public class WorldRssTest {
    static final String XML = "<?xml version=\"1.0\"?><rss><channel><title>World - Latest - Google News</title>"
            + "<item><title>North Korea’s Kim Jong Un in China for first state visit - Al Jazeera</title>"
            + "<link>https://news.google.com/rss/articles/AAA?oc=5</link><pubDate>Tue, 01 Dec 2026 08:06:02 GMT</pubDate>"
            + "<description>&lt;a href=\"x\"&gt;x&lt;/a&gt;</description><source url=\"https://aljazeera.com\">Al Jazeera</source></item>"
            + "<item><title>Kim Jong Un arrives in China for his first state visit - Reuters</title>"
            + "<link>https://news.google.com/rss/articles/BBB?oc=5</link><pubDate>Tue, 01 Dec 2026 08:30:00 GMT</pubDate>"
            + "<source url=\"https://reuters.com\">Reuters</source></item>"
            + "<item><title>Hi</title><link>x</link></item>"
            + "<item><title>Markets &amp; banks: RBI &#8211; repo rate unchanged - Mint</title><link>L3</link>"
            + "<pubDate>Tue, 01 Dec 2026 09:00:00 GMT</pubDate><source url=\"u\">Mint</source></item>"
            + "</channel></rss>";

    @Test
    public void parsesTitleLinkSourceAndDate() {
        List<WorldItem> items = WorldRss.parse(XML, WorldItem.WORLD, 5L, 10);
        assertEquals(3, items.size()); // "Hi" is too short
        WorldItem a = items.get(0);
        assertEquals("North Korea’s Kim Jong Un in China for first state visit", a.title);
        assertEquals("Al Jazeera", a.source);
        assertTrue(a.link.endsWith("AAA?oc=5"));
        assertEquals(1796112362000L, a.pubMillis);
        assertEquals(5L, a.fetchedMillis);
    }

    @Test
    public void unescapesEntities() {
        List<WorldItem> items = WorldRss.parse(XML, WorldItem.BUSINESS, 0, 10);
        assertEquals("Markets & banks: RBI – repo rate unchanged", items.get(2).title);
        assertEquals(WorldItem.BUSINESS, items.get(2).feed);
    }

    @Test
    public void skipsSiteNamesListedAsStories() {
        String xml = "<rss><item><title>Latest News, India News, Breaking News, Business, Bollywood, Cricket, Videos &amp; Photos - NDTV</title>"
                + "<link>a</link><source url=\"u\">NDTV</source></item></rss>";
        assertTrue(WorldRss.parse(xml, WorldItem.INDIA, 0, 5).isEmpty());
    }

    @Test
    public void respectsMaxAndNull() {
        assertEquals(1, WorldRss.parse(XML, WorldItem.WORLD, 0, 1).size());
        assertTrue(WorldRss.parse(null, WorldItem.WORLD, 0, 5).isEmpty());
        assertTrue(WorldRss.parse("not xml", WorldItem.WORLD, 0, 5).isEmpty());
    }

    @Test
    public void liveAndBreakingTagsAreRemoved() {
        org.junit.Assert.assertEquals("Awhad's daughter quits NCP-SP posts after Sule's address",
                WorldRss.stripLiveTags("LIVE! Awhad's daughter quits NCP-SP posts after Sule's address"));
        org.junit.Assert.assertEquals("Delimitation Bill Voting: Supriya Sule said she was threatened",
                WorldRss.stripLiveTags("Delimitation Bill Voting Live: Supriya Sule said she was threatened"));
        org.junit.Assert.assertEquals("Sensex jumps 500 points", WorldRss.stripLiveTags("Live Updates: Sensex jumps 500 points"));
        org.junit.Assert.assertEquals("Quake hits Japan", WorldRss.stripLiveTags("BREAKING: Quake hits Japan"));
        org.junit.Assert.assertEquals("India vs Australia 3rd Test", WorldRss.stripLiveTags("India vs Australia 3rd Test | LIVE"));
        org.junit.Assert.assertEquals("Budget 2027", WorldRss.stripLiveTags("Budget 2027 (Live)"));
        org.junit.Assert.assertEquals("Live and let live, says court", WorldRss.stripLiveTags("Live and let live, says court"));
        org.junit.Assert.assertEquals("Fans live in hope", WorldRss.stripLiveTags("Fans live in hope"));
        org.junit.Assert.assertEquals("Quake hits Japan", WorldRss.stripPublisher("LIVE! Quake hits Japan - NDTV", "NDTV"));
    }
}
