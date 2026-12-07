package com.example.voiceassistant.features.companion.wadelete;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class WaLabelsTest {
    private static FakeNode btn(String label) {
        FakeNode n = FakeNode.of(label, 1000, 1100);
        n.cls = "android.widget.Button";
        n.clickable = true;
        return n;
    }

    private static List<UiNode> list(String... labels) {
        List<UiNode> out = new ArrayList<>();
        for (String l : labels) out.add(btn(l));
        return out;
    }

    @Test
    public void messageButtonIsDeleteForMeOnly() {
        UiNode b = WaLabels.chooseMessageButton(list("Delete for everyone", "Delete for me", "Cancel"));
        assertEquals("Delete for me", WaScreens.label(b));
    }

    @Test
    public void plainDeleteAcceptedOnlyWithoutEveryone() {
        assertEquals("Delete", WaScreens.label(WaLabels.chooseMessageButton(list("Cancel", "Delete"))));
        assertNull(WaLabels.chooseMessageButton(list("Delete for everyone", "Cancel", "Delete")));
        assertNull(WaLabels.chooseMessageButton(list("Delete for everyone", "Cancel")));
    }

    @Test
    public void chatConfirmButton() {
        assertEquals("Delete chat", WaScreens.label(WaLabels.chooseChatConfirm(list("Cancel", "Delete chat"))));
        assertEquals("Delete 2 chats", WaScreens.label(WaLabels.chooseChatConfirm(list("Delete 2 chats", "Cancel"))));
        assertNull(WaLabels.chooseChatConfirm(list("Block", "Report", "Cancel")));
        assertNull(WaLabels.chooseChatConfirm(list("Clear chat", "Cancel")));
        assertNull(WaLabels.chooseChatConfirm(list("Delete for everyone", "Delete", "Cancel")));
    }

    @Test
    public void forbiddenWords() {
        for (String s : new String[]{"Delete for everyone", "Clear chat", "Block", "Report", "Exit group", "Archive", "Delete for EVERYONE"}) {
            assertTrue(s, WaLabels.forbidden(s));
        }
        assertFalse(WaLabels.forbidden("Delete for me"));
        assertFalse(WaLabels.forbidden("Delete chat"));
    }

    @Test
    public void dialogTitles() {
        assertTrue(WaLabels.isChatDialogTitle("Delete this chat?"));
        assertTrue(WaLabels.isChatDialogTitle("Delete 3 chats?"));
        assertTrue(WaLabels.isMessageDialogTitle("Delete message?"));
        assertTrue(WaLabels.isMessageDialogTitle("Delete 2 messages?"));
        assertFalse(WaLabels.isMessageDialogTitle("Delete chat"));
    }

    @Test
    public void messageMatching() {
        assertTrue(WaLabels.sameMessage("Big  offer‎ today", "big offer today"));
        assertFalse(WaLabels.sameMessage("offer", "big offer today"));
        assertTrue(WaLabels.sameMessage("Big offer today and tomorrow…", "Big offer today and tomorrow only for you"));
        assertFalse(WaLabels.sameMessage("ok…", "okay then"));
        assertFalse(WaLabels.sameMessage("", ""));
    }

    @Test
    public void summaryWording() {
        assertEquals("Deleted the chat.", WaSummary.build(false, null, 1, 1, Arrays.asList(), null));
        assertTrue(WaSummary.build(true, "Flipkart", 2, 2, Arrays.asList(), null).contains("Only for you"));
        String s = WaSummary.build(false, null, 3, 1, Arrays.asList("A", "B"), "not found");
        assertTrue(s.startsWith("Deleted 1 of 3 chats."));
        assertTrue(s.contains("A, B"));
        assertTrue(WaSummary.build(false, null, 1, 0, Arrays.asList("A"), "x").startsWith("I could not delete it."));
    }
}
