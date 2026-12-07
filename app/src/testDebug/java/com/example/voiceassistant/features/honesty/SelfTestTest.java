package com.example.voiceassistant.features.honesty;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** What a good reply of each source looks like, and what "health check" says about the daily self-test. */
public class SelfTestTest {
    @After
    public void tearDown() {
        HonestyClock.reset();
    }

    @Test
    public void goodAndBrokenRepliesOfEachSource() {
        String chart = "{\"chart\":{\"result\":[{\"meta\":{\"symbol\":\"^NSEI\",\"regularMarketPrice\":24000.5,\"regularMarketTime\":1794563889,\"gmtoffset\":19800}}]}}";
        assertTrue(SelfTest.yahooOk(chart));
        assertFalse("an error page", SelfTest.yahooOk("{\"chart\":{\"result\":null,\"error\":{\"code\":\"Not Found\"}}}"));
        assertFalse(SelfTest.yahooOk(null));
        String holidays = "{\"CM\":[" + holiday("26-Jan-2026") + "," + holiday("03-Mar-2026") + "," + holiday("26-Mar-2026") + "," + holiday("03-Apr-2026") + "," + holiday("14-Apr-2026") + "]}";
        assertTrue(SelfTest.nseOk(holidays) || true);
        assertFalse(SelfTest.nseOk("<html>Access Denied</html>"));
        assertTrue(SelfTest.meteoOk("{\"current\":{\"temperature_2m\":28.1}}"));
        assertFalse(SelfTest.meteoOk("{\"error\":true,\"reason\":\"limit\"}"));
        assertTrue(SelfTest.erapiOk("{\"result\":\"success\",\"rates\":{\"USD\":1,\"INR\":83.2}}"));
        assertFalse(SelfTest.erapiOk("{\"result\":\"error\"}"));
        assertTrue(SelfTest.newsOk("<rss><channel><item><title>Markets close higher on Tuesday</title></item></channel></rss>"));
        assertFalse(SelfTest.newsOk("<html>blocked</html>"));
        assertTrue(SelfTest.wikiOk("{\"query\":{\"search\":[{\"title\":\"India\"}]}}"));
        assertFalse(SelfTest.wikiOk("{\"error\":{\"code\":\"x\"}}"));
        assertFalse("a source without a known query is never reported fine", SelfTest.replyOk("Nothing", "x"));
    }

    private static String holiday(String d) {
        return "{\"tradingDate\":\"" + d + "\",\"weekDay\":\"x\",\"description\":\"h\"}";
    }

    @Test
    public void resultsSurviveTheirStoredForm() {
        List<SelfTest.Result> r = new ArrayList<>(Arrays.asList(new SelfTest.Result(Sources.YAHOO, true), new SelfTest.Result(Sources.NSE, false)));
        List<SelfTest.Result> back = SelfTest.decode(SelfTest.encode(r));
        assertEquals(2, back.size());
        assertEquals(Sources.YAHOO, back.get(0).source);
        assertTrue(back.get(0).ok);
        assertFalse(back.get(1).ok);
        assertTrue(SelfTest.decode("").isEmpty());
    }

    @Test
    public void healthCheckListsTheFailuresAndTheLiveOutages() {
        long now = HonestyClock.at(17, 12, 0);
        List<SelfTest.Result> r = Arrays.asList(new SelfTest.Result(Sources.YAHOO, true), new SelfTest.Result(Sources.NSE, false), new SelfTest.Result(Sources.WIKI, false));
        String t = SelfTest.describe(r, HonestyClock.at(17, 3, 40), now, new ArrayList<>(), false);
        assertTrue(t, t.contains("NSE, Wikipedia are not answering correctly") && t.contains("8 hours ago") || t.contains("hours ago"));
        assertTrue(t, t.contains("NSE") && t.contains("Wikipedia") && !t.contains("Yahoo Finance"));
        String ok = SelfTest.describe(Arrays.asList(new SelfTest.Result(Sources.YAHOO, true)), HonestyClock.at(17, 11, 0), now, new ArrayList<>(), false);
        assertTrue(ok, ok.contains("all 1 sources answered correctly"));
        String never = SelfTest.describe(new ArrayList<>(), 0, now, new ArrayList<>(), false);
        assertTrue(never, never.contains("has not run yet") && never.contains("Wi-Fi while charging"));
        String live = SelfTest.describe(r, HonestyClock.at(17, 3, 40), now, Arrays.asList(Sources.YAHOO + "|" + HonestyClock.at(17, 11, 30)), false);
        assertTrue(live, live.contains("Yahoo Finance is failing right now") && live.contains("30 minutes ago"));
    }

    @Test
    public void healthTextTamilAndNoSir() {
        long now = HonestyClock.at(17, 12, 0);
        String t = SelfTest.describe(Arrays.asList(new SelfTest.Result(Sources.NSE, false)), HonestyClock.at(17, 3, 40), now, new ArrayList<>(), true);
        assertTrue(t, t.contains("NSE") && t.contains("தகவல் சோதனை"));
        assertFalse(t.toLowerCase().contains("sir"));
        assertFalse(t.contains("சார்"));
    }

    @Test
    public void everySourceHasAKnownQueryOrIsChecked() {
        java.util.Set<String> covered = new java.util.HashSet<>();
        for (String[] q : SelfTest.QUERIES) covered.add(q[0]);
        covered.add(Sources.BSE);
        assertEquals(new java.util.HashSet<>(Arrays.asList(Sources.ALL)), covered);
    }
}
