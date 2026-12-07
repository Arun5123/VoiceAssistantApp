package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;

/** Batch 12: what the gate lets through and what it stops; the counter and the report; the redactor. */
public class OutboundGuardTest {
    @Before
    @After
    public void clean() {
        OutboundGuard.resetForTest();
        Secrets.clearPrivate();
        Redactor.setReleaseForTest(null);
    }

    private static String enc(String s) {
        return com.example.voiceassistant.answers.Http.enc(s);
    }

    @Test
    public void everyExistingClientAddressStillPasses() {
        String[] ok = {
                "https://api.open-meteo.com/v1/forecast?latitude=13.08&longitude=80.27&current=temperature_2m&timezone=auto",
                "https://geocoding-api.open-meteo.com/v1/search?count=1&language=en&name=" + enc("chennai"),
                "https://en.wikipedia.org/w/api.php?action=query&list=search&format=json&utf8=1&srlimit=3&srsearch=" + enc("what is a cvv"),
                "https://en.wikipedia.org/w/api.php?action=query&prop=extracts&exintro=1&explaintext=1&titles=" + enc("Albert Einstein"),
                "https://www.wikidata.org/w/api.php?action=wbsearchentities&search=" + enc("APJ Abdul Kalam") + "&language=en&format=json",
                "https://news.google.com/rss/search?q=" + enc("chennai floods") + "&hl=en-IN&gl=IN&ceid=IN:en",
                "https://api.stackexchange.com/2.3/search/advanced?order=desc&sort=relevance&site=stackoverflow&q=" + enc("java nullpointerexception pin 13"),
                "https://query1.finance.yahoo.com/v8/finance/chart/TCS.NS?range=5d&interval=1d&period1=1699999999&period2=1700999999",
                "https://www.nseindia.com/api/quote-equity?symbol=INFY",
                "https://api.bseindia.com/BseIndiaAPI/api/DefaultData/w?Fdate=20261114&TDate=20261214&ddlcategorys=E&ddlindustrys=&segment=0&strSearch=S",
                "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=1&q=" + enc("Marina Beach Chennai"),
                "https://overpass-api.de/api/interpreter?data=" + enc("[out:json][timeout:10];node(around:2000,13.08,80.27)[amenity=hospital];out 5;"),
                "https://en.wikipedia.org/w/api.php?search=" + enc("PIN code of Chennai"),
                "https://en.wikipedia.org/w/api.php?search=" + enc("my pincode is 600001"),
                "https://www.google.com/search?q=" + enc("what is a CVV"),
                "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/model.task",
                "https://api.dictionaryapi.dev/api/v2/entries/en/serendipity",
                "https://api.github.com/repos/square/okhttp/releases/latest",
        };
        for (String u : ok) assertNull(u, OutboundGuard.verdict(u));
    }

    @Test
    public void secretsAreStoppedWhateverTheClient() {
        String[] bad = {
                "https://www.google.com/search?q=" + enc("my cvv is 123"),
                "https://en.wikipedia.org/w/api.php?srsearch=" + enc("my pin is 4321"),
                "https://news.google.com/rss/search?q=" + enc("otp 556677"),
                "https://api.stackexchange.com/2.3/search?q=" + enc("my password is hunter2"),
                "https://www.google.com/search?q=" + enc("my card number is 4111 1111 1111 1111"),
                "https://x.test/a?q=4111111111111111",
                "https://x.test/a?q=" + enc("aadhaar 1234 5678 9012"),
                "https://x.test/a?q=" + enc("ஓடிபி 123456"),
                "https://x.test/a?q=" + enc("en pin number 1234"),
                "https://x.test/a?token=ghp_abcdefghijklmnopqrstuvwxyz0123456789",
        };
        for (String u : bad) assertEquals(u, OutboundGuard.SECRET, OutboundGuard.verdict(u));
        assertEquals(OutboundGuard.SCHEME, OutboundGuard.verdict("file:///etc/passwd"));
        assertEquals(OutboundGuard.SCHEME, OutboundGuard.verdict("ftp://x.test/a"));
        assertEquals(OutboundGuard.SCHEME, OutboundGuard.verdict(null));
    }

