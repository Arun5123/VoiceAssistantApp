package com.example.voiceassistant.features.devkit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class OnlineParseTest {
    @Test
    public void stackSearch() {
        OnlineParse.Question q = OnlineParse.firstQuestion(Samples.SO_SEARCH);
        assertNotNull(q);
        assertEquals(10846940L, q.acceptedAnswerId);
        assertEquals(10846875L, q.id);
        assertEquals(241, q.score);
        assertFalse(q.title.isEmpty());
        assertFalse(q.title.contains("&#39;") || q.title.contains("&amp;"));
        assertNull(OnlineParse.firstQuestion("{\"items\":[],\"has_more\":false}"));
        assertNull(OnlineParse.firstQuestion("<html>blocked</html>"));
        assertNull(OnlineParse.firstQuestion(null));
    }

    @Test
    public void stackAnswer() {
        OnlineParse.Answer a = OnlineParse.answer(Samples.SO_ANSWER);
        assertNotNull(a);
        assertEquals(30186, a.score);
        String prose = OnlineParse.prose(a.html, 300);
        assertFalse(prose, prose.contains("<"));
        assertFalse(prose, prose.contains("&amp;"));
        assertTrue(prose, prose.length() <= 300 && prose.length() > 20);
        String code = OnlineParse.firstCode(a.html);
        assertTrue(code, code.contains("git"));
        assertFalse(code.contains("<code>"));
        assertEquals("", OnlineParse.firstCode("<p>no code</p>"));
        assertEquals("Use it. Really.", OnlineParse.prose("<p>Use <code>it</code>. Really.</p><pre><code>x = 1\n</code></pre>", 300));
        assertEquals("x = 1 &", OnlineParse.firstCode("<pre><code>x = 1 &amp;\n</code></pre>"));
        assertNull(OnlineParse.answer("{\"items\":[]}"));
    }

    @Test
    public void statuspage() {
        OnlineParse.Status gh = OnlineParse.status(Samples.GITHUB);
        assertNotNull(gh);
        assertTrue(gh.allGood());
        assertEquals("All Systems Operational", gh.description);
        assertEquals("GitHub reports: All Systems Operational. Nothing is broken right now.", OnlineParse.statusSay("GitHub", gh).en);
        OnlineParse.Status cf = OnlineParse.status(Samples.CLOUDFLARE);
        assertNotNull(cf);
        assertFalse(cf.allGood());
        assertFalse(cf.incidents.isEmpty());
        String say = OnlineParse.statusSay("Cloudflare", cf).en;
        assertTrue(say, say.startsWith("Cloudflare reports: Partially Degraded Service. Open incident"));
        assertNull(OnlineParse.status("<html>nope</html>"));
        assertNull(OnlineParse.status(null));
        assertEquals("www.githubstatus.com", OnlineParse.statusHost("github")[0]);
        assertEquals("www.dockerstatus.com", OnlineParse.statusHost("docker hub")[0]);
        assertNull(OnlineParse.statusHost("aws"));
        assertNull(OnlineParse.statusHost("slack"));
    }
}
