package com.example.voiceassistant.features.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class RadioQueryTest {

    @Test
    public void brands() {
        RadioQuery.Plan p = RadioQuery.plan("radio mirchi");
        assertEquals("name=mirchi&countrycode=IN", p.searches.get(0));
        assertEquals("Radio Mirchi", p.label);

        p = RadioQuery.plan("hello fm");
        assertEquals("name=hello%20fm&countrycode=IN", p.searches.get(0));

        p = RadioQuery.plan("bbc world service");
        assertEquals("name=bbc%20world%20service", p.searches.get(0));

        p = RadioQuery.plan("hello fm chennai");
        assertEquals("name=hello%20fm%20chennai&countrycode=IN", p.searches.get(0));
    }

    @Test
    public void languageAndDefault() {
        RadioQuery.Plan p = RadioQuery.plan("tamil fm");
        assertEquals("language=tamil&countrycode=IN", p.searches.get(0));
        assertEquals("Tamil radio", p.label);

        p = RadioQuery.plan("the radio");
        assertEquals("language=tamil&countrycode=IN", p.searches.get(0));

        p = RadioQuery.plan("");
        assertEquals("language=tamil&countrycode=IN", p.searches.get(0));

        p = RadioQuery.plan("tamil news radio");
        assertEquals("language=tamil&tag=news&countrycode=IN", p.searches.get(0));

        p = RadioQuery.plan("english news");
        assertEquals("language=english&tag=news", p.searches.get(0));
    }

    @Test
    public void unknownName() {
        RadioQuery.Plan p = RadioQuery.plan("kiss fm");
        assertEquals("name=kiss%20fm", p.searches.get(0));
        assertTrue(p.searches.contains("name=kiss"));
    }

    @Test
    public void plainHttpOnlyForAllowedStreamHosts() {
        // Review S7: the phone allows cleartext only for the hosts in network_security_config.xml, asked per host.
        List<RadioQuery.Station> found = Arrays.asList(
                new RadioQuery.Station("1", "MSV FM", "http://stream.zeno.fm/abc", "MP3", false, "IN"),
                new RadioQuery.Station("2", "Odd FM", "http://unknown.example/live", "MP3", false, "IN"),
                new RadioQuery.Station("3", "Secure FM", "https://any.example/live", "MP3", false, "IN"));
        List<RadioQuery.Station> got = RadioQuery.pick(found, h -> h.equals("stream.zeno.fm"), 10);
        assertEquals(2, got.size());
        assertEquals("1", got.get(0).uuid);
        assertEquals("3", got.get(1).uuid);
        assertEquals("stream.zeno.fm", RadioQuery.host("http://Stream.Zeno.fm:80/abc"));
        assertEquals("", RadioQuery.host("not a url"));
    }

    @Test
    public void pickFiltersAndOrders() {
        List<RadioQuery.Station> found = Arrays.asList(
                new RadioQuery.Station("1", "Hello FM Chennai", "http://a/1", "AAC", false, "IN"),
                new RadioQuery.Station("2", "AIR Kodai", "https://air/x.m3u8", "AAC", true, "IN"),
                new RadioQuery.Station("3", "Tamil Sun FM", "https://b/2", "MP3", false, "IN"),
                new RadioQuery.Station("4", "Tamil Sun FM", "https://b/3", "MP3", false, "IN"),
                new RadioQuery.Station("5", "Empty", "", "MP3", false, "IN"));
        List<RadioQuery.Station> secure = RadioQuery.pick(found, false, 10);
        assertEquals(2, secure.size());
        assertEquals("3", secure.get(0).uuid); // direct stream before HLS
        assertEquals("2", secure.get(1).uuid);

        List<RadioQuery.Station> all = RadioQuery.pick(found, true, 10);
        assertEquals(3, all.size());
        assertEquals("1", all.get(0).uuid);
        assertEquals(1, RadioQuery.pick(found, true, 1).size());
    }

    @Test
    public void spokenNames() {
        assertEquals("BBC World Service", RadioQuery.spokenName("BBC World Service (128k)"));
        assertEquals("Tube Tamil FM Radio டியூப் தமிழ் எஃப்.எம",
                RadioQuery.spokenName("Tube Tamil FM Radio டியூப் தமிழ் எஃப்.எம"));
        assertEquals("AIR Kodai FM", RadioQuery.spokenName("AIR KODAI FM"));
        assertEquals("90's Tamil Melodies", RadioQuery.spokenName("90's Tamil Melodies ★"));
    }

    @Test
    public void stepAndDuck() {
        assertEquals(1, RadioQuery.step(0, 3, true));
        assertEquals(0, RadioQuery.step(2, 3, true));
        assertEquals(2, RadioQuery.step(0, 3, false));
        assertEquals(-1, RadioQuery.step(0, 1, true));
        assertTrue(RadioQuery.shouldDuck("LISTENING"));
        assertTrue(RadioQuery.shouldDuck("BUSY"));
        assertFalse(RadioQuery.shouldDuck("WAKE"));
        assertFalse(RadioQuery.shouldDuck("PAUSED"));
    }
}
