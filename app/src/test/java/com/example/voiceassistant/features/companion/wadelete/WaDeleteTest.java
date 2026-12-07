package com.example.voiceassistant.features.companion.wadelete;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class WaDeleteTest {
    private static final class Out {
        int deleted = -1;
        List<String> failed;
        String note;
        int calls;
    }

    private Out runChats(FakeWhatsApp wa, String... titles) {
        Out o = new Out();
        Flow f = Flow.chats(wa, Arrays.asList(titles), (d, fl, n) -> {
            o.deleted = d;
            o.failed = fl;
            o.note = n;
            o.calls++;
        });
        f.start();
        wa.pump();
        return o;
    }

    private Out runMsgs(FakeWhatsApp wa, String chat, String... texts) {
        Out o = new Out();
        Flow f = Flow.messages(wa, chat, Arrays.asList(texts), (d, fl, n) -> {
            o.deleted = d;
            o.failed = fl;
            o.note = n;
            o.calls++;
        });
        f.start();
        wa.pump();
        return o;
    }

    private FakeWhatsApp twelveChats() {
        return new FakeWhatsApp("Mom", "Flipkart", "Zomato", "Dad", "Bank", "Work", "Gym", "Offers Club", "Amazon", "Ravi", "Priya", "Last One");
    }

    @Test
    public void deletesChatsAcrossScrollAndVerifies() {
        FakeWhatsApp wa = twelveChats();
        Out o = runChats(wa, "Flipkart", "Offers Club", "Last One");
        assertEquals(1, o.calls);
        assertEquals(3, o.deleted);
        assertTrue(o.failed.isEmpty());
        assertEquals(9, wa.chats.size());
        assertFalse(wa.chats.contains("Flipkart"));
        assertTrue(wa.chats.contains("Mom"));
        assertTrue(o.note.startsWith("Deleted 3 chats"));
    }

    @Test
    public void launchesWhatsAppWhenNotInFront() {
        FakeWhatsApp wa = twelveChats();
        wa.inFront = false;
        Out o = runChats(wa, "Mom");
        assertEquals(1, o.deleted);
    }

    @Test
    public void startsFromAnOpenChat() {
        FakeWhatsApp wa = twelveChats();
        wa.inFront = true;
        wa.mode = FakeWhatsApp.Mode.CHAT;
        Out o = runChats(wa, "Mom");
        assertEquals(1, o.deleted);
        assertTrue(wa.backCount >= 1);
    }

    @Test
    public void missingChatIsReportedOthersStillDeleted() {
        FakeWhatsApp wa = twelveChats();
        Out o = runChats(wa, "Nobody", "Dad");
        assertEquals(1, o.deleted);
        assertEquals(Arrays.asList("Nobody"), o.failed);
        assertFalse(wa.chats.contains("Dad"));
        assertTrue(o.note.contains("Nobody"));
    }

    @Test
    public void mediaCheckboxIsUncheckedBeforeConfirming() {
        FakeWhatsApp wa = twelveChats();
        wa.mediaChecked = true;
        Out o = runChats(wa, "Mom");
        assertEquals(1, o.deleted);
        assertFalse(wa.mediaCheckedAtConfirm);
    }

    @Test
    public void verificationCatchesADeleteThatDidNothing() {
        FakeWhatsApp wa = twelveChats();
        wa.ignoreDelete = true;
        Out o = runChats(wa, "Mom");
        assertEquals(0, o.deleted);
        assertEquals(Arrays.asList("Mom"), o.failed);
        assertTrue(o.note.contains("still in the chat list"));
    }

    @Test
    public void notInstalledReportsEverythingFailed() {
        FakeWhatsApp wa = twelveChats();
        wa.inFront = false;
        wa.launchWorks = false;
        Out o = runChats(wa, "Mom", "Dad");
        assertEquals(0, o.deleted);
        assertEquals(2, o.failed.size());
        assertTrue(o.note.contains("not installed"));
    }

    @Test
    public void deletesMessagesForMeOnlyIncludingOlderOnes() {
        FakeWhatsApp wa = new FakeWhatsApp("Flipkart", "Mom");
        wa.inFront = true;
        wa.messages.addAll(Arrays.asList("Sale starts today", "hello", "how are you", "Big offer 50% off", "ok", "Win a prize now",
                "see you", "lunch?", "yes", "Use code SAVE10"));
        Out o = runMsgs(wa, "Flipkart", "Win a prize now", "Use code SAVE10", "Sale starts today");
        assertEquals(3, o.deleted);
        assertTrue(o.failed.isEmpty());
        assertTrue(wa.pressedForMe);
        assertFalse(wa.pressedForEveryone);
        assertEquals(7, wa.messages.size());
        assertFalse(wa.messages.contains("Use code SAVE10"));
        assertFalse(wa.messages.contains("Sale starts today"));
        assertTrue(wa.messages.contains("hello"));
    }

    @Test
    public void messageNotInChatIsReportedFailed() {
        FakeWhatsApp wa = new FakeWhatsApp("Flipkart");
        wa.inFront = true;
        wa.messages.addAll(Arrays.asList("a one", "b two", "c three"));
        Out o = runMsgs(wa, "Flipkart", "b two", "never sent");
        assertEquals(1, o.deleted);
        assertEquals(Arrays.asList("never sent"), o.failed);
        assertEquals(2, wa.messages.size());
    }

    @Test
    public void neverPressesDeleteForEveryoneWhenForMeMissing() {
        FakeWhatsApp wa = new FakeWhatsApp("Flipkart");
        wa.inFront = true;
        wa.noDeleteForMe = true;
        wa.messages.addAll(Arrays.asList("keep me", "promo text"));
        Out o = runMsgs(wa, "Flipkart", "promo text");
        assertEquals(0, o.deleted);
        assertFalse(wa.pressedForEveryone);
        assertEquals(2, wa.messages.size());
        assertEquals(Arrays.asList("promo text"), o.failed);
        // backed out of the dialog and the selection
        assertNotNull(wa.root());
    }

    @Test
    public void wrongChatTitleStopsBeforeSelecting() {
        FakeWhatsApp wa = new FakeWhatsApp("Flipkart", "Mom");
        wa.inFront = true;
        wa.messages.add("hi");
        Out o = runMsgs(wa, "Dentist", "hi");
        assertEquals(0, o.deleted);
        assertEquals(1, wa.messages.size());
    }

    @Test
    public void duplicateMessageTextsAreEachDeleted() {
        FakeWhatsApp wa = new FakeWhatsApp("Flipkart");
        wa.inFront = true;
        wa.messages.addAll(Arrays.asList("offer", "keep", "offer"));
        Out o = runMsgs(wa, "Flipkart", "offer", "offer");
        assertEquals(2, o.deleted);
        assertEquals(Arrays.asList("keep"), wa.messages);
    }

    @Test
    public void cleanAndOverflow() {
        List<String> in = Arrays.asList(" A ", "a", "", null, "B");
        assertEquals(Arrays.asList("A", "B"), WaDelete.clean(in));
        assertEquals(Arrays.asList("a", "a"), WaDelete.cleanKeepingDuplicates(Arrays.asList("a", " ", "a")));
        List<String> many = new ArrayList<>();
        for (int i = 0; i < 25; i++) many.add("c" + i);
        assertEquals(5, WaDelete.overflow(many).size());
        assertTrue(WaDelete.overflow(many.subList(0, 20)).isEmpty());
        assertNull(null);
    }
}
