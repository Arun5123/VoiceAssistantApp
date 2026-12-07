package com.example.voiceassistant.features.companion.wadelete;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class WaScreensTest {
    private FakeWhatsApp wa() {
        FakeWhatsApp w = new FakeWhatsApp("Mom", "Flipkart");
        w.inFront = true;
        return w;
    }

    @Test
    public void readsChatList() {
        UiNode root = wa().root();
        assertEquals(2, WaScreens.chatRows(root).size());
        assertNotNull(WaScreens.findRow(root, "flipkart"));
        assertNull(WaScreens.findRow(root, "Nobody"));
        assertFalse(WaScreens.isChatScreen(root));
        assertFalse(WaScreens.selectionMode(root));
        assertEquals(WaScreens.Dialog.NONE, WaScreens.dialog(root));
    }

    @Test
    public void selectionAndDialogsAreRecognised() {
        FakeWhatsApp w = wa();
        UiNode root = w.root();
        w.longPress(WaScreens.pressTarget(WaScreens.findRow(root, "Mom").node, true));
        root = w.root();
        assertTrue(WaScreens.selectionMode(root));
        assertEquals(1, WaScreens.selectedCount(root));
        w.click(WaScreens.deleteAction(root));
        root = w.root();
        assertEquals(WaScreens.Dialog.CHAT, WaScreens.dialog(root));
        assertNotNull(WaLabels.chooseChatConfirm(WaScreens.dialogButtons(root)));
        assertNotNull(WaScreens.mediaCheckbox(root));
    }

    @Test
    public void chatScreenBubblesAndTitle() {
        FakeWhatsApp w = wa();
        w.messages.add("hello");
        w.messages.add("offer");
        w.mode = FakeWhatsApp.Mode.CHAT;
        UiNode root = w.root();
        assertTrue(WaScreens.isChatScreen(root));
        assertTrue(WaScreens.showsTitle(root, "flipkart"));
        assertEquals(2, WaScreens.bubbles(root).size());
        assertEquals(0, WaScreens.chatRows(root).size());
    }

    @Test
    public void pressTargetClimbsToTheRowNotTheList() {
        FakeWhatsApp w = wa();
        UiNode root = w.root();
        WaScreens.Row row = WaScreens.findRow(root, "Mom");
        UiNode titleNode = row.node.children().get(0);
        assertEquals(row.node, WaScreens.pressTarget(titleNode, true));
    }
}
