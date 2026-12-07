package com.example.voiceassistant.features.missed;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class NoteDigestTest {
    @Test
    public void groupsByAppBusiestFirstWithSenders() {
        List<Report.Note> notes = new ArrayList<>();
        notes.add(new Report.Note("com.google.android.gm", "Gmail", "Bank statement"));
        notes.add(new Report.Note("com.whatsapp", "WhatsApp", "Amma"));
        notes.add(new Report.Note("com.whatsapp", "WhatsApp", "Ravi (3 messages)"));
        notes.add(new Report.Note("com.whatsapp", "WhatsApp", "amma"));
        notes.add(new Report.Note("com.whatsapp", "WhatsApp", "5 messages from 2 chats"));
        notes.add(new Report.Note("com.samsung.android.dialer", "Phone", "Missed call"));
        notes.add(new Report.Note("com.example.voiceassistant", "Jarvis", "Listening"));
        List<NoteDigest.App> apps = NoteDigest.group(notes);
        assertEquals(2, apps.size());
        assertEquals("WhatsApp", apps.get(0).name);
        assertEquals(4, apps.get(0).count);
        assertEquals(List.of("Amma", "Ravi"), apps.get(0).senders);
        assertEquals("whatsapp", apps.get(0).commandWord());
        assertEquals("Gmail", apps.get(1).name);
        assertEquals(5, NoteDigest.total(apps));
    }

    @Test
    public void nonMessagingAppsHaveNoSendersOrCommandWord() {
        List<Report.Note> notes = new ArrayList<>();
        notes.add(new Report.Note("in.swiggy.android", "Swiggy", "Your order is on the way"));
        List<NoteDigest.App> apps = NoteDigest.group(notes);
        assertTrue(apps.get(0).senders.isEmpty());
        assertNull(apps.get(0).commandWord());
    }

    @Test
    public void senderCleanup() {
        assertEquals("Family", NoteDigest.sender("Family (12 messages)", "WhatsApp"));
        assertEquals("", NoteDigest.sender("WhatsApp", "WhatsApp"));
        assertEquals("", NoteDigest.sender("3 new messages", "Messages"));
    }
}
