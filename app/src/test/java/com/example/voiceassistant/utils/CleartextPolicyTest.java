package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Review S7 (2026-12-02): plain http is refused for the whole app except the radio stream hosts in
 * res/xml/network_security_config.xml, and OutboundGuard (every web lookup) accepts https only.
 */
public class CleartextPolicyTest {
    private static String read(String rel) {
        try {
            File f = new File(rel);
            if (!f.isFile()) f = new File("app", rel); // the verify routing suite runs from the repo root, Gradle from app/
            return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new AssertionError("cannot read " + rel, e);
        }
    }

    @Test
    public void manifestUsesTheConfigAndNotAppWideCleartext() {
        String m = read("src/main/AndroidManifest.xml");
        assertTrue(m.contains("android:networkSecurityConfig=\"@xml/network_security_config\""));
        assertFalse(m.contains("usesCleartextTraffic=\"true\""));
    }

    @Test
    public void configRefusesCleartextByDefaultAndAllowsOnlyStreamHosts() {
        String x = read("src/main/res/xml/network_security_config.xml").replaceAll("(?s)<!--.*?-->", "");
        assertTrue(x.contains("<base-config cleartextTrafficPermitted=\"false\""));
        assertEquals("one allow block only", 1, x.split("cleartextTrafficPermitted=\"true\"", -1).length - 1);
        assertTrue(x.contains(">zeno.fm<"));
        // Web hosts the app calls must never get an exception (they are https; keep it that way).
        for (String web : new String[]{"radio-browser.info", "google", "wikipedia", "yahoo", "nseindia", "duckduckgo", "openstreetmap"}) {
            assertFalse(web, x.contains(web));
        }
    }

    @Test
    public void outboundGuardRefusesPlainHttp() {
        assertEquals(OutboundGuard.SCHEME, OutboundGuard.verdict("http://example.com/search?q=weather"));
        assertEquals(OutboundGuard.SCHEME, OutboundGuard.verdict("HTTP://example.com/"));
        assertEquals(OutboundGuard.SCHEME, OutboundGuard.verdict("ftp://example.com/"));
        assertEquals(null, OutboundGuard.verdict("https://example.com/search?q=weather"));
    }
}
