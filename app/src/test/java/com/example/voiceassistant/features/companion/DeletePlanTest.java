package com.example.voiceassistant.features.companion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.example.voiceassistant.features.companion.store.MsgRecord;
import com.example.voiceassistant.features.companion.store.Source;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class DeletePlanTest {
    private static MsgRecord rec(Source s, String sender, String thread, String text, int labels) {
        return new MsgRecord(sender + text, s, "", sender, thread, text, 1, "k" + sender, labels);
    }

    /** Records every call and answers at once. */
    static final class Fake implements Deleter {
        final List<String> calls = new ArrayList<>();
        boolean failAll;
        List<String> failTitles = new ArrayList<>();

        @Override
        public void deleteChats(Context ctx, List<String> titles, boolean business, Done done) {
            calls.add("chats" + (business ? "-biz" : "") + titles);
            done.done(failAll ? 0 : titles.size() - failTitles.size(), failAll ? titles : failTitles, "");
        }

        @Override
        public void deleteMessages(Context ctx, String chat, List<String> texts, boolean business, Done done) {
            calls.add("msgs" + (business ? "-biz" : "") + ":" + chat + texts);
            done.done(failAll ? 0 : texts.size(), failAll ? texts : new ArrayList<>(), "");
        }
    }

    @Test
    public void wholePromoChatIsDeletedAsAChatOthersMessageByMessage() {
        PromoRules rules = new PromoRules();
        MsgRecord z1 = rec(Source.WHATSAPP, "Zomato", "Zomato", "Free delivery", MsgRecord.PROMO);
        MsgRecord z2 = rec(Source.WHATSAPP, "Zomato", "Zomato", "Flat 100 off", MsgRecord.PROMO);
        MsgRecord rPromo = rec(Source.WHATSAPP, "Ravi", "Ravi", "Buy this bike, 50% off", MsgRecord.PROMO);
        MsgRecord rReal = rec(Source.WHATSAPP, "Ravi", "Ravi", "Where are you?", 0);
        MsgRecord g = rec(Source.WHATSAPP, "Kumar", "Deals Group", "Loot sale", MsgRecord.PROMO);
        MsgRecord b = rec(Source.WHATSAPP_BUSINESS, "Shop", "Shop", "Diwali offer", MsgRecord.PROMO);
        MsgRecord sms = rec(Source.SMS, "VM-AMZ", "VM-AMZ", "Sale", MsgRecord.PROMO);
        MsgRecord mail = rec(Source.GMAIL, "Myntra", "Sale", "Sale\n50% off", MsgRecord.PROMO);
        List<MsgRecord> promos = Arrays.asList(z1, z2, rPromo, g, b, sms, mail);
        List<MsgRecord> all = Arrays.asList(z1, z2, rPromo, rReal, g, b, sms, mail);
        DeletePlan plan = DeletePlan.build(promos, all, rules);
        assertEquals(2, plan.chats.size()); // Zomato, and the business chat
        assertEquals("Zomato", plan.chats.get(0).title);
        assertFalse(plan.chats.get(0).business);
        assertTrue(plan.chats.get(1).business);
        assertEquals(2, plan.messages.size()); // Ravi (only the promo message) and the group
        assertEquals("Ravi", plan.messages.get(0).title);
        assertEquals(1, plan.messages.get(0).texts().size());
        assertEquals("Deals Group", plan.messages.get(1).title);
        assertEquals(2, plan.hideOnly.size());
        assertTrue(plan.touchesWhatsApp());
        DeletePlan noWa = plan.withoutWhatsApp(); // batch 15: WhatsApp delete switched off
        assertFalse(noWa.touchesWhatsApp());
        assertEquals(2, noWa.hideOnly.size());
    }

    @Test
    public void ownerLabelledChatCountsAsWholePromoEvenIfAutoLabelSaidNo() {
        PromoRules rules = new PromoRules();
        rules.set("Anna Stores", true);
        MsgRecord a = rec(Source.WHATSAPP, "Anna Stores", "Anna Stores", "hello", 0);
        DeletePlan plan = DeletePlan.build(Arrays.asList(a), Arrays.asList(a), rules);
        assertEquals(1, plan.chats.size());
    }

    @Test
    public void runnerDeletesAndReportsAndHidesTheRest() {
        PromoRules rules = new PromoRules();
        MsgRecord z = rec(Source.WHATSAPP, "Zomato", "Zomato", "Free delivery", MsgRecord.PROMO);
        MsgRecord rP = rec(Source.WHATSAPP, "Ravi", "Ravi", "50% off bike", MsgRecord.PROMO);
        MsgRecord rR = rec(Source.WHATSAPP, "Ravi", "Ravi", "Where are you?", 0);
        MsgRecord sms = rec(Source.SMS, "VM-AMZ", "VM-AMZ", "Sale", MsgRecord.PROMO);
        DeletePlan plan = DeletePlan.build(Arrays.asList(z, rP, sms), Arrays.asList(z, rP, rR, sms), rules);
        Fake fake = new Fake();
        DeleteRunner.Outcome[] got = new DeleteRunner.Outcome[1];
        DeleteRunner.run(null, fake, plan, o -> got[0] = o);
        assertEquals(Arrays.asList("chats[Zomato]", "msgs:Ravi[50% off bike]"), fake.calls);
        assertEquals(1, got[0].chatsDeleted);
        assertEquals(1, got[0].messagesDeleted);
        assertEquals(3, got[0].gone.size());
        assertEquals(1, got[0].hidden);
        String say = DeleteRunner.speak(got[0], false);
        assertTrue(say, say.contains("Deleted 1 chat and 1 message on WhatsApp."));
        assertTrue(say, say.contains("stay in their own apps"));
    }

    @Test
    public void failuresAreReportedAndNotMarkedGone() {
        PromoRules rules = new PromoRules();
        MsgRecord z = rec(Source.WHATSAPP, "Zomato", "Zomato", "Free delivery", MsgRecord.PROMO);
        DeletePlan plan = DeletePlan.build(Arrays.asList(z), Arrays.asList(z), rules);
        Fake fake = new Fake();
        fake.failAll = true;
        DeleteRunner.Outcome[] got = new DeleteRunner.Outcome[1];
        DeleteRunner.run(null, fake, plan, o -> got[0] = o);
        assertTrue(got[0].gone.isEmpty());
        assertEquals(Arrays.asList("Zomato"), got[0].failed);
        assertTrue(DeleteRunner.speak(got[0], false).contains("couldn't delete in 1 chat: Zomato"));
    }

    @Test
    public void callsAreChunkedAtTwenty() {
        PromoRules rules = new PromoRules();
        List<MsgRecord> all = new ArrayList<>();
        for (int i = 0; i < 45; i++) all.add(rec(Source.WHATSAPP, "Shop" + i, "Shop" + i, "offer", MsgRecord.PROMO));
        DeletePlan plan = DeletePlan.build(all, all, rules);
        Fake fake = new Fake();
        DeleteRunner.Outcome[] got = new DeleteRunner.Outcome[1];
        DeleteRunner.run(null, fake, plan, o -> got[0] = o);
        assertEquals(3, fake.calls.size());
        assertEquals(45, got[0].chatsDeleted);
        assertEquals(3, DeletePlan.chunk(all, 20).size());
    }

    @Test
    public void nothingDeletedSaysSo() {
        assertEquals("I couldn't delete anything.", DeleteRunner.speak(new DeleteRunner.Outcome(), false));
    }
}
