package com.example.voiceassistant.features.companion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.companion.store.MsgRecord;
import com.example.voiceassistant.features.companion.store.Source;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class FeatureTest {
    @Test
    public void generalPhrasesWaitForCompanionMode() {
        CompanionFeature f = new CompanionFeature();
        Companion.modeHint = false;
        assertFalse(f.matches("what's new"));
        assertFalse(f.matches("any new messages"));
        assertTrue(f.matches("companion report"));
        assertTrue(f.matches("what came on gmail"));
        assertTrue(f.matches("turn on companion mode"));
        assertTrue(f.matches("show my promotional messages"));
        Companion.modeHint = true;
        assertTrue(f.matches("what's new"));
        assertTrue(f.matches("any new messages"));
        assertFalse(f.matches("any new whatsapp messages"));
        Companion.modeHint = false;
        assertEquals("companion", f.id());
        assertTrue(f.overridesBuiltIns());
    }

    @Test
    public void resolveUsesTheSavedSpelling() {
        List<MsgRecord> saved = new ArrayList<>();
        saved.add(new MsgRecord("1", Source.SMS, "", "VM-FLIPKR", "VM-FLIPKR", "x", 1, "k", 0));
        saved.add(new MsgRecord("2", Source.WHATSAPP, "", "Flipkart", "Flipkart", "x", 2, "k", 0));
        assertEquals("Flipkart", CompanionFeature.resolve("flipkart", saved));
        assertEquals("Swiggy", CompanionFeature.resolve("swiggy", saved));
        assertEquals("Flipkart Offers", CompanionFeature.resolve("flipkart offers", saved));
    }

    @Test
    public void readSessionHandsOutThreeAtATime() {
        List<MsgRecord> l = new ArrayList<>();
        for (int i = 0; i < 7; i++) l.add(new MsgRecord("i" + i, Source.SMS, "", "S", "S", "m" + i, i, "k", 0));
        Companion.openSession(l);
        assertTrue(Companion.sessionOpen());
        assertEquals(3, Companion.takeNext(3).size());
        assertEquals(4, Companion.remaining());
        assertEquals("m2", Companion.lastRead().text);
        Companion.takeNext(3);
        assertEquals(1, Companion.takeNext(3).size());
        assertFalse(Companion.sessionOpen());
    }
}
