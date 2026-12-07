package com.example.voiceassistant.features.companion.wadelete;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;
import java.util.TreeSet;

/** A small simulated WhatsApp (chat list, chat, selection toolbar, delete dialogs) plus a fake clock. */
final class FakeWhatsApp implements Flow.Env {
    enum Mode { LIST, CHAT }

    final List<String> chats = new ArrayList<>();
    final List<String> messages = new ArrayList<>();
    String openChat = "Flipkart";
    Mode mode = Mode.LIST;
    boolean inFront;
    boolean launchWorks = true;
    boolean mediaChecked;
    boolean mediaCheckedAtConfirm;
    /** Confirm presses do nothing (so verification must catch it). */
    boolean ignoreDelete;
    /** Message dialog offers only "Delete for everyone" and Cancel. */
    boolean noDeleteForMe;
    boolean pressedForEveryone;
    boolean pressedForMe;
    int forMeDeletes;
    int backCount;

    private String selectedChat;
    private final TreeSet<Integer> selectedMsgs = new TreeSet<>();
    private boolean chatDialog;
    private boolean msgDialog;
    private int listOffset;
    private int chatUp;
    private long clock;
    private long seq;

    private static final class Task implements Comparable<Task> {
        final long at;
        final long n;
        final Runnable r;

        Task(long at, long n, Runnable r) {
            this.at = at;
            this.n = n;
            this.r = r;
        }

        public int compareTo(Task o) {
            return at != o.at ? Long.compare(at, o.at) : Long.compare(n, o.n);
        }
    }

    private final PriorityQueue<Task> queue = new PriorityQueue<>();

    FakeWhatsApp(String... chatTitles) {
        chats.addAll(Arrays.asList(chatTitles));
    }

    void pump() {
        int guard = 0;
        while (!queue.isEmpty() && guard++ < 100000) {
            Task t = queue.poll();
            clock = Math.max(clock, t.at);
            t.r.run();
        }
    }

    public long now() { return clock; }

    public void post(Runnable r, long delayMs) {
        queue.add(new Task(clock + delayMs, seq++, r));
    }

    public boolean launch() {
        if (!launchWorks) return false;
        inFront = true;
        return true;
    }

    public void back() {
        backCount++;
        if (chatDialog || msgDialog) {
            chatDialog = false;
            msgDialog = false;
        } else if (selectedChat != null || !selectedMsgs.isEmpty()) {
            selectedChat = null;
            selectedMsgs.clear();
        } else if (mode == Mode.CHAT) {
            mode = Mode.LIST;
        }
    }

    public boolean click(UiNode n) {
        FakeNode f = (FakeNode) n;
        if (f.onClick == null) return false;
        f.onClick.run();
        return true;
    }

    public boolean longPress(UiNode n) {
        FakeNode f = (FakeNode) n;
        if (f.onLong == null) return false;
        f.onLong.run();
        return true;
    }

    public boolean scroll(UiNode list, boolean forward) {
        FakeNode f = (FakeNode) list;
        return f.onScroll != null && f.onScroll.test(forward);
    }

    public UiNode root() {
        if (!inFront) return null;
        FakeNode root = new FakeNode().bounds(0, 0, 1000, 2400);
        if (mode == Mode.LIST) buildList(root);
        else buildChat(root);
        if (chatDialog) buildChatDialog(root);
        if (msgDialog) buildMsgDialog(root);
        return root;
    }

    private void toolbar(FakeNode root, String title, boolean selecting, int count) {
        if (selecting) {
            root.add(FakeNode.of(String.valueOf(count), 60, 180));
            FakeNode del = FakeNode.of(null, 60, 180);
            del.desc = "Delete";
            del.id = "com.whatsapp:id/menuitem_delete";
            del.clickable = true;
            del.onClick = () -> {
                if (mode == Mode.LIST) chatDialog = true;
                else msgDialog = true;
            };
            root.add(del);
        } else {
            root.add(FakeNode.of(title, 60, 180));
        }
    }

