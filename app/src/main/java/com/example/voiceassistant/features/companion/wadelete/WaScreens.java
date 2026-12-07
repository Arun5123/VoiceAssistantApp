package com.example.voiceassistant.features.companion.wadelete;

import java.util.ArrayList;
import java.util.List;

/** Reads a WhatsApp screen (as {@link UiNode}s): which screen it is, the chat rows, the bubbles, the buttons. Pure. */
final class WaScreens {
    private WaScreens() {}

    enum Dialog { NONE, CHAT, MESSAGE }

    static final class Row {
        final String title;
        final UiNode node;

        Row(String title, UiNode node) {
            this.title = title;
            this.node = node;
        }
    }

    static final class Bubble {
        final String text;
        final UiNode node;

        Bubble(String text, UiNode node) {
            this.text = text;
            this.node = node;
        }

        int top() {
            return node.top();
        }
    }

    private static final int MAX_DEPTH = 40;
    /** The status bar and toolbar sit in the top slice of the screen. */
    private static final double TOOLBAR_FRACTION = 0.14;

    static String label(UiNode n) {
        if (n == null) return "";
        String t = n.text();
        if (t != null && t.trim().length() > 0) return t.trim();
        String d = n.desc();
        return d == null ? "" : d.trim();
    }

    private static boolean idEnds(UiNode n, String suffix) {
        String id = n.id();
        return id != null && id.endsWith(suffix);
    }

    /** Every visible node, depth first. */
    static List<UiNode> all(UiNode root) {
        List<UiNode> out = new ArrayList<>();
        walk(root, out, 0);
        return out;
    }

    private static void walk(UiNode n, List<UiNode> out, int depth) {
        if (n == null || depth > MAX_DEPTH) return;
        if (!n.visible()) return;
        out.add(n);
        List<UiNode> kids = n.children();
        if (kids == null) return;
        for (UiNode k : kids) walk(k, out, depth + 1);
    }

    private static int screenBottom(UiNode root) {
        int b = root.bottom();
        for (UiNode n : all(root)) b = Math.max(b, n.bottom());
        return b;
    }

    private static boolean inTopArea(UiNode root, UiNode n) {
        return n.top() < screenBottom(root) * TOOLBAR_FRACTION;
    }

    /** The toolbar's Delete (trash) action while chats or messages are selected, or null. */
    static UiNode deleteAction(UiNode root) {
        for (UiNode n : all(root)) {
            if (!inTopArea(root, n)) continue;
            boolean byId = idEnds(n, "menuitem_delete");
            boolean byLabel = WaLabels.norm(WaScreens.label(n)).equals("delete");
            if (byId || byLabel) return n;
        }
        return null;
    }

    static boolean selectionMode(UiNode root) {
        return deleteAction(root) != null;
    }

    /** The number shown in the selection toolbar ("1", "3"), or -1 when not readable. */
    static int selectedCount(UiNode root) {
        for (UiNode n : all(root)) {
            if (!inTopArea(root, n)) continue;
            String t = n.text();
            if (n.id() != null && n.id().contains("conversations_row")) continue;
            if (t != null && t.trim().matches("\\d{1,3}")) return Integer.parseInt(t.trim());
        }
        return -1;
    }

    /** Clickable buttons that are not the top toolbar: the dialog's choices. */
    static List<UiNode> dialogButtons(UiNode root) {
        List<UiNode> out = new ArrayList<>();
        for (UiNode n : all(root)) {
            if (inTopArea(root, n)) continue;
            if (!n.clickable() || WaScreens.label(n).isEmpty()) continue;
            String cls = n.className() == null ? "" : n.className();
            String id = n.id() == null ? "" : n.id();
            if (cls.contains("Button") || id.endsWith("button1") || id.endsWith("button2") || id.endsWith("button3")
                    || WaLabels.isDeleteForMe(label(n)) || WaLabels.isChatConfirm(label(n))) {
                out.add(n);
            }
        }
        return out;
    }

    static Dialog dialog(UiNode root) {
        boolean message = false;
        boolean chat = false;
        for (UiNode n : all(root)) {
            String l = label(n);
            if (l.isEmpty()) continue;
            if (WaLabels.isDeleteForMe(l) || WaLabels.isMessageDialogTitle(l)) message = true;
            else if (WaLabels.isChatDialogTitle(l) || n.clickable() && WaLabels.isChatConfirm(l)) chat = true;
        }
        return message ? Dialog.MESSAGE : chat ? Dialog.CHAT : Dialog.NONE;
    }

