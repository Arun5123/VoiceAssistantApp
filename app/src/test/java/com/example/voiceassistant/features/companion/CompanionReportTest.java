package com.example.voiceassistant.features.companion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.companion.store.MsgRecord;
import com.example.voiceassistant.features.companion.store.Source;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class CompanionReportTest {
    private static int seq;

    static MsgRecord rec(Source s, String account, String sender, String thread, String text, long t) {
        return new MsgRecord("id" + (seq++), s, account, sender, thread, text, t, "k", 0);
    }

    private static List<MsgRecord> mixed() {
        List<MsgRecord> l = new ArrayList<>();
        l.add(rec(Source.WHATSAPP, "", "Ravi", "Ravi", "Where are you?", 1));
        l.add(rec(Source.WHATSAPP, "", "Ravi", "Ravi", "Call me", 2));
        l.add(rec(Source.WHATSAPP, "", "Amma", "Amma", "Eat food", 3));
        l.add(rec(Source.GMAIL, "arun@gmail.com", "HR Team", "Offer letter", "Offer letter\nPlease find attached", 4));
        l.add(rec(Source.GMAIL, "work@corp.com", "Jira", "Ticket 42", "Ticket 42 assigned", 5));
        l.add(rec(Source.SMS, "", "Bank", "Bank", "Salary credited", 6));
        return l;
    }

    @Test
    public void groupsBySourceAndGmailAccount() {
        String t = CompanionReport.summary(mixed(), 4, CompanionReport.Scope.NEW, false, true);
        assertTrue(t, t.startsWith("You have 6 new messages."));
        assertTrue(t, t.contains("WhatsApp, 3: Ravi 2, Amma."));
        assertTrue(t, t.contains("Gmail, arun at gmail.com, 1: HR Team."));
        assertTrue(t, t.contains("Gmail, work at corp.com, 1: Jira."));
        assertTrue(t, t.contains("SMS, 1: Bank."));
        assertTrue(t, t.endsWith("Also 4 promotional messages, which I'm not reading."));
        assertTrue(t.indexOf("WhatsApp") < t.indexOf("Gmail") && t.indexOf("Gmail") < t.indexOf("SMS"));
    }

    @Test
    public void lockedPhoneGivesCountsNotNames() {
        String t = CompanionReport.summary(mixed(), 0, CompanionReport.Scope.NEW, false, false);
        assertFalse(t, t.contains("Ravi"));
        assertFalse(t, t.contains("Bank"));
        assertTrue(t, t.contains("WhatsApp, 3."));
    }

    @Test
    public void emptyAndPromoOnly() {
        assertEquals("Nothing new.", CompanionReport.summary(new ArrayList<>(), 0, CompanionReport.Scope.NEW, false, true));
        assertEquals("Nothing came in today.", CompanionReport.summary(new ArrayList<>(), 0, CompanionReport.Scope.TODAY, false, true));
        String t = CompanionReport.summary(new ArrayList<>(), 2, CompanionReport.Scope.NEW, false, true);
        assertEquals("Also 2 promotional messages, which I'm not reading.", t);
        assertEquals("1 message came in today. WhatsApp, 1: Ravi.",
                CompanionReport.summary(mixed().subList(0, 1), 0, CompanionReport.Scope.TODAY, false, true));
    }

    @Test
    public void tamilReport() {
        String t = CompanionReport.summary(mixed(), 1, CompanionReport.Scope.NEW, true, true);
        assertTrue(t, t.startsWith("புதிய செய்திகள் 6."));
        assertTrue(t, t.contains("வாட்ஸ்அப், 3"));
        assertTrue(t, t.contains("விளம்பர"));
    }

    @Test
    public void manySendersAreCut() {
        List<MsgRecord> l = new ArrayList<>();
        for (String n : new String[]{"A1", "B2", "C3", "D4", "E5"}) l.add(rec(Source.SMS, "", n, n, "hi", 1));
        String t = CompanionReport.summary(l, 0, CompanionReport.Scope.NEW, false, true);
        assertTrue(t, t.contains("and 2 more"));
    }

    @Test
    public void groupChatIsNamedByTheGroup() {
        List<MsgRecord> l = new ArrayList<>();
        l.add(rec(Source.WHATSAPP, "", "Kumar", "Family", "dinner at 8", 1));
        l.add(rec(Source.WHATSAPP, "", "Priya", "Family", "ok", 2));
        assertTrue(CompanionReport.summary(l, 0, CompanionReport.Scope.NEW, false, true).contains("WhatsApp, 2: Family 2."));
    }

    @Test
    public void readOrderIsSourceThenSenderThenTime() {
        List<MsgRecord> l = mixed();
        java.util.Collections.reverse(l);
        List<MsgRecord> o = CompanionReport.readOrder(l);
        assertEquals("Amma", o.get(0).sender);
        assertEquals("Ravi", o.get(1).sender);
        assertEquals("Where are you?", o.get(1).text);
        assertEquals("Call me", o.get(2).text);
        assertEquals(Source.SMS, o.get(o.size() - 1).source);
    }

    @Test
    public void readLinesAndGist() {
        assertEquals("Ravi on WhatsApp: Where are you?", CompanionReport.readLine(mixed().get(0), false));
        String mail = CompanionReport.readLine(mixed().get(3), false);
        assertTrue(mail, mail.startsWith("HR Team on Gmail, arun at gmail.com: Offer letter. Please find attached"));
        assertEquals("see link now", CompanionReport.gist("see https://bit.ly/abc now", 50));
        String g = CompanionReport.gist("one two three four five six seven eight nine ten", 20);
        assertTrue(g, g.endsWith("...") && g.length() <= 24);
    }

    @Test
    public void promoListIsSortedAndShort() {
        List<MsgRecord> l = new ArrayList<>();
        l.add(rec(Source.SMS, "", "VM-AMAZON", "VM-AMAZON", "Sale 50% off today only", 3));
        l.add(rec(Source.WHATSAPP, "", "Zomato", "Zomato", "Free delivery", 1));
        l.add(rec(Source.WHATSAPP, "", "Zomato", "Zomato", "Flat 100 off on your next order", 2));
        l.add(rec(Source.WHATSAPP, "", "Swiggy", "Swiggy", "Hungry?", 2));
        String t = CompanionReport.promoList(l, false);
        assertTrue(t, t.startsWith("4 promotional messages. WhatsApp: Swiggy, Hungry?. Zomato, 2 messages, Flat 100 off on your next order. SMS: VM-AMAZON"));
        assertEquals("", CompanionReport.promoList(new ArrayList<>(), false));
    }

    @Test
    public void promoListCutsAtEightSenders() {
        List<MsgRecord> l = new ArrayList<>();
        for (int i = 0; i < 11; i++) l.add(rec(Source.SMS, "", "S" + i, "S" + i, "offer " + i, i));
        assertTrue(CompanionReport.promoList(l, false).endsWith("And 3 more senders."));
    }
}
