package com.example.voiceassistant.features.companion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.companion.store.MsgRecord;
import com.example.voiceassistant.features.companion.store.Source;
import com.example.voiceassistant.features.focusfilter.Importance;
import com.example.voiceassistant.services.NotificationReaderService;
import com.example.voiceassistant.services.NotificationReaderService.Item;
import com.example.voiceassistant.services.NotificationReaderService.Message;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class CaptureTest {
    private static final Importance.Book CONTACTS = s -> s.equals("Ravi") || s.equals("Amma");

    private static Item item(String pkg, String title, String text, List<Message> msgs, String convo, boolean group) {
        return NotificationReaderService.testItem("key-" + pkg, pkg, "App", title, text, 1000L, msgs, convo, group);
    }

    @Test
    public void whatsAppConversationGivesTheirMessagesNotMine() {
        List<Message> msgs = Arrays.asList(new Message("Ravi", "Where are you?", 100, false), new Message("", "On my way", 150, true),
                new Message("Ravi", "Hurry", 200, false));
        Capture.Result r = Capture.fromItem(item("com.whatsapp", "Ravi", "Hurry", msgs, "", false), "", CONTACTS);
        assertEquals(2, r.records.size());
        assertTrue(r.exactTime);
        MsgRecord a = r.records.get(0);
        assertEquals(Source.WHATSAPP, a.source);
        assertEquals("Ravi", a.sender);
        assertEquals("Ravi", a.thread);
        assertEquals(100, a.timeMillis);
        assertEquals("key-com.whatsapp", a.notifKey);
        assertTrue(a.has(MsgRecord.IMPORTANT));
        assertFalse(a.has(MsgRecord.PROMO));
    }

    @Test
    public void groupMessagesKeepTheGroupAsThread() {
        List<Message> msgs = Collections.singletonList(new Message("Kumar", "dinner at 8", 100, false));
        MsgRecord m = Capture.fromItem(item("com.whatsapp", "Family", "dinner", msgs, "Family", true), "", CONTACTS).records.get(0);
        assertEquals("Family", m.thread);
        assertEquals("Kumar", m.sender);
        assertFalse(m.has(MsgRecord.IMPORTANT)); // groups wait
    }

    @Test
    public void businessWhatsAppIsItsOwnSource() {
        List<Message> msgs = Collections.singletonList(new Message("Zomato", "Flat 50% off, shop now", 100, false));
        MsgRecord m = Capture.fromItem(item("com.whatsapp.w4b", "Zomato", "x", msgs, "", false), "", CONTACTS).records.get(0);
        assertEquals(Source.WHATSAPP_BUSINESS, m.source);
        assertTrue(m.has(MsgRecord.PROMO));
    }

    @Test
    public void gmailKeepsAccountSenderAndSubject() {
        Item it = item("com.google.android.gm", "HR Team", "Offer letter\nPlease find attached", Collections.emptyList(), "", false);
        MsgRecord m = Capture.fromItem(it, " arun@gmail.com ", CONTACTS).records.get(0);
        assertEquals(Source.GMAIL, m.source);
        assertEquals("arun@gmail.com", m.account);
        assertEquals("HR Team", m.sender);
        assertEquals("Offer letter", m.thread);
        assertTrue(m.text.contains("Please find attached"));
        assertFalse(Capture.fromItem(it, "", CONTACTS).exactTime);
    }

    @Test
    public void newsletterMailIsPromo() {
        Item it = item("com.google.android.gm", "Myntra", "Big Billion sale\n50% off, unsubscribe", Collections.emptyList(), "", false);
        assertTrue(Capture.fromItem(it, "a@b.com", CONTACTS).records.get(0).has(MsgRecord.PROMO));
    }

    @Test
    public void otherMailAppAndSms() {
        Item mail = item("com.microsoft.office.outlook", "Boss", "Meeting moved", Collections.emptyList(), "", false);
        assertEquals(Source.OTHER_MAIL, Capture.fromItem(mail, "me@corp.com", CONTACTS).records.get(0).source);
        Item sms = item("com.google.android.apps.messaging", "VM-AMAZON", "Sale 50% off today. Shop now", Collections.emptyList(), "", false);
        MsgRecord m = Capture.fromItem(sms, "", CONTACTS).records.get(0);
        assertEquals(Source.SMS, m.source);
        assertEquals("", m.account);
        assertTrue(m.has(MsgRecord.PROMO));
    }

    @Test
    public void otpTextIsHidden() {
        Item sms = item("com.google.android.apps.messaging", "VM-HDFCBK", "123456 is your OTP for login. Do not share", Collections.emptyList(), "", false);
        MsgRecord m = Capture.fromItem(sms, "", CONTACTS).records.get(0);
        assertEquals(Capture.HIDDEN_CODE, m.text);
        assertFalse(m.text.contains("123456"));
        assertTrue(m.has(MsgRecord.IMPORTANT));
    }

    @Test
    public void rollUpsAndOtherAppsAreSkipped() {
        assertTrue(Capture.fromItem(item("com.google.android.gm", "Gmail", "3 new messages", Collections.emptyList(), "", false), "a@b.com", CONTACTS).records.isEmpty());
        assertTrue(Capture.fromItem(item("com.whatsapp", "WhatsApp", "2 messages from 2 chats", Collections.emptyList(), "", false), "", CONTACTS).records.isEmpty());
        assertTrue(Capture.fromItem(item("com.spotify.music", "Song", "Now playing", Collections.emptyList(), "", false), "", CONTACTS).records.isEmpty());
        assertTrue(Capture.fromItem(null, "", CONTACTS).records.isEmpty());
        List<Message> mine = Collections.singletonList(new Message("", "ok", 1, true));
        assertTrue(Capture.fromItem(item("com.whatsapp", "Ravi", "ok", mine, "", false), "", CONTACTS).records.isEmpty());
    }

    @Test
    public void telegramIsOther() {
        Item it = item("org.telegram.messenger", "Sam", "hey", Collections.emptyList(), "", false);
        assertEquals(Source.OTHER, Capture.fromItem(it, "", CONTACTS).records.get(0).source);
    }

    @Test
    public void smsFromReceiver() {
        MsgRecord m = Capture.fromSms("VM-HDFCBK", "Rs 500 debited from a/c XX1234", 5, CONTACTS);
        assertEquals(Source.SMS, m.source);
        assertEquals("VM-HDFCBK", m.sender);
        assertEquals(5, m.timeMillis);
        assertTrue(Capture.fromSms("x", "  ", 1, CONTACTS) == null);
        List<MsgRecord> none = new ArrayList<>();
        assertTrue(none.isEmpty());
    }
}
