package com.example.voiceassistant.features.companion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.companion.store.AesSealer;
import com.example.voiceassistant.features.companion.store.MsgRecord;
import com.example.voiceassistant.features.companion.store.Source;

import org.junit.Test;

import java.io.File;
import java.nio.file.Files;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

public class PromoRulesTest {
    private static MsgRecord rec(Source s, String sender, String thread, int labels) {
        return new MsgRecord("x", s, "", sender, thread, "hello", 1, "k", labels);
    }

    @Test
    public void userLabelWinsOverTheAutomaticOne() {
        PromoRules r = new PromoRules();
        MsgRecord autoPromo = rec(Source.SMS, "VM-AMAZON", "VM-AMAZON", MsgRecord.PROMO);
        MsgRecord person = rec(Source.WHATSAPP, "Flipkart Anna", "Flipkart Anna", 0);
        assertTrue(r.isPromo(autoPromo));
        assertFalse(r.isPromo(person));
        r.set("Flipkart", true);
        assertTrue(r.isPromo(person));
        r.set("VM-AMAZON", false);
        assertFalse(r.isPromo(autoPromo));
        assertEquals(Boolean.FALSE, r.verdict(autoPromo));
    }

    @Test
    public void noRuleMeansNoVerdict() {
        PromoRules r = new PromoRules();
        assertNull(r.verdict(rec(Source.SMS, "Bank", "Bank", 0)));
        assertFalse(r.set("  ", true));
    }

    @Test
    public void wholeWordsAndLongestNameWin() {
        PromoRules r = new PromoRules();
        r.set("Mart", true);
        assertTrue(r.isPromo(rec(Source.SMS, "D Mart", "D Mart", 0)));
        assertFalse(r.isPromo(rec(Source.SMS, "Martin", "Martin", 0)));
        r.set("D Mart", false);
        assertFalse(r.isPromo(rec(Source.SMS, "D Mart", "D Mart", 0)));
    }

    @Test
    public void groupMessagesAreLabelledByTheGroup() {
        MsgRecord m = rec(Source.WHATSAPP, "Kumar", "Offers Group", 0);
        assertEquals("Offers Group", PromoRules.keyOf(m));
        assertEquals("Ravi", PromoRules.keyOf(rec(Source.WHATSAPP, "Ravi", "Ravi", 0)));
        assertEquals("HR", PromoRules.keyOf(rec(Source.GMAIL, "HR", "Subject", 0)));
        PromoRules r = new PromoRules();
        r.set("Offers Group", true);
        assertTrue(r.isPromo(m));
    }

    @Test
    public void clearForgetsTheLabel() {
        PromoRules r = new PromoRules();
        r.set("Flipkart", true);
        assertTrue(r.clear("flipkart"));
        assertNull(r.verdict(rec(Source.SMS, "Flipkart", "Flipkart", 0)));
    }

    @Test
    public void savedEncryptedAndReloaded() {
        try {
            KeyGenerator g = KeyGenerator.getInstance("AES");
            g.init(256);
            SecretKey key = g.generateKey();
            File dir = Files.createTempDirectory("promo").toFile();
            File f = new File(dir, "promo.bin");
            AesSealer sealer = new AesSealer(() -> key);
            PromoRules a = new PromoRules(f, sealer);
            a.set("Flipkart", true);
            a.set("Mom", false);
            String raw = new String(Files.readAllBytes(f.toPath()), java.nio.charset.StandardCharsets.ISO_8859_1);
            assertFalse(raw.toLowerCase().contains("flipkart"));
            PromoRules b = new PromoRules(f, sealer);
            assertTrue(b.isPromo(rec(Source.SMS, "Flipkart", "Flipkart", 0)));
            assertFalse(b.isPromo(rec(Source.SMS, "Mom", "Mom", MsgRecord.PROMO)));
            assertEquals(1, b.promoNames().size());
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }
}