    private void buildList(FakeNode root) {
        toolbar(root, "WhatsApp", selectedChat != null, 1);
        FakeNode list = new FakeNode().bounds(0, 400, 1000, 2300);
        list.scrollable = true;
        list.onScroll = fwd -> {
            if (fwd && listOffset + 5 < chats.size()) {
                listOffset += 4;
                return true;
            }
            if (!fwd && listOffset > 0) {
                listOffset = Math.max(0, listOffset - 4);
                return true;
            }
            return false;
        };
        for (int i = listOffset; i < Math.min(chats.size(), listOffset + 5); i++) {
            final String title = chats.get(i);
            FakeNode row = new FakeNode().bounds(0, 400 + (i - listOffset) * 300, 1000, 680 + (i - listOffset) * 300);
            row.clickable = true;
            row.longClickable = true;
            row.onClick = () -> {
                if (selectedChat != null) return;
                mode = Mode.CHAT;
                openChat = title;
                chatUp = 0;
            };
            row.onLong = () -> selectedChat = title;
            row.add(FakeNode.of(title, row.t, row.t + 80).id("com.whatsapp:id/conversations_row_contact_name"));
            row.add(FakeNode.of("last message", row.t + 100, row.t + 180));
            list.add(row);
            row.parent = list;
        }
        root.add(list);
    }

    private void buildChat(FakeNode root) {
        toolbar(root, openChat, !selectedMsgs.isEmpty(), selectedMsgs.size());
        if (selectedMsgs.isEmpty()) root.add(FakeNode.of(openChat, 60, 180));
        FakeNode list = new FakeNode().bounds(0, 300, 1000, 2100);
        list.scrollable = true;
        list.onScroll = fwd -> {
            int start = Math.max(0, messages.size() - 4 - chatUp);
            if (!fwd && start > 0) {
                chatUp += 3;
                return true;
            }
            if (fwd && chatUp > 0) {
                chatUp = Math.max(0, chatUp - 3);
                return true;
            }
            return false;
        };
        int start = Math.max(0, messages.size() - 4 - chatUp);
        for (int i = start; i < Math.min(messages.size(), start + 4); i++) {
            final int index = i;
            int top = 400 + (i - start) * 400;
            FakeNode row = new FakeNode().bounds(0, top, 1000, top + 300);
            row.clickable = true;
            row.longClickable = true;
            row.onLong = () -> selectedMsgs.add(index);
            row.onClick = () -> {
                if (selectedMsgs.isEmpty()) return;
                if (!selectedMsgs.remove(index)) selectedMsgs.add(index);
            };
            row.add(FakeNode.of(messages.get(i), top + 20, top + 120).id("com.whatsapp:id/message_text"));
            list.add(row);
            row.parent = list;
        }
        root.add(list);
        FakeNode entry = FakeNode.of("", 2200, 2350).id("com.whatsapp:id/entry");
        entry.editable = true;
        root.add(entry);
    }

    private FakeNode button(String label, Runnable click, int top) {
        FakeNode b = FakeNode.of(label, top, top + 120);
        b.cls = "android.widget.Button";
        b.clickable = true;
        b.onClick = click;
        return b;
    }

    private void buildChatDialog(FakeNode root) {
        root.add(FakeNode.of("Delete this chat?", 900, 1000));
        FakeNode cb = FakeNode.of("Also delete media received in this chat", 1000, 1100);
        cb.cls = "android.widget.CheckBox";
        cb.checkable = true;
        cb.checked = mediaChecked;
        cb.clickable = true;
        cb.onClick = () -> mediaChecked = !mediaChecked;
        root.add(cb);
        root.add(button("Cancel", () -> chatDialog = false, 1200));
        root.add(button("Delete chat", () -> {
            mediaCheckedAtConfirm = mediaChecked;
            chatDialog = false;
            if (!ignoreDelete) chats.remove(selectedChat);
            selectedChat = null;
            listOffset = 0;
        }, 1350));
    }

    private void buildMsgDialog(FakeNode root) {
        root.add(FakeNode.of("Delete message?", 900, 1000));
        root.add(button("Delete for everyone", () -> {
            pressedForEveryone = true;
            msgDialog = false;
        }, 1100));
        if (!noDeleteForMe) {
            root.add(button("Delete for me", () -> {
                pressedForMe = true;
                forMeDeletes += selectedMsgs.size();
                List<Integer> idx = new ArrayList<>(selectedMsgs);
                for (int i = idx.size() - 1; i >= 0; i--) messages.remove((int) idx.get(i));
                selectedMsgs.clear();
                msgDialog = false;
            }, 1250));
        }
        root.add(button("Cancel", () -> msgDialog = false, 1400));
    }
}
