package com.example.voiceassistant.features.lockscreen;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.services.NotificationReaderService;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class LockedMessagesTest {

    private static List<LockedMessages.Notice> sample() {
        return Arrays.asList(
                new LockedMessages.Notice("Amma", "WhatsApp", 2, false, false),
                new LockedMessages.Notice("Ravi Kumar", "WhatsApp", 1, false, false),
                new LockedMessages.Notice("Family", "WhatsApp", 4, false, true),
                new LockedMessages.Notice("HDFC Bank", "Gmail", 1, true, false));
    }

    @Test
    public void namesThePersonAskedAbout() {
        assertEquals("amma", LockedMessages.personAskedAbout("any messages from amma"));
        assertEquals("ravi", LockedMessages.personAskedAbout("did ravi message me"));
        assertEquals("priya", LockedMessages.personAskedAbout("has priya replied"));
        assertEquals("hdfc", LockedMessages.personAskedAbout("did i get any email from hdfc"));
        assertNull(LockedMessages.personAskedAbout("did i get any emails"));
        assertNull(LockedMessages.personAskedAbout("any messages"));
        assertNull(LockedMessages.personAskedAbout("any messages from anyone"));
    }

    @Test
    public void countAndNamesNeverText() {
        String a = LockedMessages.answer("what did i miss", sample(), false);
        assertEquals("You have 7 messages: 2 from Amma, 1 from Ravi Kumar and 4 from the Family group. "
                + "Also you have one email from HDFC Bank. Unlock your phone if you'd like me to read them.", a);
        String chats = LockedMessages.answer("any messages", sample(), false);
        assertFalse(chats, chats.contains("HDFC"));
        assertTrue(a, a.contains("7 messages"));
        assertTrue(a, a.contains("2 from Amma"));
        assertTrue(a, a.contains("the Family group"));
        assertTrue(a, a.contains("HDFC Bank"));
        assertTrue(a, a.endsWith("Unlock your phone if you'd like me to read them."));
    }

    @Test
    public void askingAboutOnePerson() {
        assertEquals("Yes, 2 messages from Amma on WhatsApp. Unlock your phone and I'll read them to you.",
                LockedMessages.answer("any messages from amma", sample(), false));
        assertEquals("Yes, one message from Ravi Kumar on WhatsApp. Unlock your phone and I'll read it to you.",
                LockedMessages.answer("did ravi message me", sample(), false));
        assertEquals("Nothing new from Priya.", LockedMessages.answer("any messages from priya", sample(), false));
    }

    @Test
    public void emailQuestionsCountOnlyEmails() {
        String a = LockedMessages.answer("any emails", sample(), false);
        assertTrue(a, a.startsWith("You have one email from HDFC Bank."));
        assertFalse(a, a.contains("Amma"));
        assertEquals("No new emails.", LockedMessages.answer("any emails", Collections.emptyList(), false));
        assertEquals("No new messages.", LockedMessages.answer("any messages", Collections.emptyList(), false));
    }

    @Test
    public void manySendersAreCut() {
        List<LockedMessages.Notice> many = new ArrayList<>();
        for (String n : new String[]{"A1", "B2", "C3", "D4", "E5", "F6"}) many.add(new LockedMessages.Notice(n, "WhatsApp", 1, false, false));
        String a = LockedMessages.answer("any messages", many, false);
        assertTrue(a, a.contains("and 2 more people"));
    }

    @Test
    public void tamilAnswer() {
        String a = LockedMessages.answer("any messages from amma", sample(), true);
        assertTrue(a, a.startsWith("ஆம், Amma"));
    }

    @Test
    public void wholeWordNames() {
        assertTrue(LockedMessages.sameName("Amma ❤️", "amma"));
        assertTrue(LockedMessages.sameName("Ravi Kumar", "ravi"));
        assertFalse(LockedMessages.sameName("Ravindra", "ravi"));
    }

    @Test
    public void fromNotificationItemsKeepsChatsAndMailOnly() {
        List<NotificationReaderService.Message> msgs = Arrays.asList(
                new NotificationReaderService.Message("Ravi", "hi", 1, false),
                new NotificationReaderService.Message("Ravi", "are you there", 2, false),
                new NotificationReaderService.Message("", "yes", 3, true));
        List<NotificationReaderService.Item> items = Arrays.asList(
                NotificationReaderService.testItem("1", "com.whatsapp", "WhatsApp", "Ravi", "are you there", 2, msgs, "", false),
                NotificationReaderService.testItem("2", "com.google.android.gm", "Gmail", "HDFC Bank", "Statement", 3,
                        Collections.emptyList(), "", false),
                NotificationReaderService.testItem("3", "com.android.systemui", "System", "USB", "charging", 4,
                        Collections.emptyList(), "", false));
        List<LockedMessages.Notice> n = LockedMessages.fromItems(items);
        assertEquals(2, n.size());
        assertEquals(2, n.get(0).count);
        assertTrue(n.get(1).mail);
    }

    @Test
    public void anAppNamedInTheQuestionIsTheOnlyAppCounted() {
        // BUG-22: "any new Telegram messages" must not say "No new messages" about everything else, or count WhatsApp.
        assertEquals("Nothing new on Telegram.", LockedMessages.answer("any new telegram messages", sample(), false));
        assertTrue(LockedMessages.answer("any new whatsapp messages", sample(), false).contains("WhatsApp") || LockedMessages.answer("any new whatsapp messages", sample(), false).contains("Amma"));
    }
}