    /** The "Also delete media" checkbox in the delete-chat dialog, or null. */
    static UiNode mediaCheckbox(UiNode root) {
        for (UiNode n : all(root)) if (n.checkable()) return n;
        return null;
    }

    /** The largest scrolling list on screen, or null. */
    static UiNode biggestList(UiNode root) {
        UiNode best = null;
        long area = -1;
        for (UiNode n : all(root)) {
            if (!n.scrollable()) continue;
            long a = (long) Math.max(0, n.right() - n.left()) * Math.max(0, n.bottom() - n.top());
            if (a > area) {
                area = a;
                best = n;
            }
        }
        return best;
    }

    /** Whether an editable message box (not a search field) is on screen: a chat is open. */
    static boolean isChatScreen(UiNode root) {
        int h = screenBottom(root);
        for (UiNode n : all(root)) {
            if (!n.editable()) continue;
            String id = n.id() == null ? "" : n.id().toLowerCase();
            String d = n.desc() == null ? "" : n.desc().toLowerCase();
            if (id.contains("search") || d.contains("search")) continue;
            if (id.endsWith("/entry") || n.top() > h * 0.5) return true;
        }
        return false;
    }

    /** The chat list: rows with titles and no message box or selection. */
    static List<Row> chatRows(UiNode root) {
        List<Row> out = new ArrayList<>();
        if (isChatScreen(root)) return out;
        UiNode list = biggestList(root);
        if (list == null) return out;
        List<UiNode> kids = list.children();
        if (kids == null) return out;
        for (UiNode row : kids) {
            if (row == null || !row.visible()) continue;
            String title = null;
            List<UiNode> inner = new ArrayList<>();
            walk(row, inner, 0);
            for (UiNode n : inner) {
                if (idEnds(n, "conversations_row_contact_name") && !label(n).isEmpty()) {
                    title = label(n);
                    break;
                }
            }
            if (title == null) {
                for (UiNode n : inner) {
                    String t = n.text();
                    if (t != null && t.trim().length() > 0) {
                        title = t.trim();
                        break;
                    }
                }
            }
            if (title != null) out.add(new Row(title, row));
        }
        return out;
    }

    static Row findRow(UiNode root, String title) {
        String want = WaLabels.norm(title);
        for (Row r : chatRows(root)) if (WaLabels.norm(r.title).equals(want)) return r;
        return null;
    }

    /** The open chat's visible text bubbles, top to bottom. */
    static List<Bubble> bubbles(UiNode root) {
        List<Bubble> out = new ArrayList<>();
        for (UiNode n : all(root)) {
            if (!idEnds(n, "message_text")) continue;
            String t = n.text();
            if (t == null || t.trim().isEmpty()) continue;
            out.add(new Bubble(t.trim(), n));
        }
        out.sort((a, b) -> Integer.compare(a.top(), b.top()));
        return out;
    }

    /** Whether the screen's top area names {@code title} (the right chat is open). */
    static boolean showsTitle(UiNode root, String title) {
        String want = WaLabels.norm(title);
        for (UiNode n : all(root)) {
            if (inTopArea(root, n) && WaLabels.norm(label(n)).equals(want)) return true;
        }
        return false;
    }

    /** The "Chats" tab, when WhatsApp is on another tab. */
    static UiNode chatsTab(UiNode root) {
        for (UiNode n : all(root)) {
            if (n.top() < screenBottom(root) * 0.5) continue;
            if (WaLabels.norm(label(n)).matches("chats?(?:, .*)?")) return n;
        }
        return null;
    }

    /** The nearest clickable (or long-clickable) ancestor that is no wider than the list, else the node itself. */
    static UiNode pressTarget(UiNode node, boolean longPress) {
        UiNode cur = node;
        int guard = 0;
        while (cur != null && guard++ < 8) {
            if (longPress ? cur.longClickable() : cur.clickable()) {
                return cur.scrollable() ? node : cur;
            }
            cur = cur.parent();
        }
        return node;
    }
}
