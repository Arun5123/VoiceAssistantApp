package com.example.voiceassistant.features.honesty;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

/** The thin adapter: last-good copy with its time, failure count, back-off, and no second provider. */
public class FeedHealthTest {
    @Before
    public void setUp() {
        HonestyClock.reset();
        HonestyClock.set(17, 11, 0);
    }

    @After
    public void tearDown() {
        HonestyClock.reset();
    }

    @Test
    public void aGoodReplyIsKeptWithItsTimeAndServedFromTheKeptCopyWithinItsAge() {
        AtomicInteger calls = new AtomicInteger();
        Feed.setFetcherForTests(u -> {
            calls.incrementAndGet();
            return "body-" + calls.get();
        });
        Feed.Reply a = Feed.fetch(Sources.METEO, "https://api.open-meteo.com/v1/forecast?x=1", 5 * 60_000L, true);
        assertEquals("body-1", a.body);
        assertFalse(a.stale);
        assertEquals(HonestyClock.at(17, 11, 0), a.at, 2000); // the fake clock keeps ticking
        HonestyClock.set(17, 11, 3);
        Feed.Reply b = Feed.fetch(Sources.METEO, "https://api.open-meteo.com/v1/forecast?x=1", 5 * 60_000L, true);
        assertEquals("kept copy inside its age, no new request", "body-1", b.body);
        assertEquals(1, calls.get());
        assertEquals(HonestyClock.at(17, 11, 0), b.at, 2000);
    }

    @Test
    public void whenTheRefreshFailsTheLastGoodCopyComesBackMarkedStaleWithItsOwnTime() {
        String[] reply = {"good"};
        Feed.setFetcherForTests(u -> reply[0]);
        Feed.fetch(Sources.ERAPI, "https://open.er-api.com/v6/latest/USD", 60_000L, true);
        HonestyClock.set(17, 12, 0);
        reply[0] = null;
        Feed.Reply r = Feed.fetch(Sources.ERAPI, "https://open.er-api.com/v6/latest/USD", 60_000L, true);
        assertNotNull(r);
        assertEquals("good", r.body);
        assertTrue(r.stale);
        assertEquals("the time is the old read, not now", HonestyClock.at(17, 11, 0), r.at, 2000);
        assertNull("a caller that does not allow the old copy gets nothing",
                Feed.fetch(Sources.ERAPI, "https://open.er-api.com/v6/latest/USD", 60_000L, false));
    }

    @Test
    public void failuresAreCountedAndTheSourceRestsFromTheSecondFailureInARow() {
        AtomicInteger calls = new AtomicInteger();
        Feed.setFetcherForTests(u -> {
            calls.incrementAndGet();
            return null;
        });
        SourceHealth h = SourceHealth.of(Sources.YAHOO);
        assertNull(Feed.get(Sources.YAHOO, "https://query1.finance.yahoo.com/a"));
        assertEquals(1, h.failures());
        assertTrue("one failure is not punished", h.mayTry(SourceHealth.now()));
        assertNull(Feed.get(Sources.YAHOO, "https://query1.finance.yahoo.com/a"));
        assertEquals(2, h.failures());
        assertFalse("the second failure starts the back-off", h.mayTry(SourceHealth.now()));
        int before = calls.get();
        assertNull(Feed.get(Sources.YAHOO, "https://query1.finance.yahoo.com/a"));
        assertEquals("no request while it rests", before, calls.get());
        assertEquals("30 seconds first", HonestyClock.at(17, 11, 0) + SourceHealth.BACKOFF_FIRST_MS, h.nextTryAt(), 2000);
    }

    @Test
    public void backOffDoublesUpToTheCapAndOneSuccessClearsIt() {
        SourceHealth h = SourceHealth.of(Sources.NSE);
        long now = SourceHealth.now();
        long prev = 0;
        for (int i = 0; i < 12; i++) {
            h.fail(now, "x");
            if (i >= 2) assertTrue("never shorter than the last", h.nextTryAt() - now >= prev);
            prev = h.nextTryAt() - now;
        }
        assertEquals(SourceHealth.BACKOFF_MAX_MS, h.nextTryAt() - now);
        HonestyClock.set(17, 11, 20);
        assertTrue(h.mayTry(SourceHealth.now()));
        h.ok(SourceHealth.now());
        assertEquals(0, h.failures());
        assertFalse(h.failing());
        assertEquals(SourceHealth.now(), h.lastGoodAt());
    }

    @Test
    public void whenTheSourceRestsTheLastGoodCopyIsServedWithoutAnyRequest() {
        AtomicInteger calls = new AtomicInteger();
        Feed.setFetcherForTests(u -> calls.incrementAndGet() == 1 ? "kept" : null);
        Feed.fetch(Sources.NEWS, "https://news.google.com/rss?a", 1, true);
        HonestyClock.set(17, 11, 5);
        Feed.fetch(Sources.NEWS, "https://news.google.com/rss?a", 1, true); // failure 1
        Feed.fetch(Sources.NEWS, "https://news.google.com/rss?b", 1, true); // failure 2 (another url, same source)
        int before = calls.get();
        Feed.Reply r = Feed.fetch(Sources.NEWS, "https://news.google.com/rss?a", 1, true);
        assertEquals("kept", r.body);
        assertTrue(r.stale);
        assertEquals(before, calls.get());
    }

    @Test
    public void theAdaptersNeverTryASecondProvider() {
        java.util.List<String> hosts = new java.util.ArrayList<>();
        Feed.setFetcherForTests(u -> {
            hosts.add(u);
            return null;
        });
        Feed.get(Sources.WIKI, "https://en.wikipedia.org/w/api.php?x");
        assertEquals(1, hosts.size());
    }

    @Test
    public void everyUrlBelongsToOneSource() {
        assertEquals(Sources.YAHOO, Sources.of("https://query1.finance.yahoo.com/v8/finance/chart/TCS.NS"));
        assertEquals(Sources.NSE, Sources.of("https://www.nseindia.com/api/allIndices"));
        assertEquals(Sources.NSE, Sources.of("https://nsearchives.nseindia.com/content/x.csv"));
        assertEquals(Sources.BSE, Sources.of("https://api.bseindia.com/BseIndiaAPI/api/DefaultData/w"));
        assertEquals(Sources.METEO, Sources.of("https://geocoding-api.open-meteo.com/v1/search"));
        assertEquals(Sources.ERAPI, Sources.of("https://open.er-api.com/v6/latest/USD"));
        assertEquals(Sources.NEWS, Sources.of("https://news.google.com/rss"));
        assertEquals(Sources.WIKI, Sources.of("https://www.wikidata.org/w/api.php"));
    }
}