    @Test
    public void privateValuesAndSmsWordsDoNotLeave() {
        Secrets.addPrivate("+91 98765 43210");
        Secrets.addPrivate("me@example.com");
        Secrets.addPrivate("netflix login");
        assertEquals(OutboundGuard.PRIVATE, OutboundGuard.verdict("https://x.test/s?q=" + enc("who owns 9876543210")));
        assertEquals(OutboundGuard.PRIVATE, OutboundGuard.verdict("https://x.test/s?q=" + enc("me@example.com")));
        assertEquals(OutboundGuard.PRIVATE, OutboundGuard.verdict("https://x.test/s?q=" + enc("my netflix login")));
        OutboundGuard.noteSms("Dear customer, your account XX1234 is debited with Rs 5000 on 14-11-2026 at Amazon");
        assertEquals(OutboundGuard.SMS_TEXT, OutboundGuard.verdict("https://x.test/s?q=" + enc("your account XX1234 is debited with Rs 5000")));
        assertNull(OutboundGuard.verdict("https://x.test/s?q=" + enc("what is a debit card")));
    }

    @Test
    public void blockedOpenThrowsAnIOExceptionAndCounts() {
        OutboundGuard.resetCounts();
        try {
            OutboundGuard.open("https://www.google.com/search?q=" + enc("my cvv is 123"));
            throw new AssertionError("should have been blocked");
        } catch (OutboundGuard.Blocked e) {
            assertEquals(OutboundGuard.SECRET, e.reason);
            assertTrue(e instanceof IOException);
            assertFalse("no content in the message", e.getMessage().contains("123"));
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        assertEquals(1, OutboundGuard.blockedCount());
    }

    @Test
    public void allowedOpenCountsTheHostNotTheQuery() throws IOException {
        OutboundGuard.resetCounts();
        OutboundGuard.open("https://en.wikipedia.org/w/api.php?srsearch=" + enc("cats")).disconnect();
        OutboundGuard.open("https://en.wikipedia.org/w/api.php?srsearch=" + enc("dogs")).disconnect();
        OutboundGuard.open("https://api.open-meteo.com/v1/forecast?latitude=1").disconnect();
        assertEquals(3, OutboundGuard.totalCount());
        assertEquals(Integer.valueOf(2), OutboundGuard.hostCounts().get("en.wikipedia.org"));
        String report = OutboundGuard.report(false);
        assertTrue(report, report.contains("en.wikipedia.org 2"));
        assertFalse("no content", report.contains("cats") || report.contains("dogs"));
        assertTrue(OutboundGuard.report(true).matches(".*[\\u0B80-\\u0BFF].*"));
    }

    @Test
    public void emptyReportSaysNothingLeft() {
        OutboundGuard.resetCounts();
        String r = OutboundGuard.report(false);
        assertTrue(r, r.contains("none so far"));
        assertTrue("speech recognition is named, not claimed private", r.contains("Google"));
    }

    @Test
    public void hostParsing() {
        assertEquals("a.b.com", OutboundGuard.hostOf("https://A.b.com:8080/x?y=1"));
        assertEquals("a.com", OutboundGuard.hostOf("http://user:pw@a.com/x"));
        assertEquals("a.com", OutboundGuard.hostOf("https://a.com?x=1"));
    }

    @Test
    public void redactorMasksInDebugAndCountsInRelease() {
        Redactor.setReleaseForTest(false);
        assertEquals(Secrets.HIDDEN, Redactor.text("my cvv is 123"));
        assertEquals("what is the time", Redactor.text("what is the time"));
        assertEquals("mail [email] now", Redactor.text("mail me@example.com now"));
        assertEquals("call [number]", Redactor.text("call 9876543210"));
        assertEquals("see en.wikipedia.org/...", Redactor.text("see https://en.wikipedia.org/wiki/Cat?x=1"));
        assertEquals("en.wikipedia.org/...", Redactor.url("https://en.wikipedia.org/w/api.php?srsearch=secret"));
        Redactor.setReleaseForTest(true);
        assertEquals("[4 words]", Redactor.text("what is the time"));
        assertEquals("[5 words]", Redactor.text("my cvv is one two"));
        assertEquals("IOException", Redactor.error(new IOException("Unable to resolve https://x?q=private")));
        Redactor.setReleaseForTest(false);
        assertEquals("null", Redactor.text(null));
        Secrets.addPrivate("netflix login");
        assertEquals(Secrets.HIDDEN, Redactor.text("what is my netflix login"));
    }
}
