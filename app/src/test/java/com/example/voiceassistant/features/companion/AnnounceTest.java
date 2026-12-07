package com.example.voiceassistant.features.companion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.companion.store.MsgRecord;
import com.example.voiceassistant.features.companion.store.Source;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class AnnounceTest {
    private static MsgRecord rec(String sender, String text, int labels) {
        return new MsgRecord("i", Source.WHATSAPP, "", sender, sender, text, 1, "k", labels);
    }

    @Test
    public void onlyImportantNonPromoAreSaid() {
        PromoRules rules = new PromoRules();
        rules.set("Flipkart", true);
        List<MsgRecord> added = new ArrayList<>();
        added.add(rec("Ravi", "hi", MsgRecord.IMPORTANT));
        added.add(rec("Flipkart", "sale", MsgRecord.IMPORTANT));
        added.add(rec("Zomato", "offer", MsgRecord.PROMO));
        added.add(rec("Group", "lol", 0));
        added.add(rec("Gone", "x", MsgRecord.IMPORTANT | MsgRecord.DELETED));
        List<MsgRecord> say = Announce.worthSaying(added, rules);
        assertEquals(1, say.size());
        assertEquals("Ravi", say.get(0).sender);
    }

    @Test
    public void quietReasonsAllSilenceIt() {
        assertTrue(Announce.mayAnnounce(true, false, false, false));
        assertFalse(Announce.mayAnnounce(false, false, false, false));
        assertFalse(Announce.mayAnnounce(true, true, false, false));   // locked
        assertFalse(Announce.mayAnnounce(true, false, true, false));   // driving, DND, call, focus, night
        assertFalse(Announce.mayAnnounce(true, false, false, true));   // the focus filter holds it
    }

    @Test
    public void lines() {
        List<MsgRecord> one = new ArrayList<>();
        one.add(rec("Ravi", "Where are you?", MsgRecord.IMPORTANT));
        assertEquals("New WhatsApp from Ravi: Where are you?", Announce.line(one, false));
        one.add(rec("Amma", "Eat", MsgRecord.IMPORTANT));
        assertEquals("2 new important messages, from Ravi, Amma.", Announce.line(one, false));
        List<MsgRecord> otp = new ArrayList<>();
        otp.add(new MsgRecord("i", Source.SMS, "", "VM-HDFCBK", "VM-HDFCBK", Capture.HIDDEN_CODE, 1, "k", MsgRecord.IMPORTANT));
        assertEquals("A one-time code came on SMS.", Announce.line(otp, false));
        assertEquals("", Announce.line(new ArrayList<>(), false));
    }
}
