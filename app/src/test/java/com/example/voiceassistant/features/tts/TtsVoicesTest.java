package com.example.voiceassistant.features.tts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TtsVoicesTest {
    @Test
    public void catalogIncludesTamilEnglishAndIndianLanguagesWithHttpsUrls() {
        assertNotNull(TtsVoiceCatalog.defaultForLanguage("ta"));
        assertNotNull(TtsVoiceCatalog.defaultForLanguage("en"));
        assertNotNull(TtsVoiceCatalog.defaultForLanguage("hi"));
        assertNotNull(TtsVoiceCatalog.defaultForLanguage("kn"));
        assertNotNull(TtsVoiceCatalog.defaultForLanguage("gu"));
        assertNotNull(TtsVoiceCatalog.defaultForLanguage("pa"));
        for (TtsVoice v : TtsVoiceCatalog.ALL) {
            assertTrue("HTTPS required: " + v.modelUrl, v.modelUrl.startsWith("https://"));
            assertTrue("HTTPS required: " + v.tokensUrl, v.tokensUrl.startsWith("https://"));
            assertTrue(v.modelBytes > 10_000_000L);
            assertTrue(v.tokensBytes > 100L);
        }
    }

    @Test
    public void spokenLanguageMatchingPicksExpectedVoice() {
        assertEquals("ta_in_mms", TtsVoiceCatalog.fromSpokenName("download tamil neural voice").id);
        assertEquals("en_us_lessac_high", TtsVoiceCatalog.fromSpokenName("download english neural voice").id);
        assertEquals("en_gb_aru_medium", TtsVoiceCatalog.fromSpokenName("download male english voice").id);
        assertEquals("hi_in_priyamvada_medium", TtsVoiceCatalog.fromSpokenName("download hindi voice").id);
        assertEquals("kn_in_mms", TtsVoiceCatalog.fromSpokenName("download kannada voice").id);
        assertNull(TtsVoiceCatalog.fromSpokenName("download neural voice"));
    }

    @Test
    public void featureMatchesOwnCommandsAndSkipsNeighbors() {
        TtsVoicesFeature f = new TtsVoicesFeature();
        assertTrue(f.matches("open neural voices"));
        assertTrue(f.matches("download tamil neural voice"));
        assertTrue(f.matches("neural voice status"));
        assertTrue(f.matches("use neural voice"));
        assertTrue(f.matches("use system voice"));

        assertFalse(f.matches("install tamil voice"));
        assertFalse(f.matches("use a female voice"));
        assertFalse(f.matches("download the ai"));
    }
}
